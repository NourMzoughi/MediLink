"""Generate local development credentials once, without printing them."""
from pathlib import Path
import secrets

folder = Path(__file__).resolve().parent
keys = (folder / ".env.example").read_text(encoding="utf-8").splitlines()
values = []
for line in keys:
    key = line.split("=", 1)[0]
    if key == "KC_BOOTSTRAP_ADMIN_USERNAME":
        value = "kc-" + secrets.token_hex(6)
    else:
        value = secrets.token_urlsafe(32)
    values.append(f"{key}={value}")

try:
    with (folder / ".env").open("x", encoding="ascii") as output:
        output.write("\n".join(values) + "\n")
    print("Created docker/keycloak/.env")
except FileExistsError:
    print("Keeping existing docker/keycloak/.env")
