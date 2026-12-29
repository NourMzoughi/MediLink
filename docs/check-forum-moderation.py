"""Vérification de bout en bout de la modération IA des commentaires du Forum.

À lancer APRÈS « python -u docs/run-keycloak-security.py --angular-demo --background » (ligne READY).
Connexions PKCE réelles des comptes fictifs (docker/keycloak/.env), puis parcours via la Gateway :
commentaire correct publié, commentaire toxique signalé (FLAGGED) avec avertissement, masqué aux autres,
file de l'administrateur, validation, suppression, notifications RabbitMQ, statistiques du modèle ML.
Code de sortie 0 si tout est OK.
"""
import base64
import hashlib
import html
import http.cookiejar as cookies
import json
from pathlib import Path
import re
import secrets
import sys
import time
import urllib.error
import urllib.parse as url
import urllib.request as http

ROOT = Path(__file__).resolve().parents[1]
ISSUER = "http://localhost:8180/realms/medilink"
GATEWAY = "http://127.0.0.1:9000"
env = dict(line.split("=", 1) for line in (ROOT / "docker/keycloak/.env").read_text().splitlines() if "=" in line)
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
results = []


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(("[OK]    " if ok else "[ECHEC] ") + name + (" : " + str(detail) if detail else ""), flush=True)


class LocalRedirect(http.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return super().redirect_request(req, fp, code, msg, headers, newurl) if newurl.startswith("http://localhost:8180/") else None


def login(role):
    jar = cookies.CookieJar()
    browser = http.build_opener(LocalRedirect(), http.HTTPCookieProcessor(jar))
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
    callback, state = "https://oauth.pstmn.io/v1/callback", secrets.token_hex(16)
    params = dict(client_id="medilink-postman", redirect_uri=callback, response_type="code", scope="openid",
                  code_challenge=challenge, code_challenge_method="S256", state=state)
    page = browser.open(ISSUER + "/protocol/openid-connect/auth?" + url.urlencode(params), timeout=10).read().decode()
    action = html.unescape(re.search(r'<form[^>]+action="([^"]+)"', page)[1])
    data = url.urlencode(dict(username=role.lower() + ".medilink", password=env["DEMO_" + role + "_PASSWORD"])).encode()
    try:
        # cookie de session ajoute a la main (le CookieJar Python ignore parfois les cookies de « localhost »)
        browser.open(http.Request(action, data, headers={"Cookie": "; ".join(c.name + "=" + c.value for c in jar),
                                                         "Origin": "http://localhost:8180"}), timeout=10)
        raise AssertionError("pas de redirection après la connexion")
    except urllib.error.HTTPError as e:
        dest = e.headers["Location"]
    query = url.parse_qs(url.urlsplit(dest).query)
    if not dest.startswith(callback + "?") or query.get("state") != [state] or "code" not in query:
        raise AssertionError("connexion Keycloak refusee pour " + role)
    code = query["code"][0]
    data = url.urlencode(dict(grant_type="authorization_code", client_id="medilink-postman", redirect_uri=callback,
                              code=code, code_verifier=verifier)).encode()
    return json.load(http.urlopen(ISSUER + "/protocol/openid-connect/token", data, timeout=10))["access_token"]


def call(path, method="GET", data=None, token=None):
    req = http.Request(GATEWAY + path, method=method, data=None if data is None else json.dumps(data).encode(),
                       headers={"Accept": "application/json", "Content-Type": "application/json"})
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        resp = http.urlopen(req, timeout=40)
    except urllib.error.HTTPError as e:
        resp = e
    with resp:
        raw = resp.read()
        body = json.loads(raw) if raw and "json" in (resp.headers.get("Content-Type") or "") else None
        return resp.status, body


def comments(post_id, token):
    status, body = call(f"/api/forum/posts/{post_id}/comments?size=100", token=token)
    return [c["id"] for c in (body or {}).get("content", [])]


def wait_notification(user_id, token, predicate, seconds=40):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        _, items = call(f"/api/forum/notifications?userId={user_id}&size=50", token=token)
        found = next((n for n in items or [] if predicate(n)), None)
        if found:
            return found
        time.sleep(2)
    return None


tok = {role: login(role) for role in ("ADMIN", "PATIENT", "DOCTOR", "VOLUNTEER")}
ids = {role: call("/api/users/me", token=t)[1]["id"] for role, t in tok.items()}
print("Profils :", ids, flush=True)

_, cats = call("/api/forum/categories", token=tok["DOCTOR"])
status, post = call("/api/forum/posts", "POST", dict(categoryId=cats[0]["id"], authorId=ids["DOCTOR"],
                    title="Modération IA " + secrets.token_hex(3), content="Discussion de test de la modération IA des commentaires."),
                    tok["DOCTOR"])
check("Discussion créée par le médecin", status == 201, f"HTTP {status}")
pid = post["id"]

# 1. commentaire correct
status, ok = call(f"/api/forum/posts/{pid}/comments", "POST",
                  dict(authorId=ids["PATIENT"], content="Merci docteur, vos conseils sont très clairs."), tok["PATIENT"])
check("Commentaire respectueux publié (VISIBLE)", status == 201 and ok["moderationStatus"] == "VISIBLE",
      f"score {ok and ok.get('toxicityScore')}/100, niveau {ok and ok.get('toxicityLevel')}")

# 2. commentaire toxique
status, bad = call(f"/api/forum/posts/{pid}/comments", "POST",
                   dict(authorId=ids["PATIENT"], content="T'es un connard, ferme ta gueule !"), tok["PATIENT"])
flagged = status == 201 and bad["moderationStatus"] == "FLAGGED"
check("Commentaire insultant signalé automatiquement (FLAGGED)", flagged,
      f"score {bad and bad.get('toxicityScore')}/100, niveau {bad and bad.get('toxicityLevel')}, {bad and bad.get('toxicityCategories')}")
check("Message d'avertissement renvoyé à l'auteur", bool(bad and bad.get("warning")), bad and (bad.get("warning") or "")[:70])
bid = bad["id"]
check("Commentaire signalé masqué aux autres membres", bid not in comments(pid, tok["VOLUNTEER"]))
check("L'auteur voit son commentaire signalé", bid in comments(pid, tok["PATIENT"]))

# 3. obfuscation (NLP) et insulte hors lexique (ML)
_, leet = call(f"/api/forum/posts/{pid}/comments", "POST", dict(authorId=ids["VOLUNTEER"], content="c0nn4rd va"), tok["VOLUNTEER"])
check("NLP : insulte déformée « c0nn4rd » détectée", leet and leet["moderationStatus"] == "FLAGGED", f"score {leet and leet.get('toxicityScore')}")
status, res = call("/api/forum/moderation/toxicity/check", "POST", {"text": "Espèce de cafard répugnant"}, tok["ADMIN"])
check("ML : insulte absente du lexique détectée par le modèle", status == 200 and res["flagged"] and res["lexiconScore"] == 0,
      f"ML {res and res.get('mlScore')} %, score {res and res.get('score')}, moteur {res and res.get('engine')}")
status, res = call("/api/forum/moderation/toxicity/check", "POST", {"text": "J'ai un parasite intestinal, est-ce grave ?"}, tok["ADMIN"])
check("Pas de faux positif sur le vocabulaire médical", status == 200 and not res["flagged"], f"score {res and res.get('score')}")

# 4. administrateur
status, _ = call("/api/forum/moderation/comments", token=tok["PATIENT"])
check("File de modération interdite à un patient (403)", status == 403, f"HTTP {status}")
status, queue = call("/api/forum/moderation/comments?status=FLAGGED&size=100", token=tok["ADMIN"])
check("File de modération de l'administrateur", status == 200 and any(c["id"] == bid for c in queue["content"]),
      f"{queue and queue.get('totalElements')} signalé(s)")
note = wait_notification(ids["ADMIN"], tok["ADMIN"], lambda n: n.get("type") == "FORUM_COMMENT_FLAGGED" and n.get("postId") == pid)
check("Notification RabbitMQ aux administrateurs (FORUM_COMMENT_FLAGGED)", note is not None, note and note.get("title"))
status, approved = call(f"/api/forum/moderation/comments/{bid}/approve", "PATCH", {}, tok["ADMIN"])
check("L'administrateur valide le commentaire", status == 200 and approved["moderationStatus"] == "APPROVED", f"HTTP {status}")
check("Commentaire validé visible par tous", bid in comments(pid, tok["VOLUNTEER"]))
note = wait_notification(ids["PATIENT"], tok["PATIENT"], lambda n: n.get("type") == "FORUM_COMMENT_MODERATED" and n.get("postId") == pid)
check("Notification à l'auteur : commentaire validé", note is not None, note and note.get("title"))
status, _ = call(f"/api/forum/moderation/comments/{leet['id']}?reason=Insulte", "DELETE", token=tok["ADMIN"])
check("L'administrateur supprime un commentaire signalé", status == 204, f"HTTP {status}")
note = wait_notification(ids["VOLUNTEER"], tok["VOLUNTEER"], lambda n: n.get("type") == "FORUM_COMMENT_MODERATED" and n.get("postId") == pid)
check("Notification à l'auteur : commentaire supprimé", note is not None, note and note.get("title"))

status, stats = call("/api/forum/moderation/comments/stats", token=tok["ADMIN"])
m = (stats or {}).get("model", {})
check("Statistiques et qualité du modèle ML", status == 200 and m.get("accuracy", 0) > 0.7,
      f"accuracy {m.get('accuracy')}, precision {m.get('precision')}, recall {m.get('recall')}, F1 {m.get('f1')}, IA générative : {stats and stats.get('llmAvailable')}")

failed = [r for r in results if not r[1]]
print(f"\n{len(results) - len(failed)}/{len(results)} vérifications OK", flush=True)
sys.exit(1 if failed else 0)
