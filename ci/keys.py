"""Is the box being typed in fully above the keyboard? Usage: keys.py screen.xml keyboard_top [text that must be seen too]"""
import re, sys
nodes = [dict(re.findall(r'([\w-]+)="([^"]*)"', n)) for n in re.findall(r"<node [^>]*>", open(sys.argv[1], encoding="utf-8").read())]
top = int(sys.argv[2]); box = lambda a: list(map(int, re.findall(r"-?\d+", a["bounds"])))
on = [a for a in nodes if a.get("focused") == "true" and "EditText" in a.get("class", "")]
if not on: sys.exit("no box has the cursor")
x1, y1, x2, y2 = box(on[0])
if y2 > top or y2 - y1 < 60: sys.exit(f"box {y1}-{y2}, keyboard from {top}")
for want in sys.argv[3:]:
    hit = [box(a) for a in nodes if want.lower() in (a.get("text", "") + a.get("content-desc", "")).lower()]
    if not any(b[3] <= top and b[3] > b[1] for b in hit): sys.exit(f'"{want}" is at {hit}, keyboard from {top}')
print(f"box ends {y2}, keyboard from {top}")
