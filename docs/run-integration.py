"""Run one MediLink component in the foreground from the common worktree."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import socket
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
GATEWAY_PORT = int(os.environ.get("MEDILINK_GATEWAY_PORT", "9000"))
PORTS = {"eureka-server": 8761, "config-server": 8888, "api-gateway": GATEWAY_PORT,
         "user-service": 8081, "blood-donation-service": 8085, "event-volunteer-service": 8087,
         "appointment-service": 8090, "forum-service": 8084}


def ready(url):
    try:
        with urlopen(Request(url, headers={"Accept": "application/json"}), timeout=2) as response:
            return response.status == 200
    except OSError:
        return False


USER_ENV = ROOT / "docker/.env.user-demo"
RDV_ENV = ROOT / "docker/.env.rdv-demo"


def registered_users():
    request = Request("http://127.0.0.1:8761/eureka/apps/USER-SERVICE",
                      headers={"Accept": "application/json"})
    try:
        with urlopen(request, timeout=2) as response:
            return json.load(response)["application"]["instance"]
    except HTTPError as error:
        if error.code == 404:
            return []
        raise


def start_all(env_file):
    import secrets
    if not USER_ENV.exists():
        with USER_ENV.open("x", encoding="ascii") as credentials:
            credentials.write("USER_DB_PASSWORD=" + secrets.token_hex(32) + "\n")
    if not RDV_ENV.exists():
        with RDV_ENV.open("x", encoding="ascii") as credentials:
            credentials.write("RDV_DB_PASSWORD=" + secrets.token_hex(32) + "\n")
    subprocess.run(["docker", "compose", "--env-file", str(USER_ENV), "--env-file", str(RDV_ENV),
                    "-f", str(ROOT / "docker/user-demo.yml"), "-f", str(ROOT / "docker/rdv-demo.yml"),
                    "up", "-d", "--wait"], check=True)
    compose = ["docker", "compose", "--env-file", str(env_file.resolve()),
               "-f", str(ROOT / "docker/docker-compose.yml")]
    subprocess.run([*compose, "up", "-d", "--wait"], check=True)
    postgres = [*compose, "exec", "-T", "postgres"]
    exists = subprocess.check_output([*postgres, "psql", "-U", "healthevent", "-d", "postgres",
                                      "-Atc", "SELECT 1 FROM pg_database WHERE datname='healthevent_demo'"])
    if exists.strip() != b"1":
        subprocess.run([*postgres, "createdb", "-U", "healthevent", "healthevent_demo"], check=True)
    forum_exists = subprocess.check_output([*postgres, "psql", "-U", "healthevent", "-d", "postgres",
                                            "-Atc", "SELECT 1 FROM pg_database WHERE datname='forum_demo'"])
    if forum_exists.strip() != b"1":
        subprocess.run([*postgres, "createdb", "-U", "healthevent", "forum_demo"], check=True)
    checks = [
        ("eureka-server", 8761, "/eureka/apps"),
        ("config-server", 8888, "/blood-donation-service/default"),
        ("config-server", 8888, "/forum-service/default"),
        ("user-service", 8081, "/api/users"),
        ("blood-donation-service", 8085, "/api/campagnes"),
        ("event-volunteer-service", 8087, "/api/events"),
        ("forum-service", 8084, "/api/forum/categories"),
        ("appointment-service", 8090, "/api/appointments"),
        ("api-gateway", GATEWAY_PORT, "/actuator/health"),
    ]
    for name, port, path in checks:
        if name == "user-service":
            for instance in registered_users():
                if int(instance["port"]["$"]) != port:
                    raise SystemExit(f"Instance USER-SERVICE à vérifier dans Eureka : {instance['instanceId']}")
        url = f"http://127.0.0.1:{port}{path}"
        if ready(url):
            print(f"{name} déjà disponible sur {port}")
            continue
        with socket.socket() as sock:
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise SystemExit(f"Port {port} occupé, vérifier le processus avant de continuer.")
        folder = ROOT / name / "target"
        folder.mkdir(exist_ok=True)
        with (folder / (name + "-startup.log")).open("ab") as log:
            proc = subprocess.Popen([sys.executable, __file__, name, "--env-file", str(env_file.resolve())],
                                    stdout=log, stderr=log, stdin=subprocess.DEVNULL,
                                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        for _ in range(90):
            if ready(url):
                break
            if proc.poll() is not None:
                raise SystemExit(f"Échec de {name}. Consulter {folder}.")
            time.sleep(1)
        else:
            raise SystemExit(f"{name} ne répond pas sur {url}.")
    for _ in range(90):
        try:
            instances = registered_users()
            if len(instances) == 1 and instances[0]["status"] == "UP" and int(instances[0]["port"]["$"]) == 8081:
                if all(ready(f"http://127.0.0.1:{GATEWAY_PORT}" + path) for path in
                       ("/api/users", "/api/events", "/api/forum/categories", "/api/appointments", "/api/campagnes")):
                    return 0
        except OSError:
            pass
        time.sleep(1)
    raise SystemExit("Vérifier le registre USER-SERVICE et les routes Gateway.")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("service", choices=[*PORTS, "all"])
    parser.add_argument("--env-file", type=Path, default=ROOT / "docker/.env")
    args = parser.parse_args()
    if args.service == "all":
        return start_all(args.env_file)

    module = ROOT / args.service
    jar = module / "target" / f"{args.service}-0.0.1-SNAPSHOT.jar"
    if args.service != "appointment-service" and not jar.exists():
        raise SystemExit(f"Construire {module.name} avec le Maven Wrapper avant le démarrage.")
    env = dict(os.environ, SERVER_PORT=str(PORTS[args.service]), SERVER_ADDRESS="127.0.0.1",
               EUREKA_INSTANCE_HOSTNAME="127.0.0.1", EUREKA_INSTANCE_IP_ADDRESS="127.0.0.1",
               EUREKA_ENABLED="true", EUREKA_CLIENT_REGISTRY_FETCH_INTERVAL_SECONDS="5",
               SPRING_PROFILES_ACTIVE="integration" if args.service != "config-server" else "native")
    if args.service == "user-service":
        env["USER_DB_PASSWORD"] = USER_ENV.read_text().strip().split("=", 1)[1]
        env["USER_EVENTS_ENABLED"] = "true"
    if args.service in ("event-volunteer-service", "user-service", "forum-service"):
        env["SPRING_PROFILES_ACTIVE"] = "integration,user-demo"
    if args.service in ("event-volunteer-service", "blood-donation-service", "forum-service", "appointment-service", "user-service"):
        compose = json.loads(subprocess.check_output([
            "docker", "compose", "--env-file", str(args.env_file.resolve()),
            "-f", str(ROOT / "docker/docker-compose.yml"), "config", "--format", "json"
        ], encoding="utf-8"))["services"]
        rabbit = compose["rabbitmq"]["environment"]
        env.update(RABBITMQ_USER=rabbit["RABBITMQ_DEFAULT_USER"],
                   RABBITMQ_PASSWORD=rabbit["RABBITMQ_DEFAULT_PASS"])
        if args.service == "user-service":
            pass
        elif args.service == "appointment-service":
            from urllib.parse import quote
            env.update(PORT="8090", DB_HOST="127.0.0.1", DB_PORT="3308", DB_USER="rdv_demo",
                       DB_NAME="rdv_demo", DB_PASSWORD=RDV_ENV.read_text().strip().split("=", 1)[1],
                       USER_SERVICE_URL="http://127.0.0.1:8081/api/users",
                       RABBITMQ_URL="amqp://" + quote(env["RABBITMQ_USER"], safe="") + ":" +
                       quote(env["RABBITMQ_PASSWORD"], safe="") + "@127.0.0.1:5672")
            return subprocess.call(["node", "dist/server.js"], cwd=module, env=env)
        if args.service == "forum-service":
            env.update(DB_URL="jdbc:postgresql://127.0.0.1:5433/forum_demo", DB_USERNAME="healthevent",
                       DB_PASSWORD=compose["postgres"]["environment"]["POSTGRES_PASSWORD"],
                       USER_SERVICE_URL="", USER_VALIDATION_ENABLED="true")
        elif args.service == "event-volunteer-service":
            env.update(POSTGRES_PASSWORD=compose["postgres"]["environment"]["POSTGRES_PASSWORD"],
                       EVENT_DB_URL="jdbc:postgresql://localhost:5433/healthevent_demo")
        else:
            env.update(DB_URL="jdbc:h2:file:./data/integration/campaigns", DB_USERNAME="sa",
                       DB_PASSWORD="", SPRING_H2_CONSOLE_ENABLED="false", BLOOD_DONATION_SEED_DATA="false", USER_VALIDATION_ENABLED="true")
    log = module / "target" / "integration.log"
    return subprocess.call(["java", "-jar", str(jar), "--logging.file.name=" + str(log)], cwd=module, env=env)


if __name__ == "__main__":
    sys.exit(main())
