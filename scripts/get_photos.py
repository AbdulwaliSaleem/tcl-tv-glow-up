"""Downloads the original photos from Wikimedia Commons (up to 3840 px wide) into downloads/, with their credits."""
import concurrent.futures as cf, json, os, re, socket, time, urllib.parse, urllib.request
# Some home networks stall on IPv6 first, so ask for IPv4 addresses only.
_g = socket.getaddrinfo
socket.getaddrinfo = lambda h, p, f=0, *a, **k: _g(h, p, socket.AF_INET, *a, **k)
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "downloads"); os.makedirs(OUT, exist_ok=True)
P = [("01-ronaldo-ballon-dor", "Cristiano Ronaldo - Ballon d'Or.jpg"),
     ("03-salah-super-cup", "Mohamed Salah with UEFA Super Cup.jpg"),
     ("04-maradona-1986", "Diego Maradona holding the FIFA World Cup trophy after beating West Germany in the final.jpg"),
     ("05-liverpool-parade", "LFC Parade 2025 - 54547000448.jpg"),
     ("06-mbappe-world-cup", "Kylian Mbappé with the 2018 Soccer World Cup trophy.jpg"),
     ("07-messi-2026-final", "Lionel Messi Argentina v Spain 19 July 2026-305.jpg"),
     ("08-pele-1970", "Pele celebrating 1970.jpg"),
     ("09-van-dijk-premier-league", "VVD - 2025 Liverpool Trophy Parade.jpg"),
     ("10-france-2018", "France champion of the Football World Cup Russia 2018.jpg")]
def get(u):
    for n in range(3):
        try: return urllib.request.urlopen(urllib.request.Request(u, headers={"User-Agent": "wallpaper-search/1.0"}), timeout=40).read()
        except OSError as e: print("  retry:", e, flush=True); time.sleep(3)
    raise SystemExit("could not fetch")
d = json.loads(get("https://en.wikipedia.org/w/api.php?" + urllib.parse.urlencode({"action": "query", "format": "json", "prop": "imageinfo",
    "titles": "|".join("File:" + t for _, t in P), "iiprop": "url|size|extmetadata", "iiurlwidth": 3840, "iiextmetadatafilter": "LicenseShortName|LicenseUrl|Artist"})))
by = {p["title"][5:]: p["imageinfo"][0] for p in d["query"]["pages"].values() if p.get("imageinfo")}
credits = ["# Photo credits", "", "Photos from Wikimedia Commons.", ""]
def one(pt):
    name, t = pt; i = by[t]; m = i["extmetadata"]; path = os.path.join(OUT, name + ".jpg")
    g = lambda k: re.sub(r"\s+", " ", re.sub("<[^>]+>", " ", m.get(k, {}).get("value", ""))).strip()
    if not os.path.exists(path):
        u = i["thumburl"] if i["width"] > 3840 else i["url"]
        assert urllib.parse.urlparse(u).hostname in ("upload.wikimedia.org", "thumb.wikimedia.org"), u
        t0 = time.time(); b = get(u); assert b[:3] == b"\xff\xd8\xff", ("not a JPEG", t, b[:60])
        open(path, "wb").write(b); print(name, len(b) // 1024, "KB in %.0fs" % (time.time() - t0), flush=True)
    return f"- `{name}.jpg`: \"{t}\", by {g('Artist') or 'unknown'}, {g('LicenseShortName')} {g('LicenseUrl')} - {i['descriptionurl']}"
with cf.ThreadPoolExecutor(3) as ex: credits += list(ex.map(one, P))
open(os.path.join(OUT, "CREDITS.md"), "w", encoding="utf-8").write("\n".join(credits) + "\n")
