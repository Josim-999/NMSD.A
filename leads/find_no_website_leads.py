#!/usr/bin/env python3
"""
Find US small/mid businesses that have a phone number listed but NO website,
using free OpenStreetMap data (Overpass API). No API key, no paid tools.

Method (adapted from the "prospecting / local-prospecting" skill in
coreyhaines31/marketingskills): website status is the primary qualifier.
  - "No site found" / "Social only"  -> HOT prospect
Every row keeps its source URL (OSM) so you can show where the data came from
(CAN-SPAM best practice), and a Google search link to double-check that the
business really has no website before you contact it.

Usage (needs only Python 3.8+, run on your own computer):
    python3 find_no_website_leads.py                # 100 leads -> leads.csv
    python3 find_no_website_leads.py --count 300 --out big.csv
"""
import argparse
import csv
import json
import sys
import time
import urllib.parse
import urllib.request

ENDPOINTS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
]

# Mid-size and large metros: plenty of independent businesses
CITIES = [
    ("Houston", "Texas"), ("San Antonio", "Texas"), ("Dallas", "Texas"),
    ("Phoenix", "Arizona"), ("Jacksonville", "Florida"), ("Miami", "Florida"),
    ("Atlanta", "Georgia"), ("Charlotte", "North Carolina"),
    ("Columbus", "Ohio"), ("Indianapolis", "Indiana"), ("Memphis", "Tennessee"),
    ("Nashville", "Tennessee"), ("Denver", "Colorado"), ("Las Vegas", "Nevada"),
    ("Chicago", "Illinois"), ("Philadelphia", "Pennsylvania"),
    ("Los Angeles", "California"), ("San Diego", "California"),
    ("Detroit", "Michigan"), ("Kansas City", "Missouri"),
]

# (OSM key, value regex, label, priority 1-5: how badly a website pays off)
CATEGORIES = [
    ("craft", "roofer|plumber|electrician|hvac|carpenter|builder|painter|tiler|"
              "glaziery|stonemason|landscaper|cleaning", "Home services / contractor", 5),
    ("amenity", "dentist", "Dentist", 5),
    ("healthcare", "physiotherapist|chiropractor|podiatrist|optometrist", "Health clinic", 5),
    ("shop", "car_repair|tyres", "Auto repair", 5),
    ("amenity", "veterinary", "Veterinary", 5),
    ("office", "lawyer|accountant|tax_advisor|insurance|estate_agent", "Professional services", 4),
    ("shop", "hairdresser|beauty|massage|tattoo", "Salon / beauty", 4),
    ("amenity", "restaurant|cafe", "Restaurant / cafe", 4),
    ("leisure", "fitness_centre", "Gym / fitness", 4),
    ("shop", "florist|bakery|furniture|bicycle|pet", "Retail", 3),
]

NO_SITE = '[!"website"][!"contact:website"][!"url"][!"brand"][!"brand:wikidata"]'


def build_query(city, state, key, regex):
    return f"""[out:json][timeout:120];
area["name"="{state}"]["admin_level"="4"]->.st;
area["name"="{city}"]["admin_level"="8"](area.st)->.a;
nwr(area.a)["{key}"~"^({regex})$"]["name"]["phone"]{NO_SITE};
out center tags 60;"""


def run(query):
    data = urllib.parse.urlencode({"data": query}).encode()
    for attempt in range(3):
        for ep in ENDPOINTS:
            try:
                req = urllib.request.Request(ep, data=data,
                                             headers={"User-Agent": "lead-finder/1.0"})
                with urllib.request.urlopen(req, timeout=180) as r:
                    return json.load(r).get("elements", [])
            except Exception as e:  # rate limit / timeout -> try next mirror
                print(f"   {ep.split('/')[2]}: {e}", file=sys.stderr)
        time.sleep(10 * (attempt + 1))
    return []


def social(t):
    for k in ("contact:facebook", "facebook", "contact:instagram", "instagram"):
        if t.get(k):
            return t[k]
    return ""


def to_row(el, city, state, label, prio):
    t = el.get("tags", {})
    addr = " ".join(x for x in (t.get("addr:housenumber"), t.get("addr:street")) if x)
    soc = social(t)
    status = "Social only" if soc else "No site found"
    score = prio * 10 + (5 if addr else 0) + (3 if t.get("opening_hours") else 0) \
        + (2 if t.get("email") or t.get("contact:email") else 0)
    name = t["name"]
    return {
        "score": score,
        "business_name": name,
        "category": label,
        "type": next((t[k] for k in ("craft", "amenity", "shop", "office",
                                      "healthcare", "leisure") if k in t), ""),
        "phone": t.get("phone") or t.get("contact:phone", ""),
        "email": t.get("email") or t.get("contact:email", ""),
        "social": soc,
        "address": addr,
        "city": t.get("addr:city", city),
        "state": state,
        "zip": t.get("addr:postcode", ""),
        "opening_hours": t.get("opening_hours", ""),
        "website_status": status,
        "verify_no_website": "https://www.google.com/search?q="
                             + urllib.parse.quote_plus(f'"{name}" {city} {state}'),
        "source": f"https://www.openstreetmap.org/{el['type']}/{el['id']}",
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--count", type=int, default=100)
    ap.add_argument("--out", default="leads.csv")
    args = ap.parse_args()

    rows, seen = [], set()
    for city, state in CITIES:
        for key, regex, label, prio in CATEGORIES:
            print(f"-> {label} in {city}, {state}", file=sys.stderr)
            for el in run(build_query(city, state, key, regex)):
                r = to_row(el, city, state, label, prio)
                dedupe = (r["business_name"].lower(), r["phone"])
                if dedupe not in seen:
                    seen.add(dedupe)
                    rows.append(r)
            time.sleep(2)  # be polite to the free public servers

    # Best first, but cap each city/category pair so the list stays varied
    rows.sort(key=lambda r: -r["score"])
    picked, per = [], {}
    for cap in (3, 6, 10**9):
        for r in rows:
            k = (r["city"], r["category"])
            if r not in picked and per.get(k, 0) < cap and len(picked) < args.count:
                picked.append(r)
                per[k] = per.get(k, 0) + 1

    with open(args.out, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(picked[0].keys()) if picked else ["score"])
        w.writeheader()
        for i, r in enumerate(picked, 1):
            w.writerow(r)
    print(f"\nSaved {len(picked)} leads (from {len(rows)} found) to {args.out}",
          file=sys.stderr)


if __name__ == "__main__":
    main()
