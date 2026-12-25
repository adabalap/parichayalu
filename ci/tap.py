"""Prints the centre of the first thing on screen with this text or description. Usage: tap.py screen.xml text"""
import re, sys
for node in re.findall(r"<node [^>]*>", open(sys.argv[1], encoding="utf-8").read()):
    a = dict(re.findall(r'([\w-]+)="([^"]*)"', node))
    want = sys.argv[2].lower(); seen = (a.get("text", "").lower(), a.get("content-desc", "").lower())
    if want in seen or want.endswith("*") and any(x.startswith(want[:-1]) for x in seen):
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", a["bounds"])); print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit()
sys.exit(1)
