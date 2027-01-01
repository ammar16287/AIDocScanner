"""Renders store/ graphics from tools/art with headless Chrome. Needs Pillow. Usage: python tools/store_art.py [icon]"""
import pathlib, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import quote, urlencode
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
ART, STORE = ROOT / "tools/art", ROOT / "store"
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
SHOTS = [
    ("home", "Scan it. Find it.", "Every document in one searchable place"),
    ("receipt", "Receipts, read for you", "Merchant, date, total and tax picked out"),
    ("annotate", "Fill, sign, highlight", "Finish paperwork right on your phone"),
    ("expenses", "Expenses by month", "Export your receipts to Excel or CSV"),
    ("review", "Check before you save", "Rotate, enhance, sign and edit pages"),
    ("welcome", "Every tool is free", "Supported by ads. No account needed."),
]

def render(page, out, w, h, query=""):
    # Throwaway profile: never touches the real Chrome profile.
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
                        "--force-device-scale-factor=1", f"--user-data-dir={tmp}", f"--window-size={w},{h}",
                        f"--screenshot={out}", (ART / page).as_uri() + query], check=True, capture_output=True, timeout=60)
    im = Image.open(out).convert("RGB")
    assert im.size == (w, h), (out, im.size)
    im.save(out, optimize=True)

jobs = [("icon.html", STORE / "icon-512.png", 512, 512)]
if "icon" not in sys.argv:
    (STORE / "screenshots").mkdir(parents=True, exist_ok=True)
    jobs.append(("feature.html", STORE / "feature-1024x500.png", 1024, 500))
    for n, (img, t, s) in enumerate(SHOTS):
        q = "?" + urlencode(dict(img=f"raw/{img}.png", t=t, s=s, dark=n % 2), quote_via=quote)
        jobs.append(("shot.html", STORE / f"screenshots/{n + 1}.png", 1080, 1920, q))
with ThreadPoolExecutor(2) as pool:
    list(pool.map(lambda j: render(*j), jobs))
print("rendered", len(jobs))
