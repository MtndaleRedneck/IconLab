#!/usr/bin/env python3
"""Tiny uiautomator helper: ui.py find|has|tap|widget  (reads a fresh dump via adb)."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET

def dump():
    for _ in range(5):
        subprocess.run(["adb", "shell", "rm", "-f", "/sdcard/ui.xml"], capture_output=True)
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
        r = subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True)
        if "<hierarchy" in r.stdout:
            return ET.fromstring(r.stdout[r.stdout.index("<hierarchy"):])
        time.sleep(1)
    sys.exit("FAIL: no UI dump")

def bounds(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    return tuple(map(int, m.groups())) if m else None

def nodes(root, text=None, cls=None, pkg=None, rx=None, desc=None, clsrx=None):
    out = []
    for n in root.iter("node"):
        t = n.get("text", "")
        if text is not None and t != text: continue
        if rx is not None and not re.search(rx, t) and not re.search(rx, n.get("content-desc", "")): continue
        if desc is not None and n.get("content-desc", "") != desc: continue
        if cls is not None and n.get("class") != cls: continue
        if clsrx is not None and not re.search(clsrx, n.get("class", "")): continue
        if pkg is not None and n.get("package") != pkg: continue
        if bounds(n): out.append(n)
    return out

def center(n):
    l, t, r, b = bounds(n)
    return (l + r) // 2, (t + b) // 2

def clickable_ancestor(root, n):
    parent = {c: p for p in root.iter() for c in p}
    cur = n
    while cur is not None:
        if cur.get("clickable") == "true":
            return cur
        cur = parent.get(cur)
    return None

if __name__ == "__main__":
    cmd = sys.argv[1]
    kw = {}
    for a in sys.argv[2:]:
        k, v = a.split("=", 1)
        kw[k] = v
    last = kw.pop("last", None) is not None
    root = dump()
    ns = nodes(root, **kw)
    if cmd == "has":
        sys.exit(0 if ns else 1)
    if cmd == "hasbtn":
        ok = any((lambda a: a is not None and a.get("enabled") == "true")(clickable_ancestor(root, n)) for n in ns)
        sys.exit(0 if ok else 1)
    if cmd == "tapbtn":
        for n in reversed(ns):
            a = clickable_ancestor(root, n)
            if a is not None and a.get("enabled") == "true":
                x, y = center(a)
                subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)], check=True)
                print(f"tap {x},{y} on enabled button for {n.get('text')}")
                sys.exit(0)
        sys.exit(1)
    if cmd == "count":
        print(len(ns)); sys.exit(0)
    if not ns:
        sys.exit(1)
    n = ns[-1] if last else ns[0]
    if cmd == "bounds":
        print(*bounds(n))
    elif cmd == "tap":
        x, y = center(n)
        subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)], check=True)
        print(f"tap {x},{y} on {n.get('text') or n.get('class')}")
