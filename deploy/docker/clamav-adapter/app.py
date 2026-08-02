import hmac
import json
import os
import socket
import struct
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


API_KEY = os.environ.get("CLAMAV_ADAPTER_API_KEY", "")
CLAMAV_HOST = os.environ.get("CLAMAV_HOST", "clamav")
CLAMAV_PORT = int(os.environ.get("CLAMAV_PORT", "3310"))
LISTEN_PORT = int(os.environ.get("CLAMAV_ADAPTER_PORT", "8080"))
MAX_BYTES = int(os.environ.get("CLAMAV_ADAPTER_MAX_BYTES", str(100 * 1024 * 1024)))
TIMEOUT_SECONDS = float(os.environ.get("CLAMAV_ADAPTER_TIMEOUT_SECONDS", "60"))
CHUNK_SIZE = 64 * 1024


class ScanHandler(BaseHTTPRequestHandler):
    server_version = "LuckyClamavAdapter/1.0"

    def do_GET(self):
        if self.path != "/health":
            self._json(HTTPStatus.NOT_FOUND, {"status": "NOT_FOUND"})
            return
        self._json(HTTPStatus.OK, {"status": "UP"})

    def do_POST(self):
        if self.path != "/api/v1/scan":
            self._json(HTTPStatus.NOT_FOUND, {"status": "NOT_FOUND"})
            return
        if not API_KEY:
            self._json(HTTPStatus.SERVICE_UNAVAILABLE, {"status": "ERROR", "detail": "api key not configured"})
            return
        if not hmac.compare_digest(self.headers.get("X-Api-Key", ""), API_KEY):
            self._json(HTTPStatus.UNAUTHORIZED, {"status": "UNAUTHORIZED"})
            return

        content_length = self.headers.get("Content-Length")
        if not content_length:
            self._json(HTTPStatus.LENGTH_REQUIRED, {"status": "ERROR", "detail": "Content-Length is required"})
            return
        size = int(content_length)
        if size > MAX_BYTES:
            self._json(HTTPStatus.REQUEST_ENTITY_TOO_LARGE, {"status": "ERROR", "detail": "file exceeds scan limit"})
            return

        try:
            result = scan_stream(self.rfile, size)
            self._json(HTTPStatus.OK, result)
        except Exception as exc:
            self._json(HTTPStatus.BAD_GATEWAY, {"status": "ERROR", "engine": "clamav", "detail": str(exc)})

    def log_message(self, fmt, *args):
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)

    def _json(self, status, payload):
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def scan_stream(source, size):
    with socket.create_connection((CLAMAV_HOST, CLAMAV_PORT), timeout=TIMEOUT_SECONDS) as sock:
        sock.settimeout(TIMEOUT_SECONDS)
        sock.sendall(b"zINSTREAM\0")

        remaining = size
        while remaining > 0:
            chunk = source.read(min(CHUNK_SIZE, remaining))
            if not chunk:
                break
            remaining -= len(chunk)
            sock.sendall(struct.pack(">I", len(chunk)))
            sock.sendall(chunk)

        if remaining != 0:
            raise IOError("request body ended before Content-Length")

        sock.sendall(struct.pack(">I", 0))
        response = read_clamd_response(sock)
        return parse_clamd_response(response)


def read_clamd_response(sock):
    chunks = []
    while True:
        chunk = sock.recv(512)
        if not chunk:
            break
        if b"\0" in chunk:
            chunks.append(chunk.split(b"\0", 1)[0])
            break
        chunks.append(chunk)
        if sum(len(item) for item in chunks) > 4096:
            break
    return b"".join(chunks).decode("ascii", errors="replace").strip()


def parse_clamd_response(response):
    if response.endswith("OK"):
        return {"status": "CLEAN", "engine": "clamav"}
    if response.endswith("FOUND"):
        colon = response.find(":")
        found_at = response.rfind("FOUND")
        signature = response[colon + 1:found_at].strip() if colon >= 0 and found_at > colon else response
        return {"status": "INFECTED", "engine": "clamav", "signature": signature}
    return {"status": "ERROR", "engine": "clamav", "detail": response or "empty clamd response"}


if __name__ == "__main__":
    httpd = ThreadingHTTPServer(("0.0.0.0", LISTEN_PORT), ScanHandler)
    print(f"clamav adapter listening on :{LISTEN_PORT}, clamd={CLAMAV_HOST}:{CLAMAV_PORT}", flush=True)
    httpd.serve_forever()
