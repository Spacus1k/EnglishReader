"""Reproduce the bundled English (US) IPA asset from a pinned, checksum-verified source."""
import hashlib
from pathlib import Path
import urllib.request

COMMIT = "972cd67dd5f96bc5660e28070cde26e3928abcd7"
SHA256 = "2af6f154a5c363275f052d1f85acedef38ed185ca9745aa4314be77f6b70de67"
URL = f"https://raw.githubusercontent.com/open-dict-data/ipa-dict/{COMMIT}/data/en_US.txt"

if __name__ == "__main__":
    data = urllib.request.urlopen(URL, timeout=60).read()
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError("Unexpected pronunciation dictionary checksum")
    target = Path(__file__).resolve().parents[1] / "app/src/main/assets/pronunciation/en_US.tsv"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)
    print(f"{target}: {len(data.splitlines())} entries, {target.stat().st_size} bytes (compressed by APK packaging)")
