"""Local demonstration of the proposed user-service contract."""

import argparse
import json
import threading
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ACTIVE_USERS = {1001, 1002, 1003, 1004}
INACTIVE_USER = 1099
APP = "USER-SERVICE"
HOST = "127.0.0.1"


class Users(BaseHTTPRequestHandler):
    def do_GET(self):
        prefix = "/api/users/"
        suffix = self.path.removeprefix(prefix)
        user_id = int(suffix) if self.path.startswith(prefix) and suffix.isascii() and suffix.isdigit() else None
        active = user_id in ACTIVE_USERS
        if not active and user_id != INACTIVE_USER:
            self.send_error(404)
            return
        body = json.dumps({"id": user_id, "active": active}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def eureka_request(method, url, data=None):
    request = urllib.request.Request(url, data, {"Content-Type": "application/json"}, method=method)
    with urllib.request.urlopen(request, timeout=3):
        pass


def maintain_registration(root, port, stop):
    instance_id = f"medilink-user-mock:{port}"
    app_url = f"{root.rstrip('/')}/apps/{APP}"
    instance_url = f"{app_url}/{instance_id}"
    instance = {
        "instanceId": instance_id, "hostName": HOST, "app": APP, "ipAddr": HOST,
        "status": "UP", "port": {"$": port, "@enabled": "true"},
        "securePort": {"$": 443, "@enabled": "false"},
        "vipAddress": APP.lower(), "dataCenterInfo": {
            "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo", "name": "MyOwn"
        },
    }
    registered = False
    while not stop.is_set():
        try:
            if registered:
                eureka_request("PUT", instance_url)
            else:
                eureka_request("POST", app_url, json.dumps({"instance": instance}).encode())
                print(f"Mock {APP} enregistré dans Eureka sur {HOST}:{port}", flush=True)
                registered = True
        except OSError as exc:
            registered = False
            print(f"Eureka indisponible, nouvel essai dans 10 s ({type(exc).__name__})", flush=True)
        stop.wait(10)
    if registered:
        try:
            eureka_request("DELETE", instance_url)
        except OSError:
            pass


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8091)
    parser.add_argument("--eureka", default="http://127.0.0.1:8761/eureka")
    args = parser.parse_args()
    stopped = threading.Event()
    with ThreadingHTTPServer((HOST, args.port), Users) as server:
        registration = threading.Thread(target=maintain_registration, args=(args.eureka, args.port, stopped))
        registration.start()
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            stopped.set()
            registration.join()
