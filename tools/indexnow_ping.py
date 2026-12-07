#!/usr/bin/env python3
"""Tell Bing/Yandex/Seznam (IndexNow) about every URL in sitemap.xml. Bing's index feeds ChatGPT search and Copilot.
Run AFTER the site is live on aatad.store:   python3 tools/indexnow_ping.py"""
import json, re, urllib.request
from pathlib import Path
root = Path(__file__).resolve().parent.parent
key = (root / "tools" / "indexnow.key").read_text().strip()
urls = re.findall(r"<loc>([^<]+)</loc>", (root / "sitemap.xml").read_text())
body = json.dumps({"host": "aatad.store", "key": key, "keyLocation": f"https://aatad.store/{key}.txt", "urlList": urls}).encode()
req = urllib.request.Request("https://api.indexnow.org/indexnow", body, {"Content-Type": "application/json; charset=utf-8"})
print(urllib.request.urlopen(req, timeout=30).status, f"({len(urls)} URLs submitted)")
