#!/usr/bin/env python3
"""Serve docs/ and accept the strings editor's submissions.

    python3 tools/editor_server.py [--port 12000]

GET  /                the site (docs/)
POST /api/strings     saves the posted edits to tools/string-edits/edit-<stamp>.json

Apply a saved file with:  python3 tools/ui_text.py --apply tools/string-edits/edit-....json
"""

import argparse
import http.server
import json
import pathlib
import re
import socketserver
import time

ROOT = pathlib.Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
OUT = ROOT / "tools" / "string-edits"
MAX_BODY = 512 * 1024


class Handler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(DOCS), **kwargs)

    def do_POST(self):
        if self.path.rstrip("/") != "/api/strings":
            self.send_error(404)
            return
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            length = 0
        if length <= 0 or length > MAX_BODY:
            self._json(400, {"ok": False, "error": "body must be 1..%d bytes" % MAX_BODY})
            return
        try:
            data = json.loads(self.rfile.read(length).decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as error:
            self._json(400, {"ok": False, "error": "invalid JSON: %s" % error})
            return

        edits = data.get("edits")
        if not isinstance(edits, dict) or not edits:
            self._json(400, {"ok": False, "error": "missing 'edits' object"})
            return
        if not all(isinstance(k, str) and isinstance(v, str) for k, v in edits.items()):
            self._json(400, {"ok": False, "error": "edits must map strings to strings"})
            return

        OUT.mkdir(parents=True, exist_ok=True)
        stamp = time.strftime("%Y%m%d-%H%M%S")
        path = OUT / ("edit-%s.json" % stamp)
        suffix = 1
        while path.exists():
            path = OUT / ("edit-%s-%d.json" % (stamp, suffix))
            suffix += 1
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
        changed = data.get("changed") or []
        print("saved %s (%d strings, %d changed)" % (path.relative_to(ROOT), len(edits), len(changed)))
        self._json(200, {"ok": True, "file": str(path.relative_to(ROOT))})

    def _json(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        if "/api/" in (args[0] if args else ""):
            super().log_message(fmt, *args)


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=12000)
    parser.add_argument("--bind", default="0.0.0.0")
    args = parser.parse_args()
    with Server((args.bind, args.port), Handler) as httpd:
        print("serving %s on http://%s:%d" % (DOCS, args.bind, args.port))
        httpd.serve_forever()


if __name__ == "__main__":
    main()
