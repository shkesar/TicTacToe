#!/usr/bin/env python3
"""Check the store copy in listing.md against each store's character limits."""
import re
import sys
from pathlib import Path

text = Path(__file__).with_name("listing.md").read_text()
failed = False


def check(name: str, value: str, limit: int) -> None:
    global failed
    status = "ok" if len(value) <= limit else "TOO LONG"
    failed |= len(value) > limit
    print(f"{name:<22} {len(value):>5}/{limit:<5} {status}")


def field(label: str) -> str:
    return re.search(rf"\*\*{re.escape(label)}\*\* \[\d+[^\]]*\]: (.+)", text).group(1).strip()


def block(label: str) -> str:
    match = re.search(rf"\*\*{re.escape(label)}\*\* \[\d+\]:\n\n(.+?)(?=\n## |\n\*\*|\Z)", text, re.S)
    return match.group(1).strip()


check("App name", field("App name"), 30)
check("Play short description", block("Short description"), 80)
check("Play full description", block("Full description"), 4000)
check("App Store subtitle", field("Subtitle"), 30)
check("App Store keywords", field("Keywords"), 100)
check("Promotional text", field("Promotional text"), 170)
sys.exit(1 if failed else 0)
