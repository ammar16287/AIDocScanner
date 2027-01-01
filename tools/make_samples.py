"""Fictional sample documents used for the store screenshots. Output: tools/art/samples/*.png"""
import pathlib, subprocess, tempfile
from concurrent.futures import ThreadPoolExecutor
OUT = pathlib.Path(__file__).resolve().parent / "art/samples"
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
CSS = "<meta charset=utf-8><style>body{margin:0;padding:90px;font:30px/1.55 Arial;color:#15171f;background:#fff;box-sizing:border-box}h1{font-size:58px;margin:0 0 20px}table{width:100%;border-collapse:collapse}td,th{padding:16px 8px;text-align:left;border-bottom:2px solid #dde}td:last-child,th:last-child{text-align:right}</style>"
DOCS = {
 "receipt": (900, 1300, CSS + """<style>body{font:32px/1.6 Consolas}h1{font-size:50px;text-align:center}td{border:0;padding:8px 0}</style>
<h1>GREEN LEAF CAFE</h1><p>Date: 12/28/2026 &nbsp; 10:24<br>Receipt No: 3107</p><table><tr><td>Flat white x2<td>9.00<tr><td>Avocado toast<td>11.50<tr><td>Berry muffin<td>4.50<tr><td>Subtotal<td>25.00<tr><td>Tax<td>2.00<tr><td><b>TOTAL USD<td><b>27.00</table><p>Thank you, come again!</p>"""),
 "invoice": (1240, 1754, CSS + """<h1 style="background:#1b2a5b;color:#fff;margin:-90px -90px 50px;padding:60px 90px">BRIGHTWAY STUDIO</h1><h1>INVOICE</h1>
<p>Invoice No: BW-0219<br>Date: 12/21/2026<br>Due Date: 01/20/2027<br>Bill To: Maple Street Books</p><table><tr><th>Description<th>Amount<tr><td>Window display design<td>640.00<tr><td>Poster set<td>310.00<tr><td>Subtotal<td>950.00<tr><td>Tax<td>76.00<tr><td><b>Total Amount USD<td><b>1,026.00</table><p>Payment terms: 30 days. Thank you for your business.</p>"""),
 "contract": (1240, 1754, CSS + """<h1>RENTAL AGREEMENT</h1><p>This Agreement is made on 1 December 2026 between Harbor Row Rentals (the "Owner") and Maple Street Books (the "Tenant"). The parties hereby agree:</p>
<p>1. Term. The agreement starts on 1 January 2027 and runs for twelve months.</p><p>2. Rent. The Tenant shall pay the rent on the first day of each month.</p><p>3. Care. The Tenant shall keep the shop clean and in good repair.</p><p>4. Ending. Either party may end this agreement with sixty days written notice.</p><br><br><p>Signature of Owner: ____________________</p><p>Signature of Tenant: ____________________</p><p>Date: ____________________</p>"""),
 "notes": (1240, 1754, CSS + """<style>body{background:#fffdf2;font:36px/1.7 "Segoe Print"}</style><h1>Meeting notes</h1><p>Spring window plan</p><ul><li>Move the travel shelf to the front</li><li>Order paper leaves and ribbon</li><li>Ask about the reading club poster</li><li>Set up on Saturday morning</li></ul>"""),
}
def go(item):
    name, (w, h, html) = item
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        page = pathlib.Path(t, "p.html"); page.write_text("<!doctype html>" + html, encoding="utf-8")
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={t}/u", f"--window-size={w},{h}", f"--screenshot={OUT / (name + '.png')}", page.as_uri()], check=True, capture_output=True, timeout=60)
OUT.mkdir(parents=True, exist_ok=True)
with ThreadPoolExecutor(2) as p: list(p.map(go, DOCS.items()))
