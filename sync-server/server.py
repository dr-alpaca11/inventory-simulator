#!/usr/bin/env python3
"""
「买什么」多人家庭云端同步服务端（零第三方依赖，Python 3 标准库即可运行）
- GET  /health           -> 健康检查
- GET  /room/<room_key>  -> 拉取家庭最新购物清单 JSON
- PUT  /room/<room_key>  -> 提交并按字段级时间戳无冲突合并
"""

import argparse
import json
import os
import re
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

LOCK = threading.Lock()
DATA_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "rooms")
ROOM_RE = re.compile(r"^[A-Za-z0-9_-]{6,64}$")


def room_file(room_key: str) -> str:
    os.makedirs(DATA_DIR, exist_ok=True)
    return os.path.join(DATA_DIR, f"{room_key}.json")


def load_room(room_key: str) -> dict:
    fp = room_file(room_key)
    if os.path.exists(fp):
        with open(fp, "r", encoding="utf-8") as f:
            return json.load(f)
    return {"version": 0, "updatedAt": 0, "clearedAt": 0, "items": [], "logs": []}


def merge_states(remote: dict, incoming: dict) -> dict:
    cleared_at = max(int(remote.get("clearedAt", 0)), int(incoming.get("clearedAt", 0)))

    item_map = {}
    for src in (remote.get("items", []), incoming.get("items", [])):
        for it in src:
            iid = it.get("id")
            if not iid:
                continue
            upd = max(int(it.get("updatedAt", 0)), int(it.get("boughtUpdatedAt", 0)))
            if upd < cleared_at:
                continue
            prev = item_map.get(iid)
            if prev is None:
                item_map[iid] = dict(it)
            else:
                merged = dict(prev)
                if int(it.get("updatedAt", 0)) >= int(prev.get("updatedAt", 0)):
                    for k in ("name", "qty", "unit", "addedBy", "deleted", "updatedAt"):
                        if k in it:
                            merged[k] = it[k]
                if int(it.get("boughtUpdatedAt", 0)) >= int(prev.get("boughtUpdatedAt", 0)):
                    merged["bought"] = it.get("bought", merged.get("bought", False))
                    merged["boughtBy"] = it.get("boughtBy", merged.get("boughtBy", ""))
                    merged["boughtUpdatedAt"] = it.get("boughtUpdatedAt", merged.get("boughtUpdatedAt", 0))
                item_map[iid] = merged

    logs_seen = set()
    logs = []
    for log in (incoming.get("logs", []) + remote.get("logs", [])):
        sig = (log.get("ts", 0), log.get("text", ""))
        if sig not in logs_seen and log.get("text"):
            logs_seen.add(sig)
            logs.append(log)
    logs.sort(key=lambda x: int(x.get("ts", 0)), reverse=True)

    return {
        "version": max(int(remote.get("version", 0)), int(incoming.get("version", 0))) + 1,
        "updatedAt": int(time.time() * 1000),
        "clearedAt": cleared_at,
        "items": list(item_map.values()),
        "logs": logs[:40],
    }


class SyncHandler(BaseHTTPRequestHandler):
    def _send_json(self, code: int, obj: dict):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, PUT, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.end_headers()

    def do_GET(self):
        if self.path == "/health":
            self._send_json(200, {"ok": True, "service": "maishenme-sync-v3"})
            return
        if self.path.startswith("/room/"):
            room_key = self.path[len("/room/"):].split("?")[0]
            if not ROOM_RE.match(room_key):
                self._send_json(400, {"error": "invalid room key"})
                return
            with LOCK:
                data = load_room(room_key)
            self._send_json(200, data)
            return
        self._send_json(404, {"error": "not found"})

    def do_PUT(self):
        if not self.path.startswith("/room/"):
            self._send_json(404, {"error": "not found"})
            return
        room_key = self.path[len("/room/"):].split("?")[0]
        if not ROOM_RE.match(room_key):
            self._send_json(400, {"error": "invalid room key"})
            return
        length = int(self.headers.get("Content-Length", "0"))
        if length <= 0 or length > 2 * 1024 * 1024:
            self._send_json(400, {"error": "invalid body length"})
            return
        raw = self.rfile.read(length)
        try:
            incoming = json.loads(raw.decode("utf-8"))
        except Exception:
            self._send_json(400, {"error": "invalid json"})
            return
        with LOCK:
            remote = load_room(room_key)
            merged = merge_states(remote, incoming)
            fp = room_file(room_key)
            tmp = fp + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(merged, f, ensure_ascii=False)
            os.replace(tmp, fp)
        self._send_json(200, merged)

    def log_message(self, fmt, *args):
        print(f"[SYNC] {self.address_string()} - {fmt % args}", flush=True)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--data", default=DATA_DIR)
    args = ap.parse_args()
    DATA_DIR = args.data
    srv = ThreadingHTTPServer((args.host, args.port), SyncHandler)
    print(f"买什么多人同步服务已启动: http://{args.host}:{args.port} (数据目录: {DATA_DIR})", flush=True)
    srv.serve_forever()
