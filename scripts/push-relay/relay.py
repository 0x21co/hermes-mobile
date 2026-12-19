#!/usr/bin/env python3
"""Self-hosted UnifiedPush relay bridge for hermes-mobile-app-connector.

Accepts `POST /notify` from `hermes-mobile-app-connector` (authenticated with
`Authorization: Bearer <install_key>`) and forwards the encrypted JSON envelope
verbatim to UnifiedPush endpoints registered by Hermes Mobile (`POST /register`).

Only SHA-256(install_key) is stored on disk; raw install keys and preview keys
are never persisted or logged.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import secrets
import sys
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

MAX_BODY_BYTES = 64 * 1024
FORWARD_TIMEOUT_SECS = 10.0
DEFAULT_RATE_PER_MINUTE = 60
LOOPBACK_HOSTS = frozenset({"127.0.0.1", "localhost", "::1"})


class RateLimiter:
    """Token bucket per install_id, so one leaked key cannot flood a distributor."""

    def __init__(self, per_minute: int, clock=time.monotonic) -> None:
        self._capacity = float(max(per_minute, 1))
        self._refill_per_sec = self._capacity / 60.0
        self._clock = clock
        self._lock = threading.Lock()
        self._buckets: dict[str, tuple[float, float]] = {}

    def allow(self, key: str) -> bool:
        now = self._clock()
        with self._lock:
            tokens, last = self._buckets.get(key, (self._capacity, now))
            tokens = min(self._capacity, tokens + (now - last) * self._refill_per_sec)
            if tokens < 1.0:
                self._buckets[key] = (tokens, now)
                return False
            self._buckets[key] = (tokens - 1.0, now)
            return True


class _NoRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def install_id_for_key(install_key: str) -> str:
    return hashlib.sha256(install_key.encode("utf-8")).hexdigest()


def is_allowed_endpoint(url: str, allowed_hosts: frozenset[str] | None = None) -> bool:
    """HTTPS (or loopback HTTP) without credentials; restricted to *allowed_hosts* when given,
    so the relay cannot be used as an open proxy to arbitrary URLs."""
    if not isinstance(url, str):
        return False
    cleaned = url.strip()
    if not cleaned or any(ch.isspace() or ord(ch) < 0x20 or ord(ch) == 0x7F for ch in cleaned):
        return False
    parts = urlsplit(cleaned)
    scheme = parts.scheme.lower()
    host = (parts.hostname or "").lower()
    if not host or parts.username or parts.password:
        return False
    if allowed_hosts and host not in allowed_hosts:
        return False
    if scheme == "https":
        return True
    return scheme == "http" and host in LOOPBACK_HOSTS


class RegistrationStore:
    """Thread-safe JSON file store mapping install_id -> {device_id: endpoint_url}."""

    def __init__(self, path: Path) -> None:
        self._path = path
        self._lock = threading.Lock()
        self._data: dict[str, dict[str, str]] = {}
        self._load()

    def _load(self) -> None:
        if not self._path.exists():
            return
        try:
            raw = json.loads(self._path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                self._data = {
                    str(k): {str(dk): str(dv) for dk, dv in v.items() if isinstance(dv, str)}
                    for k, v in raw.items()
                    if isinstance(v, dict)
                }
        except (OSError, ValueError):
            self._data = {}

    def _save(self) -> None:
        self._path.parent.mkdir(parents=True, exist_ok=True)
        tmp = self._path.with_name(f".{self._path.name}.{os.getpid()}.{secrets.token_hex(4)}.tmp")
        fd = os.open(tmp, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                json.dump(self._data, handle, sort_keys=True)
                handle.write("\n")
                handle.flush()
                os.fsync(handle.fileno())
            os.replace(tmp, self._path)
        except Exception:
            try:
                os.unlink(tmp)
            except OSError:
                pass
            raise

    def register(self, install_id: str, device_id: str, endpoint: str) -> None:
        with self._lock:
            devices = self._data.setdefault(install_id, {})
            devices[device_id] = endpoint
            self._save()

    def unregister(self, install_id: str, device_id: str) -> bool:
        with self._lock:
            devices = self._data.get(install_id)
            if not devices or device_id not in devices:
                return False
            del devices[device_id]
            if not devices:
                del self._data[install_id]
            self._save()
            return True

    def endpoints_for(self, install_id: str) -> list[tuple[str, str]]:
        with self._lock:
            return list(self._data.get(install_id, {}).items())


def forward_to_unifiedpush(endpoint: str, payload: bytes, timeout: float = FORWARD_TIMEOUT_SECS) -> tuple[bool, int]:
    req = urllib.request.Request(
        endpoint,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    opener = urllib.request.build_opener(_NoRedirectHandler())
    try:
        with opener.open(req, timeout=timeout) as resp:
            return 200 <= resp.status < 300, resp.status
    except urllib.error.HTTPError as exc:
        return False, exc.code
    except Exception:
        return False, 0


def make_handler(
    store: RegistrationStore,
    forwarder=forward_to_unifiedpush,
    allowed_hosts: frozenset[str] | None = None,
    rate_limiter: RateLimiter | None = None,
):
    class RelayHandler(BaseHTTPRequestHandler):
        def log_message(self, fmt: str, *args) -> None:
            sys.stderr.write(f"[push-relay] {self.address_string()} - {fmt % args}\n")

        def _send_json(self, status: int, body: dict) -> None:
            encoded = json.dumps(body).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(encoded)))
            self.end_headers()
            self.wfile.write(encoded)

        def _bearer_install_id(self) -> str | None:
            auth = self.headers.get("Authorization", "")
            if not auth.startswith("Bearer "):
                return None
            key = auth[len("Bearer "):].strip()
            if len(key) < 32 or len(key) > 256:
                return None
            return install_id_for_key(key)

        def _read_body(self) -> bytes | None:
            length_raw = self.headers.get("Content-Length")
            try:
                length = int(length_raw) if length_raw is not None else 0
            except ValueError:
                self._send_json(400, {"error": "invalid content-length"})
                return None
            if length < 0 or length > MAX_BODY_BYTES:
                self._send_json(413, {"error": "payload too large"})
                return None
            return self.rfile.read(length)

        def do_GET(self) -> None:
            if self.path == "/health":
                self._send_json(200, {"ok": True})
                return
            self._send_json(404, {"error": "not found"})

        def do_POST(self) -> None:
            install_id = self._bearer_install_id()
            if install_id is None:
                self._send_json(401, {"error": "missing or invalid install key"})
                return
            raw = self._read_body()
            if raw is None:
                return

            if self.path == "/register":
                try:
                    body = json.loads(raw.decode("utf-8"))
                except (UnicodeDecodeError, ValueError):
                    self._send_json(400, {"error": "invalid json"})
                    return
                if not isinstance(body, dict):
                    self._send_json(400, {"error": "json object required"})
                    return
                endpoint = body.get("endpoint")
                device_id = body.get("device_id")
                if not isinstance(device_id, str) or not device_id.strip():
                    self._send_json(400, {"error": "device_id required"})
                    return
                if not is_allowed_endpoint(endpoint, allowed_hosts):
                    self._send_json(400, {"error": "invalid endpoint url"})
                    return
                store.register(install_id, device_id.strip(), endpoint.strip())
                self._send_json(200, {"status": "registered", "install_id": install_id})
                return

            if self.path == "/activity":
                # Live Activity snapshots are iOS-only; acknowledge so the connector logs no error.
                self.send_response(204)
                self.end_headers()
                return

            if self.path == "/notify":
                if rate_limiter is not None and not rate_limiter.allow(install_id):
                    self._send_json(429, {"error": "rate limit exceeded"})
                    return
                endpoints = store.endpoints_for(install_id)
                if not endpoints:
                    self._send_json(200, {"status": "ok", "delivered": 0, "failed": 0, "pruned": 0})
                    return
                delivered = 0
                failed = 0
                pruned = 0
                for device_id, endpoint in endpoints:
                    ok, code = forwarder(endpoint, raw)
                    if ok:
                        delivered += 1
                    else:
                        failed += 1
                        if code in (404, 410) and store.unregister(install_id, device_id):
                            pruned += 1
                status = "ok" if delivered > 0 else "failed"
                self._send_json(
                    200,
                    {"status": status, "delivered": delivered, "failed": failed, "pruned": pruned},
                )
                return

            self._send_json(404, {"error": "not found"})

        def do_DELETE(self) -> None:
            if self.path != "/register":
                self._send_json(404, {"error": "not found"})
                return
            install_id = self._bearer_install_id()
            if install_id is None:
                self._send_json(401, {"error": "missing or invalid install key"})
                return
            raw = self._read_body()
            if raw is None:
                return
            try:
                body = json.loads(raw.decode("utf-8")) if raw else {}
            except (UnicodeDecodeError, ValueError):
                self._send_json(400, {"error": "invalid json"})
                return
            device_id = body.get("device_id") if isinstance(body, dict) else None
            if not isinstance(device_id, str) or not device_id.strip():
                self._send_json(400, {"error": "device_id required"})
                return
            removed = store.unregister(install_id, device_id.strip())
            self._send_json(200, {"status": "unregistered", "removed": removed})

    return RelayHandler


def main() -> None:
    parser = argparse.ArgumentParser(description="Self-hosted UnifiedPush relay for Hermes Mobile.")
    parser.add_argument("--host", default="127.0.0.1", help="Bind host (default: 127.0.0.1)")
    parser.add_argument("--port", type=int, default=8787, help="Bind port (default: 8787)")
    parser.add_argument(
        "--state",
        type=Path,
        default=Path.home() / ".config" / "hermes-push-relay" / "registrations.json",
        help="Path to registrations JSON file (mode 0600)",
    )
    parser.add_argument(
        "--allow-host",
        action="append",
        default=[],
        help="UnifiedPush endpoint host allowed for registration (repeatable). "
        "Also read from HOMIE_RELAY_ALLOW_HOSTS (comma-separated). Empty = any HTTPS host.",
    )
    parser.add_argument(
        "--rate-per-minute",
        type=int,
        default=int(os.environ.get("HOMIE_RELAY_RATE_PER_MINUTE", DEFAULT_RATE_PER_MINUTE)),
        help=f"Max /notify calls per install key per minute (default {DEFAULT_RATE_PER_MINUTE}, 0 = unlimited)",
    )
    args = parser.parse_args()
    env_hosts = [h for h in os.environ.get("HOMIE_RELAY_ALLOW_HOSTS", "").split(",") if h.strip()]
    allowed_hosts = frozenset(h.strip().lower() for h in [*args.allow_host, *env_hosts]) or None
    limiter = RateLimiter(args.rate_per_minute) if args.rate_per_minute > 0 else None
    store = RegistrationStore(args.state)
    server = ThreadingHTTPServer(
        (args.host, args.port),
        make_handler(store, allowed_hosts=allowed_hosts, rate_limiter=limiter),
    )
    sys.stderr.write(
        f"[push-relay] listening on http://{args.host}:{args.port} (state={args.state}, "
        f"allow_hosts={sorted(allowed_hosts) if allowed_hosts else 'any'}, rate={args.rate_per_minute}/min)\n"
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
