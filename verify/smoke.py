"""Smoke test on an explicitly selected emulator; never use a physical device."""
import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

p = argparse.ArgumentParser()
p.add_argument("--adb", required=True)
p.add_argument("--serial", required=True)
p.add_argument("--screenshots", type=Path, required=True)
args = p.parse_args()
assert args.serial.startswith("emulator-"), "Use an Android emulator only"
PACKAGE = "dev.beason.playerdemo"
def adb(*params, binary=False):
    return subprocess.check_output([args.adb, "-s", args.serial, *params], text=not binary)
def screen():
    adb("shell", "rm", "-f", "/data/local/tmp/beason_audio_demo.xml")
    result = adb("shell", "uiautomator", "dump", "/data/local/tmp/beason_audio_demo.xml")
    assert "dumped to" in result, result
    return ET.fromstring(adb("shell", "cat", "/data/local/tmp/beason_audio_demo.xml"))
def find(root, val):
    return next((n for n in root.iter("node") if val in (n.get("text"), n.get("content-desc"))), None)
def tap(root, name, fraction=0.5):
    node = find(root,name)
    assert node is not None, (name, ET.tostring(root,encoding="unicode")[-5500:])
    x,y,w,h = map(int,re.findall(r"\d+",node.get("bounds")))
    adb("shell","input","tap",str(round(x+(w-x)*fraction)),str((y+h)//2))
def activity():
    adb("shell","am","start","-W","-n",PACKAGE+"/.DemoActivity")
def still_playing():
    s=adb("shell","dumpsys","media_session")
    match=re.search(r"package="+re.escape(PACKAGE)+r".*?state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)\)?, position=(\d+)",s,re.S)
    assert match and match.group(1)=="3",s[-6500:]
    return int(match.group(2))
def capture(name):
    args.screenshots.mkdir(parents=True,exist_ok=True)
    (args.screenshots/name).write_bytes(adb("exec-out","screencap","-p",binary=True))

def key(value):
    adb("shell","input","keyevent",value)

def playback():
    return adb("shell","dumpsys","media_session").split("package="+PACKAGE,1)[1].split("Record for full_user",1)[0]

activity()
root=screen()
if find(root,"收起播放器") is not None:
    tap(root,"收起播放器")
    root=screen()
tap(root,"播放内置示例")
time.sleep(1)
still_playing()
capture("mini.png")
key("KEYCODE_MEDIA_PAUSE")
root=screen()
assert find(root,"展开播放器：晨光") is not None and find(root,"播放") is not None
tap(root,"展开播放器：晨光")
root=screen()
assert find(root,"晨光") is not None and find(root,"♪  晨光") is not None
tap(root,"搜索播放列表")
adb("shell","input","text","nonexistent")
root=screen()
assert find(root,"♪  晨光") is None
tap(root,"收起播放器")
root=screen()
assert find(root,"♪  晨光") is not None
tap(root,"更多音频选项")
assert find(screen(),"播放倍速") is not None
capture("audio-menu.png")
key("KEYCODE_BACK")
tap(screen(),"播放顺序")
root=screen()
assert all(find(root,t) is not None for t in ("单曲循环","列表循环","随机播放","顺序播放"))
key("KEYCODE_BACK")
root=screen()
tap(root,"下一首")
root=screen()
assert find(root,"♪  微风") is not None
tap(root,"播放进度",0.22)
root=screen()
assert any(n.get("text") not in ("0:00","0:40") and re.fullmatch(r"0:\d\d", n.get("text") or "") for n in root.iter("node"))
tap(root,"播放倍速")
tap(screen(),"1.5×")
root=screen()
assert find(root,"1.5×") is not None
tap(root,"播放")
time.sleep(0.5)
p1=still_playing()
key("KEYCODE_HOME")
time.sleep(1)
assert still_playing() >= p1
try:
    key("KEYCODE_SLEEP")
    time.sleep(1)
    still_playing()
    adb("shell","cmd","media_session","dispatch","pause")
    for _ in range(6):
        info = playback()
        if "PAUSED(2)" in info or "state=2," in info: break
        time.sleep(0.3)
    else: raise AssertionError(info)
finally:
    key("KEYCODE_WAKEUP")
    adb("shell","wm","dismiss-keyguard")
activity()
root=screen()
assert find(root,"♪  微风") is not None or find(root,"展开播放器：微风") is not None
if find(root,"展开播放器：微风") is not None:
    tap(root,"展开播放器：微风")
    root=screen()
assert find(root,"1.5×") is not None and find(root,"播放") is not None
capture("panel.png")
print("PASS: audio, mini/full panel, queue, seek, speed, continued session on Home and screen off, system pause.")
