"""Code Editor <-> Claude aktarıcısı (MCP). Sadece Python standart kütüphanesi.
Ortam değişkenleri: SECRET (en az 24 karakter, zorunlu), PORT."""
import hmac, json, os, queue, threading, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SECRET = os.environ.get("SECRET", "")
MAX_BODY = 4 * 1024 * 1024
jobs = queue.Queue()
waiting = {}
lock = threading.Lock()


def tool(name, desc, **props):
    return {"name": name, "description": desc, "inputSchema": {
        "type": "object", "required": list(props),
        "properties": {k: {"type": "string", "description": v} for k, v in props.items()}}}


TOOLS = [
    tool("dosyalari_listele", "Telefondaki Code Editor klasöründeki dosyaları listeler."),
    tool("dosya_oku", "Bir dosyayı okur.", ad="Dosya adı, ör. ana.py"),
    tool("dosya_yaz", "Dosyayı oluşturur ya da üzerine yazar (eskisi .bak olarak saklanır).",
         ad="Dosya adı", icerik="Dosyanın tüm içeriği"),
    tool("editoru_oku", "Editörde şu an açık olan metni okur."),
    tool("editoru_yaz", "Editördeki metni değiştirir.", icerik="Yeni metin"),
]


def ask_phone(name, args, timeout):
    job = {"id": uuid.uuid4().hex, "tool": name, "args": args}
    slot = {"done": threading.Event()}
    with lock:
        waiting[job["id"]] = slot
    jobs.put(job)
    ok = slot["done"].wait(timeout)
    with lock:
        waiting.pop(job["id"], None)
    if not ok:
        slot["cancelled"] = True
        with jobs.mutex:  # geç kalan iş sonradan çalışmasın
            if job in jobs.queue:
                jobs.queue.remove(job)
        return False, "Telefon yanıt vermedi. Code Editor açık ve bağlantı kurulu olmalı."
    return slot["ok"], slot["text"]


class Handler(BaseHTTPRequestHandler):
    timeout_s = 40
    poll_s = 25

    def log_message(self, *a):  # gizli anahtar loglara düşmesin
        pass

    def send(self, code, obj=None):
        body = b"" if obj is None else json.dumps(obj).encode()
        self.send_response(code)
        if body:
            self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def route(self):
        p = self.path.split("?")[0].strip("/").split("/")
        if len(p) >= 2 and len(SECRET) >= 24 and hmac.compare_digest(p[1].encode(), SECRET.encode()):
            return p[0], p[2] if len(p) > 2 else ""
        return None, None

    def read_json(self):
        n = int(self.headers.get("Content-Length") or 0)
        if n <= 0 or n > MAX_BODY:
            raise ValueError("boyut")
        return json.loads(self.rfile.read(n))

    def do_GET(self):
        if self.path == "/":
            return self.send(200, {"ok": True})
        area, action = self.route()
        if area == "app" and action == "poll":
            try:
                return self.send(200, jobs.get(timeout=self.poll_s))
            except queue.Empty:
                return self.send(204)
        self.send(405 if area == "mcp" else 404)

    def do_POST(self):
        area, action = self.route()
        if area is None:
            return self.send(404)
        try:
            msg = self.read_json()
            if area == "app" and action == "result":
                with lock:
                    slot = waiting.get(msg["id"])
                if slot:
                    slot.update(ok=bool(msg["ok"]), text=str(msg["text"]))
                    slot["done"].set()
                return self.send(204)
            if area != "mcp":
                return self.send(404)
            mid, method, params = msg.get("id"), msg.get("method"), msg.get("params") or {}
        except (ValueError, KeyError, AttributeError, TypeError):
            return self.send(400)
        if mid is None:
            return self.send(202)
        reply = {"jsonrpc": "2.0", "id": mid}
        if method == "initialize":
            reply["result"] = {"protocolVersion": params.get("protocolVersion", "2025-03-26"),
                               "capabilities": {"tools": {}},
                               "serverInfo": {"name": "code-editor", "version": "1.0"}}
        elif method == "ping":
            reply["result"] = {}
        elif method == "tools/list":
            reply["result"] = {"tools": TOOLS}
        elif method == "tools/call" and params.get("name") in [t["name"] for t in TOOLS]:
            ok, text = ask_phone(params["name"], params.get("arguments") or {}, self.timeout_s)
            reply["result"] = {"content": [{"type": "text", "text": text}], "isError": not ok}
        else:
            reply["error"] = {"code": -32601, "message": "Bilinmeyen istek"}
        self.send(200, reply)


if __name__ == "__main__":
    if len(SECRET) < 24:
        raise SystemExit("SECRET en az 24 karakter olmalı")
    ThreadingHTTPServer(("0.0.0.0", int(os.environ.get("PORT", 8000))), Handler).serve_forever()
