import json
import os
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


ENGINE_URL = os.getenv("LIBRETRANSLATE_URL", "http://translation-engine:5000").rstrip("/")
API_KEY = os.getenv("TRANSLATION_ADAPTER_API_KEY", "")
TIMEOUT = float(os.getenv("TRANSLATION_ADAPTER_TIMEOUT_SECONDS", "20"))
MAX_TEXT_LENGTH = int(os.getenv("TRANSLATION_ADAPTER_MAX_TEXT_LENGTH", "5000"))


def normalize_lang(value, default_value):
    lang = (value or "").strip()
    if not lang:
        return default_value
    mapping = {
        "zh": "zh-Hans",
        "zh-cn": "zh-Hans",
        "zh_cn": "zh-Hans",
        "zh-hans": "zh-Hans",
        "zh_hans": "zh-Hans",
        "cn": "zh-Hans",
    }
    return mapping.get(lang.lower(), lang)


def json_response(handler, status, payload):
    body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    handler.send_response(status)
    handler.send_header("Content-Type", "application/json; charset=utf-8")
    handler.send_header("Content-Length", str(len(body)))
    handler.end_headers()
    handler.wfile.write(body)


class TranslationHandler(BaseHTTPRequestHandler):

    server_version = "LuckyTranslationAdapter/1.0"

    def do_GET(self):
        if self.path == "/health":
            json_response(self, 200, {"status": "UP"})
            return
        json_response(self, 404, {"error": "not_found"})

    def do_POST(self):
        if self.path != "/translate":
            json_response(self, 404, {"error": "not_found"})
            return
        if API_KEY and self.headers.get("Authorization") != f"Bearer {API_KEY}":
            json_response(self, 401, {"error": "unauthorized"})
            return

        try:
            length = int(self.headers.get("Content-Length", "0"))
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
            text = str(payload.get("text") or "")
            if not text.strip():
                json_response(self, 400, {"error": "empty_text"})
                return
            if len(text) > MAX_TEXT_LENGTH:
                json_response(self, 413, {"error": "text_too_large", "maxTextLength": MAX_TEXT_LENGTH})
                return

            source_lang = normalize_lang(payload.get("sourceLang"), "auto")
            target_lang = normalize_lang(payload.get("targetLang"), "en")
            engine_payload = json.dumps({
                "q": text,
                "source": source_lang,
                "target": target_lang,
                "format": "text",
            }).encode("utf-8")
            request = urllib.request.Request(
                f"{ENGINE_URL}/translate",
                data=engine_payload,
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
                engine_data = json.loads(response.read().decode("utf-8"))
            translated_text = engine_data.get("translatedText")
            if not translated_text:
                json_response(self, 502, {"error": "translation_missing"})
                return
            json_response(self, 200, {
                "translatedText": translated_text,
                "provider": "libretranslate",
                "modelName": "libretranslate-local",
            })
        except urllib.error.HTTPError as exc:
            detail = exc.read().decode("utf-8", errors="ignore")
            json_response(self, 502, {"error": "engine_http_error", "status": exc.code, "detail": detail})
        except Exception as exc:
            json_response(self, 500, {"error": "adapter_error", "message": str(exc)})

    def log_message(self, fmt, *args):
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)


if __name__ == "__main__":
    port = int(os.getenv("TRANSLATION_ADAPTER_INTERNAL_PORT", "8080"))
    ThreadingHTTPServer(("0.0.0.0", port), TranslationHandler).serve_forever()
