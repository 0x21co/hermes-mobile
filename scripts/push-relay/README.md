# Self-Hosted UnifiedPush Relay for Hermes Mobile

A zero-dependency Python 3 bridge that connects the official Hermes Agent
[`hermes-mobile-app-connector`](https://github.com/NousResearch/hermes-official-plugins/tree/main/hermes-mobile-app-connector)
plugin to Android **UnifiedPush** distributors (such as **ntfy**, **NextPush**,
or **Sunup**) with no Google Play Services or Firebase dependency.

## Why UnifiedPush + Self-Hosted Relay

- **No Google dependency in F-Droid builds**: `com.m57.hermescontrol` stays
  100% F-Droid compatible.
- **No reliance on closed third-party relays**: Nous's hosted push relay is not
  open for third-party Android package enrollment, while
  `hermes-mobile-app-connector` accepts any HTTPS `relay_url` (or
  `http://127.0.0.1` for local testing) that implements `POST /notify` with
  `Authorization: Bearer <install_key>`.
- **End-to-end encrypted previews**: The relay never sees `preview_key` and
  forwards the AES-256-GCM sealed preview envelope verbatim. Only
  `SHA-256(install_key)` is stored on disk (`0600`).

## Quick Start

```bash
python3 scripts/push-relay/relay.py --host 127.0.0.1 --port 8787
```

Expose it behind HTTPS (Caddy, Nginx, or a Cloudflare Tunnel) so
`hermes-mobile-app-connector` accepts the URL (for example
`https://push.example.com`). For local testing on the same host as Hermes,
`http://127.0.0.1:8787` is also accepted by the plugin.

In Hermes Mobile:
1. Install a UnifiedPush distributor (for example **ntfy** from F-Droid).
2. Open **Settings -> Notifications -> Push Relay Connector**.
3. Enter your relay URL and tap **Pair profile**.

## Endpoints

- `GET /health` -> `{"ok": true}`
- `POST /register` (`Authorization: Bearer <install_key>`) -> registers a
  device's UnifiedPush endpoint (`{"endpoint": "...", "device_id": "..."}`)
- `DELETE /register` (`Authorization: Bearer <install_key>`) -> unregisters a
  device (`{"device_id": "..."}`)
- `POST /notify` (`Authorization: Bearer <install_key>`) -> forwards the raw
  connector JSON envelope to all registered UnifiedPush endpoints for that
  `install_id`. Returns `delivered`, `failed` and `pruned` counts; endpoints
  answering `404`/`410` are removed automatically. Returns `429` when the
  per-install rate limit is exceeded.
- `POST /activity` (`Authorization: Bearer <install_key>`) -> `204`. Live
  Activity snapshots are iOS-only; acknowledged so the connector logs no error.

## Options

| Flag | Env | Default | Purpose |
|---|---|---|---|
| `--allow-host` (repeatable) | `HOMIE_RELAY_ALLOW_HOSTS` (comma-separated) | any HTTPS host | Only accept UnifiedPush endpoints on these hosts, so the relay is no open proxy |
| `--rate-per-minute` | `HOMIE_RELAY_RATE_PER_MINUTE` | `60` | Max `/notify` calls per install key per minute (`0` = unlimited) |
| `--state` | – | `~/.config/hermes-push-relay/registrations.json` | Registration store (`0600`) |

## Production Deployment (0x21)

`deploy/` contains the setup running on the Hetzner host:

| File | Target |
|---|---|
| `homie-relay.service` | `/etc/systemd/system/` (runs as system user `homie-relay`, sandboxed, state in `/var/lib/homie-relay`) |
| `relay.env.example` | `/etc/homie-relay/relay.env` |
| `nginx-push.conf` | `/etc/nginx/sites-available/push.0x21.sh` |
| `ntfy-server.yml` | `/etc/ntfy/server.yml` (Debian package `ntfy`) |
| `nginx-ntfy.conf` | `/etc/nginx/sites-available/ntfy.0x21.sh` |

```bash
sudo apt-get install ntfy
sudo useradd --system --no-create-home --shell /usr/sbin/nologin homie-relay
sudo install -D -m 0644 relay.py /opt/homie-relay/relay.py
# copy the files above, then:
sudo certbot certonly --webroot -w /var/www/certbot \
  -d push.0x21.sh -d ntfy.0x21.sh --cert-name push.0x21.sh
# UnifiedPush topics must be readable/writable anonymously (random names);
# every other topic stays denied by auth-default-access: deny-all.
sudo -u _ntfy ntfy access --config /etc/ntfy/server.yml '*' 'up*' read-write
sudo systemctl enable --now ntfy homie-relay && sudo systemctl reload nginx
```

On the phone, set the ntfy app's default server to `https://ntfy.0x21.sh`
(Settings -> General -> Default server) **before** pairing in Homie, otherwise
UnifiedPush topics are created on `ntfy.sh` and rejected by the relay allowlist.

## Tests

```bash
cd scripts/push-relay && python3 -m unittest -v test_relay
```

## Delivery Limits & Fallback Behavior

Push delivery on Android is best-effort, not unconditional:

- **Android Force Stop**: Force-stopping Hermes Mobile (or its UnifiedPush
  distributor) halts background delivery until the user manually reopens the
  app.
- **OEM Battery Killers**: Aggressive background restrictions on the
  UnifiedPush distributor can delay or drop wakes unless the distributor is
  exempted from battery optimization.
- **Cross-transport deduplication**: When both WebSocket and push are active,
  Hermes Mobile reconciles the durable server `messages.id` over authenticated
  REST and routes through `NotificationDeliveryCoordinator` so each reply
  alerts once. If the gateway is unreachable (for example off-LAN), push falls
  back to deduplicating by the connector's HMAC `event_id`.
- **Fallback**: Older Hermes servers without `hermes-mobile-app-connector`,
  unpaired profiles, and devices without a UnifiedPush distributor keep the
  existing WebSocket and background notification behavior unchanged.
