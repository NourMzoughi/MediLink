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
GATEWAY = "http://127.0.0.1:9000"
EVENT = "http://127.0.0.1:8087"
USER = "http://127.0.0.1:8081"
env = dict(line.split("=", 1) for line in (ROOT / "docker/keycloak/.env").read_text().splitlines())
suffix = secrets.token_hex(4)
password = secrets.token_hex(24)
logs = Path(tempfile.mkdtemp(prefix="medilink-security-"))
processes = []
containers = []
angular_demo = "--angular-demo" in sys.argv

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
    docker("run", "-d", "--name", name, *args)
    containers.append(name)
    return name

def service(name, port, **extra):
    jar = next((ROOT / name / "target").glob("*.jar"))
    java = Path(os.environ["JAVA_HOME"]) / "bin/java.exe"
    logfile = (logs / (name + ".log")).open("wb")
    settings = dict(os.environ, SERVER_PORT=str(port), SERVER_BIND_ADDRESS="127.0.0.1",
                    EUREKA_URL="http://127.0.0.1:8761/eureka/", EUREKA_ENABLED="true",
                    EUREKA_INSTANCE_HOSTNAME="127.0.0.1", EUREKA_INSTANCE_IP_ADDRESS="127.0.0.1",
                    EUREKA_CLIENT_REGISTRY_FETCH_INTERVAL_SECONDS="5", **extra)
    proc = subprocess.Popen([str(java), "-jar", str(jar)], env=settings, stdout=logfile, stderr=subprocess.STDOUT,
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
    for port in (9000,8087,8081,8084,8085,8761,8888,15435,13309,15675) + ((8090,13310,4200) if angular_demo else ()):
        with socket.socket() as sock:
            assert sock.connect_ex(("127.0.0.1",port)) != 0, f"Port occupied: {port}"
    pg = container("pg", "-p","127.0.0.1:15435:5432","-e","POSTGRES_USER=demo","-e","POSTGRES_PASSWORD="+password,
                   "-e","POSTGRES_DB=events","postgres:17-alpine")
    mysql = container("mysql","-p","127.0.0.1:13309:3306","-e","MYSQL_DATABASE=users_demo","-e","MYSQL_USER=demo",
                      "-e","MYSQL_PASSWORD="+password,"-e","MYSQL_RANDOM_ROOT_PASSWORD=yes","mysql:8.0")
    rabbit = container("rabbit","-p","127.0.0.1:15675:5672","-e","RABBITMQ_DEFAULT_USER=demo","-e",
                       "RABBITMQ_DEFAULT_PASS="+password,"rabbitmq:4.2-management")
    def healthy(name, *args):
        return subprocess.run(["docker","exec",name,*args], stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode==0
    wait(lambda: healthy(pg,"pg_isready","-h","127.0.0.1","-U","demo"))
    docker("exec",pg,"createdb","-U","demo","forum")
    wait(lambda: healthy(mysql,"mysql","-h","127.0.0.1","-udemo","-p"+password,"users_demo","-e","SELECT 1"),120)
    wait(lambda: healthy(rabbit,"rabbitmq-diagnostics","-q","ping"),120)
    if angular_demo:
        rdv = container("rdv", "-p","127.0.0.1:13310:3306","-e","MYSQL_DATABASE=rdv_demo","-e","MYSQL_USER=demo",
                        "-e","MYSQL_PASSWORD="+password,"-e","MYSQL_RANDOM_ROOT_PASSWORD=yes","mysql:8.0")
        wait(lambda: healthy(rdv,"mysql","-h","127.0.0.1","-udemo","-p"+password,"rdv_demo","-e","SELECT 1"),120)
    roles = ["ADMIN","PATIENT","DOCTOR","VOLUNTEER"]
    identities = {role: login(role) for role in roles}
    print("Four PKCE logins OK",flush=True)
    service("eureka-server",8761)
    wait(lambda: call("http://127.0.0.1:8761","/eureka/apps") is not None)
    service("config-server",8888)
    wait(lambda: call("http://127.0.0.1:8888","/event-volunteer-service/default")["propertySources"])
    service("user-service",8081, SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:13309/users_demo?allowPublicKeyRetrieval=true&sslMode=DISABLED",
            SPRING_DATASOURCE_USERNAME="demo", USER_DB_PASSWORD=password)
    wait(lambda: isinstance(call(USER,"/api/users"),list))
    ids = {}
    for role,(token,sub) in identities.items():
        ids[role] = call(USER,"/api/users","POST",dict(keycloakId=sub,firstName="Demo",lastName=role,
                    email=role.lower()+"@example.invalid",role=role,status="ACTIVE"))["id"]
        assert call(USER,"/internal/users/me",token=token)["id"]==ids[role]
    mq = dict(RABBITMQ_HOST="127.0.0.1",RABBITMQ_PORT="15675",RABBITMQ_USER="demo",RABBITMQ_PASSWORD=password)
    service("event-volunteer-service",8087,EVENT_DB_URL="jdbc:postgresql://127.0.0.1:15435/events",EVENT_DB_USER="demo",POSTGRES_PASSWORD=password,**mq)
    service("blood-donation-service",8085,DB_URL="jdbc:h2:mem:security;DB_CLOSE_DELAY=-1",DB_USERNAME="sa",DB_PASSWORD="",SEED_DATA="false",USER_VALIDATION_ENABLED="true",**mq)
    service("forum-service",8084,DB_URL="jdbc:postgresql://127.0.0.1:15435/forum",DB_USERNAME="demo",DB_PASSWORD=password,FORUM_EVENTS_ENABLED="true",FORUM_HEALTH_EVENTS_ENABLED="true",USER_VALIDATION_ENABLED="true",**mq)
    if angular_demo:
        rdv_env = dict(os.environ, PORT="8090", DB_HOST="127.0.0.1", DB_PORT="13310", DB_USER="demo",
                       DB_NAME="rdv_demo", DB_PASSWORD=password, USER_SERVICE_URL=USER+"/api/users",
                       EUREKA_SERVER_HOST="127.0.0.1", RABBITMQ_URL="amqp://demo:"+password+"@127.0.0.1:15675")
        with (logs/"appointment-service.log").open("wb") as output:
            processes.append(subprocess.Popen(["node", "dist/server.js"], cwd=ROOT/"appointment-service",
                env=rdv_env, stdout=output, stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)))
        wait(lambda: isinstance(call("http://127.0.0.1:8090","/api/appointments"),list))
    service("api-gateway",9000)
    admin=identities["ADMIN"][0]
    patient=identities["PATIENT"][0]
    volunteer=identities["VOLUNTEER"][0]
    doctor=identities["DOCTOR"][0]
    wait(lambda: isinstance(call(EVENT,"/api/events",token=admin),list),180)
    wait(lambda: isinstance(call(GATEWAY,"/api/events",token=admin),list),180)
    if angular_demo:
        wait(lambda: isinstance(call(GATEWAY,"/api/appointments",token=admin),list),180)
        for role,(token,sub) in identities.items():
            assert call(GATEWAY,"/api/users/me",token=token)["id"]==ids[role]
        call(GATEWAY,"/api/users/me",expected=401)
        call(GATEWAY,"/api/users",token=patient,expected=403)
        print("Gateway current profiles and RDV verified",flush=True)
    wait(lambda: isinstance(call("http://127.0.0.1:8085","/api/campagnes"),list),180)
    wait(lambda: isinstance(call("http://127.0.0.1:8084","/api/forum/categories"),list),180)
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
    original=call(USER,f"/api/users/{ids['PATIENT']}")
    for status in ("INACTIVE","SUSPENDED","ACTIVE"):
        original["status"]=status
        call(USER,f"/api/users/{ids['PATIENT']}","PUT",original)
        call(EVENT,"/api/events",token=patient,expected=200 if status=="ACTIVE" else 403)
    print("Gateway, Event, User ownership, DRAFT and roles OK",flush=True)
    wait(lambda: any(c.get("sourceEventId")==e for c in call("http://127.0.0.1:8085","/api/campagnes")),60)
    wait(lambda: body["title"] in json.dumps(call("http://127.0.0.1:8084","/api/forum/posts")),60)
    print("Blood and Forum received publication",flush=True)
    call(GATEWAY,"/api/events","OPTIONS",headers={"Origin":"http://localhost:4200","Access-Control-Request-Method":"GET","Access-Control-Request-Headers":"authorization"})
    print("CORS OK",flush=True)
    if angular_demo:
        with (logs/"angular.log").open("wb") as output:
            processes.append(subprocess.Popen(["node", "node_modules/@angular/cli/bin/ng.js", "serve",
                "--host", "localhost", "--port", "4200"], cwd=ROOT/"frontend", stdout=output,
                stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)))
        wait(lambda: http.urlopen("http://localhost:4200", timeout=5).status==200,120)
        print("Angular ready",flush=True)
    if "--background" in sys.argv:
        print("Fictitious profile IDs:", ids, flush=True)
        print("READY. Stop file:", logs/"stop", flush=True)
        while not (logs/"stop").exists():
            if any(proc.poll() is not None for proc in processes):
                raise RuntimeError("Demo service stopped unexpectedly")
            time.sleep(2)
    elif "--hold" in sys.argv:
        print("Fictitious profile IDs:", ids, flush=True)
        input("Press Enter to stop this isolated demo.")
finally:
    for proc in reversed(processes):
        if proc.poll() is None:
            proc.terminate()
            proc.wait(timeout=20)
    for name in reversed(containers):
        docker("stop",name)
    print("Logs:",logs,flush=True)
