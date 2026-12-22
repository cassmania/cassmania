"""에뮬레이터 화면에서 글자로 버튼을 찾아 누른다. 사용: python3 ui.py tap "<글자>" | has "<글자>" | dump"""
import re, subprocess, sys, time, xml.etree.ElementTree as ET

def dump():
    for _ in range(5):
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
        x = subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout
        if "<hierarchy" in x:
            return ET.fromstring(x[x.index("<hierarchy"):])
        time.sleep(1)
    return None

def find(root, text):
    # 글자가 똑같은 것을 먼저 찾고(예: '4시간' 이 '24시간' 에 걸리지 않게), 없으면 포함하는 것을 찾는다
    for n in root.iter("node"):
        if (n.get("text") or "") == text or (n.get("content-desc") or "") == text:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2
    for n in root.iter("node"):
        t = (n.get("text") or "") + "|" + (n.get("content-desc") or "")
        if text in t:
            m = re.findall(r"\d+", n.get("bounds"))
            x1, y1, x2, y2 = map(int, m)
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None

cmd, *rest = sys.argv[1:]
root = dump()
if cmd == "dump":
    for n in root.iter("node"):
        if n.get("text") or n.get("content-desc"):
            print(n.get("bounds"), n.get("text"), n.get("content-desc"))
elif cmd == "has":
    sys.exit(0 if root is not None and find(root, rest[0]) else 1)
elif cmd == "tap":
    p = find(root, rest[0]) if root is not None else None
    if not p:
        print("not found:", rest[0]); sys.exit(1)
    subprocess.run(["adb", "shell", "input", "tap", str(p[0]), str(p[1])])
