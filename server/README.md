# Hearth Hybrid Sprite Server (`server/`)

Lightweight Python 3.12 backend using **standard library only** (`http.server`, `sqlite3`, `json`, `threading`). It makes **zero LLM/model calls** — all inference runs on the clients via Firebase AI Logic.

## Run Locally

```bash
cd server
python3 -m hearth_server --port 8080
```

Options / environment variables:

| Flag | Env var | Default | Purpose |
| --- | --- | --- | --- |
| `--host` | `HEARTH_HOST` | `0.0.0.0` | Bind address |
| `--port` | `PORT` | `8080` | HTTP listen port |
| `--db` | `HEARTH_DB_PATH` | `hearth.db` | SQLite database file path |
| `--poll-interval` | `HEARTH_POLL_INTERVAL` | `5.0` | Reminder scheduler poll interval (seconds) |
| — | `FCM_CREDENTIALS_PATH` | *(unset)* | Path to Firebase service-account JSON for `FcmV1Pusher` (never commit) |
| — | `FCM_PROJECT_ID` | *(unset)* | Firebase project ID for FCM HTTP v1 |

## Run Tests

```bash
cd server
python3 -m unittest discover -s tests -v
```

Tests cover:
- `test_no_model_calls.py`: enforces that no model SDKs or model API endpoints appear anywhere in `server/`.
- `test_router_vectors.py`: validates `shared/reference_router.py` against all test vectors in `shared/router-test-vectors.json`.
- `test_server_api.py`: end-to-end HTTP tests for auth, non-private memory sync, timeline checkpoints & undo, due-reminder push delivery via `FakePusher`, and routing stats.

## Running on a Fly Sprite (Instructions Only)

When ready to deploy to a Fly Sprite (`hearth-hybrid`):

1. Copy `server/` onto the Sprite filesystem (e.g. `/app/server`).
2. Store the SQLite database on persistent storage (e.g. `HEARTH_DB_PATH=/data/hearth.db`).
3. If enabling push notifications, place the Firebase service-account JSON outside the repo (e.g. `/run/secrets/fcm.json`, mode `0600`) and set `FCM_CREDENTIALS_PATH` and `FCM_PROJECT_ID` in the Sprite environment.
4. Start the server bound to `0.0.0.0:$PORT`:
   ```bash
   cd /app/server
   HEARTH_DB_PATH=/data/hearth.db PORT=8080 python3 -m hearth_server
   ```
5. Verify health with `curl http://localhost:8080/healthz`.
