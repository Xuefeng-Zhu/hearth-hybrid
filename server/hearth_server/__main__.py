"""CLI entry point: python3 -m hearth_server --port 8080"""

from __future__ import annotations

import argparse
import logging
import os

from .app import create_server


def main() -> None:
    parser = argparse.ArgumentParser(description="Run the Hearth Hybrid Sprite server")
    parser.add_argument("--host", default=os.environ.get("HEARTH_HOST", "0.0.0.0"))
    parser.add_argument("--port", type=int, default=int(os.environ.get("PORT", "8080")))
    parser.add_argument("--db", default=os.environ.get("HEARTH_DB_PATH", "hearth.db"))
    parser.add_argument(
        "--poll-interval",
        type=float,
        default=float(os.environ.get("HEARTH_POLL_INTERVAL", "5.0")),
    )
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    server = create_server(
        host=args.host,
        port=args.port,
        db_path=args.db,
        poll_interval=args.poll_interval,
        start_scheduler=True,
    )
    logging.getLogger(__name__).info(
        "Hearth Sprite server listening on http://%s:%s (db=%s)",
        args.host,
        args.port,
        args.db,
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
