"""Run isolated real Keycloak security integration. Stop only resources created here."""
import base64
import datetime as dt
import hashlib
import html
import http.cookiejar as cookies
import json
import os
from pathlib import Path
import re
import secrets
import socket
import subprocess
import sys
import tempfile
import time
import urllib.parse as url
import urllib.request as http
import urllib.error

ROOT = Path(__file__).resolve().parents[1]
os.chdir(ROOT)
ISSUER = "http://localhost:8180/realms/medilink"
# Isolate a second stack while keeping Keycloak and browser origins unchanged.
offset = 10000 if "--parallel" in sys.argv else 0

def endpoint(port):
    return f"http://127.0.0.1:{port + offset}"

GATEWAY = endpoint(9000)
EVENT = endpoint(8087)
USER = endpoint(8081)
env = dict(line.split("=", 1) for line in (ROOT / "docker/keycloak/.env").read_text().splitlines())
suffix = secrets.token_hex(4)
password = secrets.token_hex(24)
logs = Path(tempfile.mkdtemp(prefix="medilink-security-"))
processes = []
containers = []
angular_demo = "--angular-demo" in sys.argv
ms5 = "--ms5" in sys.argv or angular_demo
billing = "--billing" in sys.argv or angular_demo
# Keep Event credentials out of the inherited Node/RDV and other service environments.
event_ai_env = {key: os.environ.pop(key, "") for key in
                ("EVENT_AI_ENABLED", "EVENT_GROQ_API_KEY", "EVENT_GROQ_MODEL")}
blood_ai_env = {key: os.environ.pop(key, "") for key in
                ("BLOOD_AI_API_KEY", "BLOOD_AI_URL", "BLOOD_AI_MODEL")}

def call(base, path, method="GET", data=None, token=None, expected=200, headers=None):
    request = http.Request(base + path, method=method, data=None if data is None else json.dumps(data).encode(),
                           headers={"Accept": "application/json", "Content-Type": "application/json", **(headers or {})})
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        response = http.urlopen(request, timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        raw = response.read()
        assert response.status == expected, f"{method} {path}: {response.status}, expected {expected}"
        return json.loads(raw) if raw and "json" in response.headers.get("Content-Type", "") else None

def wait(check, seconds=100):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            if check():
                return
        except (OSError, AssertionError):
            pass
        time.sleep(2)
    raise RuntimeError("Readiness timeout")

def docker(*args):
    return subprocess.run(["docker", *args], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)

def container(name, *args):
    name = "medilink-sec-" + suffix + "-" + name
    if ms5 and name.endswith(("-mysql", "-rdv")):
        args = (*args, "--performance-schema=OFF", "--innodb-buffer-pool-size=48M", "--max-connections=50")
    docker("run", "-d", "--name", name, *args)
    containers.append(name)
    return name

def service(name, port, **extra):
    jar = next((ROOT / name / "target").glob("*.jar"))
    java = Path(os.environ["JAVA_HOME"]) / "bin/java.exe"
    logfile = (logs / (name + ".log")).open("wb")
    settings = dict(os.environ, CONFIG_IMPORT="configserver:"+endpoint(8888), SERVER_PORT=str(port + offset), SERVER_ADDRESS="127.0.0.1", SERVER_BIND_ADDRESS="127.0.0.1",
                    EUREKA_URL=endpoint(8761)+"/eureka/", EUREKA_ENABLED="true",
                    EUREKA_INSTANCE_HOSTNAME="127.0.0.1", EUREKA_INSTANCE_IP_ADDRESS="127.0.0.1",
                    EUREKA_CLIENT_REGISTRY_FETCH_INTERVAL_SECONDS="5", **extra)
    # The Event provider is explicitly opt-in and its key is scoped to Event only.
    for key in ("EVENT_AI_ENABLED", "EVENT_GROQ_API_KEY", "EVENT_GROQ_MODEL"):
        settings.pop(key, None)
    if name == "event-volunteer-service":
        settings.update(EVENT_AI_ENABLED="false", EVENT_GROQ_API_KEY="", EVENT_GROQ_MODEL="openai/gpt-oss-20b")
        if "--event-ai" in sys.argv:
            local = ROOT / "docker/event-ai/.env"
            values = dict(line.split("=", 1) for line in local.read_text(encoding="utf-8-sig").splitlines()
                          if "=" in line and not line.lstrip().startswith("#")) if local.exists() else {}
            settings.update(EVENT_AI_ENABLED=values.get("EVENT_AI_ENABLED", event_ai_env["EVENT_AI_ENABLED"] or "true"),
                            EVENT_GROQ_API_KEY=values.get("EVENT_GROQ_API_KEY", event_ai_env["EVENT_GROQ_API_KEY"]),
                            EVENT_GROQ_MODEL=values.get("EVENT_GROQ_MODEL", event_ai_env["EVENT_GROQ_MODEL"] or "openai/gpt-oss-20b"))
    if name == "forum-service":
        settings.update(FORUM_AI_OPENAI_KEY="", FORUM_AI_API_KEY="", FORUM_AI_OLLAMA_URL="")
    if name == "medical-record-service":
        settings.update(GROQ_API_KEY="", GROQ_ENABLED="false")
    if name == "blood-donation-service":
        settings.update(BLOOD_AI_API_KEY="")
        if "--blood-ai" in sys.argv:
            settings.update({key: value for key, value in blood_ai_env.items() if value})
    if name in ("eureka-server", "config-server", "medical-record-service"):
        settings.pop("CONFIG_IMPORT")
    proc = subprocess.Popen([str(java), "-Xmx192m" if ms5 else "-Xmx256m", "-XX:ActiveProcessorCount=2", "-jar", str(jar)], env=settings, stdout=logfile, stderr=subprocess.STDOUT,
                            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0), cwd=ROOT / name)
    processes.append(proc)
    print("Starting", name, flush=True)

class LocalRedirect(http.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if not newurl.startswith("http://localhost:8180/"):
            return None
        return super().redirect_request(req, fp, code, msg, headers, newurl)

def login(role):
    jar = cookies.CookieJar()
    browser = http.build_opener(LocalRedirect(), http.HTTPCookieProcessor(jar))
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
    callback = "https://oauth.pstmn.io/v1/callback"
    state = secrets.token_hex(16)
    params = dict(client_id="medilink-postman", redirect_uri=callback, response_type="code", scope="openid",
                  code_challenge=challenge, code_challenge_method="S256", state=state)
    page = browser.open(ISSUER + "/protocol/openid-connect/auth?" + url.urlencode(params), timeout=10).read().decode()
    action = html.unescape(re.search(r'<form[^>]+action="([^"]+)"', page)[1])
    assert action.startswith(ISSUER + "/login-actions/")
    data = url.urlencode(dict(username=role.lower()+".medilink", password=env["DEMO_"+role+"_PASSWORD"])).encode()
    try:
        browser.open(http.Request(action, data, headers={"Cookie": "; ".join(c.name+"="+c.value for c in jar),
                                                        "Origin":"http://localhost:8180"}), timeout=10)
        raise AssertionError("Login did not redirect")
    except urllib.error.HTTPError as e:
        assert e.code == 302
        dest = e.headers["Location"]
    assert dest.startswith(callback+"?")
    query = url.parse_qs(url.urlsplit(dest).query)
    assert query["state"] == [state]
    data = url.urlencode(dict(grant_type="authorization_code", client_id="medilink-postman", redirect_uri=callback,
                              code=query["code"][0], code_verifier=verifier)).encode()
    token = json.load(http.urlopen(ISSUER+"/protocol/openid-connect/token", data, timeout=10))["access_token"]
    claims = json.loads(base64.urlsafe_b64decode(token.split(".")[1]+"==="))
    assert role in claims["realm_access"]["roles"] and "medilink-api" in claims["aud"]
    return token, claims["sub"]

try:
    for port in (9000,8087,8081,8084,8085,8761,8888,15435,13309,15675) + ((8090,13310,8086) if ms5 else ()) + ((8091,13311) if billing else ()) + ((4200,) if angular_demo else ()):
        with socket.socket() as sock:
            sock.settimeout(0.3)
            assert sock.connect_ex(("127.0.0.1",port+offset)) != 0, f"Port occupied: {port}"
    pg = container("pg", "-p",f"127.0.0.1:{15435+offset}:5432","-e","POSTGRES_USER=demo","-e","POSTGRES_PASSWORD="+password,
                   "-e","POSTGRES_DB=events","postgres:17-alpine")
    mysql = container("mysql","-p",f"127.0.0.1:{13309+offset}:3306","-e","MYSQL_DATABASE=users_demo","-e","MYSQL_USER=demo",
                      "-e","MYSQL_PASSWORD="+password,"-e","MYSQL_RANDOM_ROOT_PASSWORD=yes","mysql:8.0")
    rabbit = container("rabbit","-p",f"127.0.0.1:{15675+offset}:5672","-e","RABBITMQ_DEFAULT_USER=demo","-e",
                       "RABBITMQ_DEFAULT_PASS="+password,"rabbitmq:4.2-management")
    def healthy(name, *args):
        return subprocess.run(["docker","exec",name,*args], stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode==0
    wait(lambda: healthy(pg,"pg_isready","-h","127.0.0.1","-U","demo"))
    docker("exec",pg,"createdb","-U","demo","forum")
    wait(lambda: healthy(mysql,"mysql","-h","127.0.0.1","-udemo","-p"+password,"users_demo","-e","SELECT 1"),120)
    wait(lambda: healthy(rabbit,"rabbitmq-diagnostics","-q","ping"),120)
    if ms5:
        rdv = container("rdv", "-p",f"127.0.0.1:{13310+offset}:3306","-e","MYSQL_DATABASE=rdv_demo","-e","MYSQL_USER=demo",
                        "-e","MYSQL_PASSWORD="+password,"-e","MYSQL_RANDOM_ROOT_PASSWORD=yes","mysql:8.0")
        wait(lambda: healthy(rdv,"mysql","-h","127.0.0.1","-udemo","-p"+password,"rdv_demo","-e","SELECT 1"),120)
    if billing:
        billdb = container("billing-db", "-p",f"127.0.0.1:{13311+offset}:3306","-e","MYSQL_DATABASE=billing_demo",
                           "-e","MYSQL_USER=demo","-e","MYSQL_PASSWORD="+password,"-e","MYSQL_RANDOM_ROOT_PASSWORD=yes",
                           "mysql:8.0","--innodb-buffer-pool-size=64M")
        wait(lambda: healthy(billdb,"mysql","-h","127.0.0.1","-udemo","-p"+password,"billing_demo","-e","SELECT 1"),120)
    roles = ["ADMIN","PATIENT","DOCTOR","VOLUNTEER"]
    print("Logs:", logs, flush=True)
    service("eureka-server",8761)
    wait(lambda: call(endpoint(8761),"/eureka/apps") is not None)
    service("config-server",8888)
    wait(lambda: call(endpoint(8888),"/event-volunteer-service/default")["propertySources"])
    directory_key = secrets.token_urlsafe(32)
    mq = dict(RABBITMQ_HOST="127.0.0.1",RABBITMQ_PORT=str(15675+offset),RABBITMQ_USER="demo",RABBITMQ_PASSWORD=password)
    if ms5:
        docker("exec",pg,"createdb","-U","demo","medical")
        service("medical-record-service",8086,
                SPRING_DATASOURCE_URL=f"jdbc:postgresql://127.0.0.1:{15435+offset}/medical",
                SPRING_DATASOURCE_USERNAME="demo", SPRING_DATASOURCE_PASSWORD=password,
                SPRING_RABBITMQ_HOST="127.0.0.1", SPRING_RABBITMQ_PORT=mq["RABBITMQ_PORT"],
                SPRING_RABBITMQ_USERNAME="demo", SPRING_RABBITMQ_PASSWORD=password,
                MEDILINK_DIRECTORY_KEY=directory_key, APP_SEED_ENABLED="false",
                APP_STORAGE_UPLOAD_DIR=str(logs/"uploads"))
        wait(lambda: call(endpoint(8086),"/actuator/health")["status"] == "UP", 180)
    identities = {role: login(role) for role in roles}
    print("Four PKCE logins OK",flush=True)
    admin = identities["ADMIN"][0]
    service("user-service",8081, SPRING_DATASOURCE_URL=f"jdbc:mysql://127.0.0.1:{13309+offset}/users_demo?allowPublicKeyRetrieval=true&sslMode=DISABLED",
            SPRING_DATASOURCE_USERNAME="demo", USER_DB_PASSWORD=password, USER_EVENTS_ENABLED="true",
            MEDILINK_DIRECTORY_KEY=directory_key, **mq)
    wait(lambda: isinstance(call(USER,"/api/users",token=admin),list))
    ids = {}
    for role,(token,sub) in identities.items():
        ids[role] = call(USER,"/api/users","POST",dict(keycloakId=sub,firstName="Demo",lastName=role,
                    email=role.lower()+"@example.invalid",role=role,status="ACTIVE"),token=admin)["id"]
        assert call(USER,"/internal/users/me",token=token)["id"]==ids[role]
    service("event-volunteer-service",8087,EVENT_DB_URL=f"jdbc:postgresql://127.0.0.1:{15435+offset}/events",EVENT_DB_USER="demo",POSTGRES_PASSWORD=password,**mq)
    service("blood-donation-service",8085,DB_URL="jdbc:h2:mem:security;DB_CLOSE_DELAY=-1",DB_USERNAME="sa",DB_PASSWORD="",SEED_DATA="false",USER_SERVICE_PATH="/internal/directory",MEDILINK_DIRECTORY_KEY=directory_key,USER_VALIDATION_ENABLED="true",MEDICAL_RECORD_VALIDATION_ENABLED="false",**mq)
    service("forum-service",8084,DB_URL=f"jdbc:postgresql://127.0.0.1:{15435+offset}/forum",DB_USERNAME="demo",DB_PASSWORD=password,FORUM_EVENTS_ENABLED="true",FORUM_HEALTH_EVENTS_ENABLED="true",USER_VALIDATION_ENABLED="true",**mq)
    if ms5:
        rdv_env = dict(os.environ, PORT=str(8090+offset), DB_HOST="127.0.0.1", DB_PORT=str(13310+offset), DB_USER="demo",
                       DB_NAME="rdv_demo", DB_PASSWORD=password, USER_SERVICE_URL=USER+"/internal/directory", MEDILINK_DIRECTORY_KEY=directory_key,
                       EUREKA_SERVER_HOST="127.0.0.1", EUREKA_SERVER_PORT=str(8761+offset), RABBITMQ_URL="amqp://demo:"+password+f"@127.0.0.1:{15675+offset}")
        with (logs/"appointment-service.log").open("wb") as output:
            processes.append(subprocess.Popen(["node", "dist/server.js"], cwd=ROOT/"appointment-service",
                env=rdv_env, stdout=output, stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)))
        wait(lambda: isinstance(call(endpoint(8090),"/api/appointments"),list))
    if billing:
        service("billing-service",8091,
                BILLING_DB_URL=f"jdbc:mysql://127.0.0.1:{13311+offset}/billing_demo?allowPublicKeyRetrieval=true&sslMode=DISABLED",
                BILLING_DB_USER="demo", BILLING_DB_PASSWORD=password, MEDILINK_DIRECTORY_KEY=directory_key, **mq)
        wait(lambda: call(endpoint(8091),"/actuator/health")["status"]=="UP",180)
    service("api-gateway",9000)
    if ms5:
        identities = {role: login(role) for role in roles}
    admin=identities["ADMIN"][0]
    patient=identities["PATIENT"][0]
    volunteer=identities["VOLUNTEER"][0]
    doctor=identities["DOCTOR"][0]
    wait(lambda: isinstance(call(EVENT,"/api/events",token=admin),list),180)
    wait(lambda: isinstance(call(GATEWAY,"/api/events",token=admin),list),180)
    if ms5:
        wait(lambda: isinstance(call(GATEWAY,"/api/appointments",token=admin),list),180)
        for role,(token,sub) in identities.items():
            assert call(GATEWAY,"/api/users/me",token=token)["id"]==ids[role]
        call(GATEWAY,"/api/users/me",expected=401)
        call(GATEWAY,"/api/users",token=patient,expected=403)
        print("Gateway current profiles and RDV verified",flush=True)
    wait(lambda: isinstance(call(endpoint(8085),"/api/campagnes",token=admin),list),180)
    wait(lambda: isinstance(call(endpoint(8084),"/api/forum/categories",token=admin),list),180)
    for base in (GATEWAY,EVENT):
        call(base,"/api/events",expected=401)
        call(base,"/api/events",token="invalid",expected=401)

    date=(dt.datetime.now()+dt.timedelta(days=7)).isoformat(timespec="seconds")
    end=(dt.datetime.now()+dt.timedelta(days=8)).isoformat(timespec="seconds")
    body=dict(title="Security demo "+suffix,description="Fictitious",type="BLOOD_DONATION",city="Tunis",location="Demo",startDate=date,endDate=end,capacity=20,organizerId=ids["ADMIN"])
    call(GATEWAY,"/api/events","POST",body,patient,403)
    call(EVENT,"/api/events","POST",body,patient,403)
    e=call(GATEWAY,"/api/events","POST",body,admin,201)["id"]
    assert not any(v["id"]==e for v in call(GATEWAY,"/api/events",token=patient))
    call(EVENT,f"/api/events/{e}",token=patient,expected=403)
    call(GATEWAY,f"/api/events/{e}/status?status=PUBLISHED","PATCH",token=admin)
    call(GATEWAY,f"/api/events/{e}",token=doctor)
    reg=call(GATEWAY,"/api/registrations","POST",dict(eventId=e,userId=ids["PATIENT"]),patient,201)["id"]
    call(GATEWAY,f"/api/registrations/{reg}",token=patient)
    call(GATEWAY,f"/api/registrations/{reg}",token=volunteer,expected=403)
    call(GATEWAY,f"/api/registrations/{reg}/cancel","PATCH",token=volunteer,expected=403)
    call(GATEWAY,"/api/registrations","POST",dict(eventId=e,userId=ids["DOCTOR"]),patient,403)
    m=call(GATEWAY,"/api/missions","POST",dict(eventId=e,title="Demo mission",description="Demo",requiredVolunteers=3,startTime=date,endTime=end),admin,201)["id"]
    app=call(GATEWAY,"/api/applications","POST",dict(missionId=m,userId=ids["VOLUNTEER"]),volunteer,201)["id"]
    call(GATEWAY,f"/api/applications/{app}",token=volunteer)
    call(GATEWAY,"/api/applications","POST",dict(missionId=m,userId=ids["PATIENT"]),volunteer,403)
    call(GATEWAY,f"/api/applications/{app}/cancel","PATCH",token=volunteer)
    call(GATEWAY,f"/api/registrations/{reg}/cancel","PATCH",token=patient)
    # Change only the isolated fictitious profile to exercise fail-closed status checks.
    original=call(USER,f"/api/users/{ids['PATIENT']}",token=admin)
    for status in ("INACTIVE","SUSPENDED","ACTIVE"):
        original["status"]=status
        call(USER,f"/api/users/{ids['PATIENT']}","PUT",original,token=admin)
        call(EVENT,"/api/events",token=patient,expected=200 if status=="ACTIVE" else 403)
        call(endpoint(8085),"/api/campagnes",token=patient,expected=200 if status=="ACTIVE" else 403)
        call(GATEWAY,"/api/campagnes",token=patient,expected=200 if status=="ACTIVE" else 403)
    print("Gateway, Event, User ownership, DRAFT and roles OK",flush=True)
    wait(lambda: any(c.get("sourceEventId")==e for c in call(endpoint(8085),"/api/campagnes",token=admin)),60)
    wait(lambda: body["title"] in json.dumps(call(endpoint(8084),"/api/forum/posts",token=admin)),60)
    blood = endpoint(8085)
    linked = [c for c in call(blood,"/api/campagnes",token=admin) if c.get("sourceEventId")==e]
    assert len(linked)==1
    campaign = linked[0]["id"]
    for target in (blood,GATEWAY):
        call(target,"/api/campagnes",expected=401)
        call(target,"/api/campagnes",token="invalid",expected=401)
        for token in (admin,doctor,patient,volunteer):
            assert any(c.get("sourceEventId")==e for c in call(target,"/api/campagnes",token=token))
        for token in (patient,volunteer):
            call(target,f"/api/campagnes/{campaign}/dons",token=token,expected=403)
            call(target,"/api/dons/statistiques",token=token,expected=403)
        call(target,f"/api/campagnes/{campaign}/dons",token=doctor)
        call(target,"/api/dons/statistiques",token=doctor)
        call(target,f"/api/campagnes/{campaign}/dons","POST",dict(donneurId=ids["PATIENT"],groupeSanguin="O_POSITIF",quantiteMl=450),doctor,403)
    donation=dict(donneurId=ids["PATIENT"],groupeSanguin="O_POSITIF",quantiteMl=450)
    call(GATEWAY,f"/api/campagnes/{campaign}/dons","POST",dict(donation,donneurId=999999999),admin,400)
    call(GATEWAY,f"/api/campagnes/{campaign}/dons","POST",donation,admin,201)
    call(GATEWAY,f"/api/campagnes/{campaign}/dons","POST",donation,admin,400)
    assert call(GATEWAY,f"/api/campagnes/{campaign}/progression",token=admin)["donsEffectues"]==1
    assert call(GATEWAY,f"/api/dons/donneur/{ids['PATIENT']}/eligibilite",token=doctor)["eligible"] is False
    if "--blood-ai" not in sys.argv:
        assert call(GATEWAY,"/api/dons/analyse-ia",token=admin)["moteur"]=="regles"
    assert len([c for c in call(blood,"/api/campagnes",token=admin) if c.get("sourceEventId")==e])==1
    posts=call(endpoint(8084),"/api/forum/posts",token=admin)
    if isinstance(posts,dict): posts=posts.get("content",[])
    assert sum(body["title"] in p.get("title","") for p in posts)==1
    print("Blood: active profile, four roles, direct/Gateway, donation/User Feign, eligibility, stock rules and unique campaign/forum discussion OK",flush=True)
    print("Blood and Forum received publication",flush=True)
    forum = endpoint(8084)
    call(USER, "/api/users", expected=401)
    call(USER, "/api/users", token=patient, expected=403)
    call(USER, "/internal/directory/"+str(ids["PATIENT"]), expected=401)
    assert call(USER, "/internal/directory/"+str(ids["PATIENT"]), headers={"X-Directory-Key":directory_key})["status"] == "ACTIVE"
    for base in (forum, GATEWAY):
        call(base, "/api/forum/posts", expected=401)
        call(base, "/api/forum/posts", "POST", {}, patient, 403)
        call(base, "/api/forum/ai/draft", "POST", {}, volunteer, 403)
        call(base, "/api/forum/notifications?userId="+str(ids["DOCTOR"]), token=patient, expected=403)
    settings = call(GATEWAY, "/api/forum/settings", token=volunteer)
    assert settings["configSource"] == "config-server" and settings["eventsEnabled"]
    call(GATEWAY, "/api/users/"+str(ids["PATIENT"]), token=patient)
    call(GATEWAY, "/api/users/"+str(ids["DOCTOR"]), token=patient, expected=403)
    call(GATEWAY, "/api/forum/posts", token=volunteer)
    category = call(GATEWAY, "/api/forum/categories", token=doctor)[0]["id"]
    discussion = call(GATEWAY, "/api/forum/posts", "POST",
                      dict(categoryId=category, authorId=ids["DOCTOR"], title="Forum "+suffix,
                           content="Discussion fictive de validation"), doctor, 201)
    call(GATEWAY, f"/api/forum/posts/{discussion['id']}/comments", "POST",
         dict(authorId=ids["PATIENT"], content="Réponse fictive"), patient, 201)
    wait(lambda: any(n.get("postId")==discussion["id"] for n in call(GATEWAY,
         "/api/forum/notifications?userId="+str(ids["DOCTOR"]), token=doctor)), 45)
    print("Forum role checks, notifications and direct access OK",flush=True)
    call(GATEWAY,"/api/events","OPTIONS",headers={"Origin":"http://localhost:4200","Access-Control-Request-Method":"GET","Access-Control-Request-Headers":"authorization"})
    print("CORS OK",flush=True)
    if ms5:
        admin = login("ADMIN")[0]
        base = "/api/medical-records"
        origin = "http://localhost:4200"
        for path in (base+"?page=0&size=10", base+"/stats"):
            req = http.Request(GATEWAY+path, headers={"Origin": origin, "Authorization": "Bearer "+admin})
            with http.urlopen(req, timeout=15) as response:
                assert response.headers.get_all("Access-Control-Allow-Origin") == [origin], "Invalid MS5 CORS"
        print("MS5: single CORS origin for records and statistics OK", flush=True)
        call(endpoint(8086),base,expected=401)
        call(endpoint(8086),base,token=login("PATIENT")[0],expected=403)
        call(GATEWAY,base,expected=401)
        for role in ("PATIENT", "DOCTOR", "VOLUNTEER"):
            token = login(role)[0]
            for target in (GATEWAY, endpoint(8086)):
                call(target,base,token=token,expected=403)
        admin_profile = call(USER, f"/api/users/{ids['ADMIN']}", token=admin)
        try:
            call(USER, f"/api/users/{ids['ADMIN']}", "PUT", {**admin_profile, "status": "INACTIVE"}, admin)
            call(endpoint(8086),base,token=admin,expected=403)
        finally:
            call(USER, f"/api/users/{ids['ADMIN']}", "PUT", admin_profile, admin)

        pid, did = ids["PATIENT"], ids["DOCTOR"]
        records = call(GATEWAY,base+f"/patient/{pid}",token=admin)
        assert len(records)==1 and records[0]["status"] == "ACTIVE", "Missing User event or duplicate"
        assert not call(GATEWAY,base+f"/patient/{did}",token=admin)
        record = base+"/"+str(records[0]["id"])
        person = call(GATEWAY,record+"/details",token=admin)["patient"]
        assert person["available"] and person["id"]==pid and person["fullName"]=="Demo PATIENT"
        request = http.Request(GATEWAY+base, headers={"Authorization":"Bearer "+admin, "Origin":"http://localhost:4200"})
        with http.urlopen(request, timeout=15) as response:
            assert response.headers.get_all("Access-Control-Allow-Origin") == ["http://localhost:4200"]
        print("MS5: User event, Feign directory, role, JWT and CORS checks OK", flush=True)
        appointment = call(GATEWAY,"/api/appointments","POST",
            dict(patientId=pid,doctorId=did,appointmentDate=date[:10],startTime="10:00",endTime="10:30",
                 reason="Demo",formData=dict(symptoms="Demo",reasonForVisit="Demo")),admin,201)["data"]
        diagnosis = "Demo MS5 "+suffix
        consultation = call(GATEWAY,"/api/consultations","POST",
            dict(appointmentId=appointment["id"],diagnosis=diagnosis,notes="Demo"),admin,201)["data"]
        cid = consultation["id"]
        wait(lambda: any(n["consultationId"]==cid and diagnosis in n["content"] for n in
                         call(GATEWAY,record+"/notes",token=admin)["content"]),45)
        call(GATEWAY,record+"/notes","POST",dict(doctorId=did,consultationId=cid+10000,content="Invalid"),admin,400)
        note = call(GATEWAY,record+"/notes","POST",dict(doctorId=did,consultationId=cid,content="Demo"),admin,201)
        call(GATEWAY,base+"/notes/"+str(note["id"]),"DELETE",token=admin,expected=204)
        assert call(GATEWAY,base+"/stats",token=admin)["totalRecords"]>=1
        print("MS5: RDV event, Feign valid/invalid consultation, notes and stats OK", flush=True)
        for resource, payload, field in (
            ("histories", dict(conditionName="Test", description="Demo"), "conditionName"),
            ("documents", dict(documentType="REPORT", fileName="test.pdf"), "fileName"),
        ):
            item = call(GATEWAY,record+"/"+resource,"POST",payload,admin,201)
            path = base+"/"+resource+"/"+str(item["id"])
            assert call(GATEWAY,path,token=admin)["recordId"] == records[0]["id"]
            payload[field] = "updated-"+payload[field]
            assert call(GATEWAY,path,"PUT",payload,admin)[field] == payload[field]
            call(GATEWAY,path,"DELETE",token=admin,expected=204)
        boundary = "medilink-" + suffix
        def upload(name, content, expected):
            data = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"{name}\"\r\n"
                    f"Content-Type: application/octet-stream\r\n\r\n").encode() + content + f"\r\n--{boundary}--\r\n".encode()
            request = http.Request(GATEWAY+record+"/documents/upload", data=data,
                headers={"Authorization":"Bearer "+admin, "Content-Type":"multipart/form-data; boundary="+boundary})
            try:
                response = http.urlopen(request, timeout=15)
            except urllib.error.HTTPError as error:
                response = error
            with response:
                assert response.status == expected
                return json.loads(response.read())
        upload("fake.pdf", b"not a pdf", 400)
        item = upload("synthetic.txt", b"synthetic content", 201)
        download = GATEWAY+base+"/documents/"+str(item["id"])+"/download"
        with http.urlopen(http.Request(download, headers={"Authorization":"Bearer "+admin}), timeout=15) as response:
            assert response.read() == b"synthetic content"
            assert response.headers["Content-Type"].startswith("application/octet-stream")
        call(GATEWAY,base+"/documents/"+str(item["id"]), "DELETE", token=admin, expected=204)
        print("MS5: upload content validation and download OK", flush=True)
        for fmt, signature in (("pdf", b"%PDF"), ("excel", b"PK")):
            request = http.Request(GATEWAY+base+"/export/"+fmt,headers={"Authorization":"Bearer "+admin})
            with http.urlopen(request,timeout=30) as response:
                assert response.read(len(signature)) == signature
        print("MS5: history and document metadata CRUD, PDF and Excel OK", flush=True)
    if billing:
        admin = login("ADMIN")[0]
        patient = login("PATIENT")[0]
        doctor = login("DOCTOR")[0]
        volunteer = login("VOLUNTEER")[0]
        for target in (GATEWAY,endpoint(8091)):
            call(target,"/api/invoices",expected=401)
            call(target,"/api/invoices",token=doctor,expected=403)
            call(target,"/api/invoices",token=volunteer,expected=403)
            call(target,"/api/payments",token=patient,expected=403)
        invoice_body = dict(invoiceNumber="DEMO-"+suffix,patientId=ids["PATIENT"],
            consultationId=cid if ms5 else None,totalAmount=100,status="PENDING",issueDate=date[:10],dueDate=end[:10],
            items=[dict(description="Fictitious service",quantity=2,unitPrice=50)])
        invoice=call(GATEWAY,"/api/invoices","POST",invoice_body,admin,201)
        inv=invoice["id"]
        call(GATEWAY,"/api/invoices","POST",invoice_body,admin,409)
        call(GATEWAY,"/api/invoices","POST",dict(invoice_body,invoiceNumber="BAD-"+suffix,totalAmount=99),admin,400)
        call(GATEWAY,"/api/invoices","POST",dict(invoice_body,invoiceNumber="BAD-ROLE-"+suffix,patientId=ids["DOCTOR"]),admin,400)
        assert call(GATEWAY,f"/api/invoices/{inv}/items",token=patient)[0]["lineTotal"]==100
        assert call(endpoint(8091),f"/api/invoices/{inv}",token=patient)["patientId"]==ids["PATIENT"]
        other=call(USER,"/api/users","POST",dict(keycloakId="synthetic-"+suffix,firstName="Fictitious",lastName="Other",
                    email="other-"+suffix+"@example.invalid",role="PATIENT",status="ACTIVE"),token=admin)["id"]
        if ms5:
            call(GATEWAY,"/api/invoices","POST",dict(invoice_body,invoiceNumber="WRONG-LINK-"+suffix,patientId=other),admin,400)
        foreign=call(GATEWAY,"/api/invoices","POST",dict(invoice_body,invoiceNumber="OTHER-"+suffix,
                        patientId=other,consultationId=None),admin,201)["id"]
        for target in (GATEWAY,endpoint(8091)):
            call(target,f"/api/invoices/{foreign}",token=patient,expected=403)
            call(target,f"/api/invoices/{foreign}/pdf",token=patient,expected=403)
            assert all(i["patientId"]==ids["PATIENT"] for i in call(target,"/api/invoices",token=patient))
        call(GATEWAY,"/api/invoices","POST",invoice_body,patient,403)
        assert "score" in call(GATEWAY,f"/api/risk/invoices/{inv}",token=admin)
        assert "reply" in call(GATEWAY,"/api/chat","POST",dict(message="Combien de factures"),admin)
        pay=dict(invoice=dict(id=inv),amount=40,method="CASH",status="COMPLETED",transactionReference="PAY-"+suffix)
        call(GATEWAY,"/api/payments","POST",pay,admin,201)
        call(GATEWAY,"/api/payments","POST",pay,admin,409)
        call(GATEWAY,"/api/payments","POST",dict(pay,amount=61,transactionReference="EXCESS-"+suffix),admin,400)
        call(GATEWAY,"/api/payments","POST",dict(pay,amount=60,transactionReference="FINAL-"+suffix),admin,201)
        assert call(GATEWAY,f"/api/invoices/{inv}",token=patient)["status"]=="PAID"
        request=http.Request(GATEWAY+f"/api/invoices/{inv}/pdf",headers={"Authorization":"Bearer "+patient,"Origin":"http://localhost:4200"})
        with http.urlopen(request,timeout=20) as response:
            assert response.read(4)==b"%PDF"
            assert response.headers.get_all("Access-Control-Allow-Origin")==["http://localhost:4200"]
        print("Billing: active profile, owner, roles, references, line totals, duplicate, payment, risk, chat and PDF OK",flush=True)
        # Technical Rabbit test only, no automatic invoicing contract.
        request=http.Request(endpoint(8091)+"/api/rabbit-test/send",method="POST",headers={"Authorization":"Bearer "+admin})
        try:
            http.urlopen(request,timeout=10)
            raise AssertionError("Technical Rabbit endpoint enabled")
        except urllib.error.HTTPError as error:
            assert error.code in (403,404)
    if "--event-advanced-demo" in sys.argv:
        admin = login("ADMIN")[0]
        patient = login("PATIENT")[0]
        volunteer = login("VOLUNTEER")[0]
        for i in range(8):
            start = (dt.datetime.now() + dt.timedelta(days=1+i%4)).replace(hour=9,minute=0,second=0,microsecond=0)
            body = dict(title=f"Atelier fictif {i+1:02d}", description="Données de démonstration isolées",
                        type=["AWARENESS","SCREENING","WORKSHOP","CONFERENCE"][i%4],
                        city=["Tunis","Sfax","Sousse"][i%3], location="Centre fictif",
                        startDate=start.isoformat(),endDate=(start+dt.timedelta(hours=4)).isoformat(),
                        capacity=5+i,organizerId=ids["ADMIN"])
            event_id=call(GATEWAY,"/api/events","POST",body,admin,201)["id"]
            if i<6:
                call(GATEWAY,f"/api/events/{event_id}/status?status=PUBLISHED","PATCH",token=admin)
                reg=call(GATEWAY,"/api/registrations","POST",dict(eventId=event_id,userId=ids["PATIENT"]),patient,201)["id"]
                if i%2==0:
                    call(GATEWAY,f"/api/registrations/{reg}/confirm","PATCH",token=admin)
                if i>=3:
                    title, description = [("Accueil et communication", "Accueil et orientation"),
                                          ("Logistique solidaire", "Organisation et préparation du matériel"),
                                          ("Animation de prévention", "Animation, communication et travail en équipe")][i-3]
                    call(GATEWAY,"/api/missions","POST",dict(eventId=event_id,title=title,description=description,
                        requiredVolunteers=3,startTime=start.isoformat(),endTime=(start+dt.timedelta(hours=2)).isoformat()),admin,201)
                if i<3:
                    mission=call(GATEWAY,"/api/missions","POST",dict(eventId=event_id,title=f"Accueil fictif {i+1}",
                        description="Mission de démonstration",requiredVolunteers=2,startTime=start.isoformat(),
                        endTime=(start+dt.timedelta(hours=2)).isoformat()),admin,201)["id"]
                    app=call(GATEWAY,"/api/applications","POST",dict(missionId=mission,userId=ids["VOLUNTEER"]),volunteer,201)["id"]
                    if i==0: call(GATEWAY,f"/api/applications/{app}/accept","PATCH",token=admin)
                    if i==1: call(GATEWAY,f"/api/applications/{app}/reject","PATCH",token=admin)
            elif i==6:
                call(GATEWAY,f"/api/events/{event_id}/status?status=CANCELLED","PATCH",token=admin)
        admin_page=call(GATEWAY,"/api/events/search?keyword=Atelier%20fictif&size=5&sort=title,asc",token=admin)
        assert admin_page["totalElements"]==8 and len(admin_page["content"])==5
        patient_page=call(GATEWAY,"/api/events/search?keyword=Atelier%20fictif&status=DRAFT",token=patient)
        assert patient_page["totalElements"]==0
        call(GATEWAY,"/api/events/statistics",token=patient,expected=403)
        assert len(call(GATEWAY,"/api/events/statistics",token=admin)["charts"])==8
        print("Advanced Event: isolated fixtures, search, pagination, visibility and analytics OK",flush=True)
    if angular_demo:
        with (logs/"angular.log").open("wb") as output:
            processes.append(subprocess.Popen(["node", "node_modules/@angular/cli/bin/ng.js", "serve",
                "--host", "localhost", "--port", str(4200+offset)], cwd=ROOT/"frontend", stdout=output,
                stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)))
        wait(lambda: http.urlopen(f"http://localhost:{4200+offset}", timeout=5).status==200,120)
        print("Angular ready",flush=True)
    if "--background" in sys.argv:
        print("Fictitious profile IDs:", ids, flush=True)
        print("READY. Stop file:", logs/"stop", flush=True)
        while not (logs/"stop").exists():
            if any(proc.poll() is not None for proc in processes):
                exited = [(Path(str(proc.args[0])).name,
                           Path(str(proc.args[-1])).name if str(proc.args[-1]).endswith(".jar") else
                           ("Angular" if "serve" in proc.args else "RDV"), proc.returncode)
                          for proc in processes if proc.poll() is not None]
                raise RuntimeError(f"Demo service stopped unexpectedly: {exited}")
            time.sleep(2)
    elif "--hold" in sys.argv:
        print("Fictitious profile IDs:", ids, flush=True)
        input("Press Enter to stop this isolated demo.")
finally:
    for proc in reversed(processes):
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(timeout=20)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait(timeout=10)
    for name in reversed(containers):
        docker("stop",name)
    print("Logs:",logs,flush=True)
