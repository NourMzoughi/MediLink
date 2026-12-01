"""Run one MediLink component in the foreground from the common worktree."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import socket
import time
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
PORTS = {"eureka-server": 8761, "config-server": 8888, "api-gateway": 9000,
         "blood-donation-service": 8085, "event-volunteer-service": 8087}


def ready(url):
    try:
        with urlopen(Request(url, headers={"Accept": "application/json"}), timeout=2) as response:
            return response.status == 200
    except OSError:
        return False


def start_all(env_file):
    compose = ["docker", "compose", "--env-file", str(env_file.resolve()),
               "-f", str(ROOT / "docker/docker-compose.yml")]
    subprocess.run([*compose, "up", "-d", "--wait"], check=True)
    postgres = [*compose, "exec", "-T", "postgres"]
    exists = subprocess.check_output([*postgres, "psql", "-U", "healthevent", "-d", "postgres",
                                      "-Atc", "SELECT 1 FROM pg_database WHERE datname='healthevent_demo'"])
    if exists.strip() != b"1":
        subprocess.run([*postgres, "createdb", "-U", "healthevent", "healthevent_demo"], check=True)
    checks = [
        ("eureka-server", 8761, "/eureka/apps"),
        ("config-server", 8888, "/blood-donation-service/default"),
        ("user-mock", 8091, "/api/users/1001"),
        ("blood-donation-service", 8085, "/api/campagnes"),
        ("event-volunteer-service", 8087, "/api/events"),
        ("api-gateway", 9000, "/actuator/health"),
    ]
    for name, port, path in checks:
        url = f"http://127.0.0.1:{port}{path}"
        if ready(url):
            print(f"{name} déjà disponible sur {port}")
            continue
        with socket.socket() as sock:
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise SystemExit(f"Port {port} occupé, vérifier le processus avant de continuer.")
        folder = ROOT / ("event-volunteer-service" if name == "user-mock" else name) / "target"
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
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("service", choices=[*PORTS, "user-mock", "all"])
    parser.add_argument("--env-file", type=Path, default=ROOT / "docker/.env")
    args = parser.parse_args()
    if args.service == "all":
        return start_all(args.env_file)
    if args.service == "user-mock":
        return subprocess.call([sys.executable, str(ROOT / "event-volunteer-service/docs/user_service_mock.py")])

    module = ROOT / args.service
    jar = module / "target" / f"{args.service}-0.0.1-SNAPSHOT.jar"
    if not jar.exists():
        raise SystemExit(f"Construire {module.name} avec le Maven Wrapper avant le démarrage.")
    env = dict(os.environ, SERVER_PORT=str(PORTS[args.service]), SERVER_ADDRESS="127.0.0.1",
               EUREKA_INSTANCE_HOSTNAME="127.0.0.1", EUREKA_INSTANCE_IP_ADDRESS="127.0.0.1",
               EUREKA_ENABLED="true", EUREKA_CLIENT_REGISTRY_FETCH_INTERVAL_SECONDS="5",
               SPRING_PROFILES_ACTIVE="integration" if args.service != "config-server" else "native")
    if args.service in ("event-volunteer-service", "blood-donation-service"):
        compose = json.loads(subprocess.check_output([
            "docker", "compose", "--env-file", str(args.env_file.resolve()),
            "-f", str(ROOT / "docker/docker-compose.yml"), "config", "--format", "json"
        ], encoding="utf-8"))["services"]
        rabbit = compose["rabbitmq"]["environment"]
        env.update(RABBITMQ_USER=rabbit["RABBITMQ_DEFAULT_USER"],
                   RABBITMQ_PASSWORD=rabbit["RABBITMQ_DEFAULT_PASS"])
        if args.service == "event-volunteer-service":
            env.update(POSTGRES_PASSWORD=compose["postgres"]["environment"]["POSTGRES_PASSWORD"],
                       EVENT_DB_URL="jdbc:postgresql://localhost:5433/healthevent_demo")
        else:
            env.update(DB_URL="jdbc:h2:file:./data/integration/campaigns", DB_USERNAME="sa",
                       DB_PASSWORD="", SPRING_H2_CONSOLE_ENABLED="false", BLOOD_DONATION_SEED_DATA="false")
    log = module / "target" / "integration.log"
    return subprocess.call(["java", "-jar", str(jar), "--logging.file.name=" + str(log)], cwd=module, env=env)


if __name__ == "__main__":
    sys.exit(main())
