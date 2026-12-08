"""Research-only opaque message relay. Deploy behind a TLS reverse proxy.
No earthquake classification or public alerts. Python standard library only."""
import os
import hmac
import sqlite3
import hashlib
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

LIMIT = 65536
TTL = 300

def serve():
    token = os.environ["SEISMOGUARD_RELAY_TOKEN"]
    if len(token) < 32 or not token.isascii() or not all(33 <= ord(c) <= 126 for c in token):
        raise ValueError("Configure a strong ASCII relay token")
    db = sqlite3.connect(os.environ.get("SEISMOGUARD_RELAY_DB", "relay.sqlite3"))
    db.execute("CREATE TABLE IF NOT EXISTS messages (id INTEGER PRIMARY KEY, digest TEXT UNIQUE, received INTEGER, payload BLOB)")
    db.commit()

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, fmt, *args):
            pass

        def reply(self, status, body=b""):
            self.send_response(status)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_POST(self):
            self.connection.settimeout(10)
            if self.path != "/research":
                return self.reply(404)
            supplied = self.headers.get("Authorization", "")
            if not hmac.compare_digest(supplied.encode(), ("Bearer " + token).encode()):
                return self.reply(401)
            if self.headers.get("Transfer-Encoding") or self.headers.get("Content-Type") != "application/octet-stream":
                return self.reply(400)
            try:
                length = int(self.headers.get("Content-Length", "0"))
            except ValueError:
                return self.reply(400)
            if not 1 <= length <= LIMIT:
                return self.reply(413)
            try:
                payload = self.rfile.read(length)
            except OSError:
                return
            if len(payload) != length:
                return self.reply(400)
            now = int(time.time())
            digest = hashlib.sha256(payload).hexdigest()
            with db:
                db.execute("DELETE FROM messages WHERE received < ?", (now-TTL,))
                if db.execute("SELECT COUNT(*) FROM messages").fetchone()[0] >= 1000:
                    return self.reply(503)
                db.execute("INSERT OR IGNORE INTO messages(digest,received,payload) VALUES(?,?,?)",
                           (digest,now,payload))
            self.reply(200, digest.encode("ascii"))

    HTTPServer(("127.0.0.1", int(os.environ.get("PORT", "8080"))), Handler).serve_forever()

if __name__ == "__main__":
    serve()
