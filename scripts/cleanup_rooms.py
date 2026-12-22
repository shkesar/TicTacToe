#!/usr/bin/env python3
"""Delete online rooms that have not been updated for a while.

The privacy policy promises rooms are removed within 24 hours of the last move.
Rooms carry an `updatedAt` server timestamp (see FirebaseRooms.roomBody); rooms
written before that field existed have none and are deleted too.

Runs daily from .github/workflows/cleanup-rooms.yml. Needs a Firebase service
account key (JSON) in FIREBASE_SERVICE_ACCOUNT; admin access bypasses the
database rules.

    pip install google-auth requests
    FIREBASE_SERVICE_ACCOUNT="$(cat key.json)" python3 scripts/cleanup_rooms.py --dry-run
"""
import argparse
import json
import os
import sys
import time

import google.auth.transport.requests
import requests
from google.oauth2 import service_account

DEFAULT_DATABASE_URL = "https://tic-tac-toe-ultimate-4eec1-default-rtdb.firebaseio.com"
SCOPES = [
    "https://www.googleapis.com/auth/firebase.database",
    "https://www.googleapis.com/auth/userinfo.email",
]


def access_token(service_account_json: str) -> str:
    credentials = service_account.Credentials.from_service_account_info(
        json.loads(service_account_json), scopes=SCOPES
    )
    credentials.refresh(google.auth.transport.requests.Request())
    return credentials.token


def stale_room_codes(database_url: str, token: str, cutoff_ms: int) -> list[str]:
    # Ordering by a child sorts rooms without it first, so endAt also catches them.
    response = requests.get(
        f"{database_url}/rooms.json",
        params={"orderBy": '"updatedAt"', "endAt": str(cutoff_ms)},
        headers={"Authorization": f"Bearer {token}"},
        timeout=60,
    )
    response.raise_for_status()
    return sorted((response.json() or {}).keys())


def delete_rooms(database_url: str, token: str, codes: list[str]) -> None:
    # One multi-path update per batch: setting a path to null deletes it.
    for start in range(0, len(codes), 500):
        batch = {code: None for code in codes[start:start + 500]}
        response = requests.patch(
            f"{database_url}/rooms.json",
            params={"print": "silent"},
            headers={"Authorization": f"Bearer {token}"},
            data=json.dumps(batch),
            timeout=60,
        )
        response.raise_for_status()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--max-age-hours", type=float, default=24.0)
    parser.add_argument("--dry-run", action="store_true", help="list stale rooms without deleting them")
    parser.add_argument("--database-url", default=os.environ.get("FIREBASE_DATABASE_URL", DEFAULT_DATABASE_URL))
    args = parser.parse_args()

    key = os.environ.get("FIREBASE_SERVICE_ACCOUNT")
    if not key:
        print("FIREBASE_SERVICE_ACCOUNT is not set", file=sys.stderr)
        return 2

    database_url = args.database_url.rstrip("/")
    token = access_token(key)
    cutoff_ms = int((time.time() - args.max_age_hours * 3600) * 1000)
    codes = stale_room_codes(database_url, token, cutoff_ms)
    print(f"{len(codes)} room(s) not updated for {args.max_age_hours:g} hours")
    if codes and not args.dry_run:
        delete_rooms(database_url, token, codes)
        print(f"Deleted {len(codes)} room(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
