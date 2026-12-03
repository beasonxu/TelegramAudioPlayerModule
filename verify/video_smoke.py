"""Phone-emulator test through the same controls a user sees."""
import argparse
import re
import struct
from PIL import Image
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument("--adb",required=True)
p.add_argument("--serial",required=True)
p.add_argument("--screenshots",required=True,type=Path)
p.add_argument("--landscape",action=argparse.BooleanOptionalAction,default=True)
args=p.parse_args()
assert args.serial.startswith("emulator-")
pkg="dev.beason.playerdemo"
def adb(*params,binary=False):
    return subprocess.check_output([args.adb,"-s",args.serial,*params],text=not binary)
def screen():
    adb("shell","rm","-f","/data/local/tmp/beason_video_demo.xml")
    out=adb("shell","uiautomator","dump","/data/local/tmp/beason_video_demo.xml")
    assert "dumped to" in out,out
    return ET.fromstring(adb("shell","cat","/data/local/tmp/beason_video_demo.xml"))
def lookup(tree,text):
    return next((x for x in tree.iter("node") if text in (x.get("text"),x.get("content-desc"))),None)
def point(tree,name,fraction=.5):
    n=lookup(tree,name)
    assert n is not None,(name,[(x.get("text"),x.get("content-desc")) for x in tree.iter("node")])
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    return round(x+(r-x)*fraction),(y+b)//2
def tap(x,y): adb("shell","input","tap",str(x),str(y))
def action(tree,name,fraction=.5): tap(*point(tree,name,fraction))
def timestamp(tree):
    v=next((x.get("text") for x in tree.iter("node") if re.fullmatch(r"\d+:\d\d / 0:42",x.get("text") or "")),None)
    assert v is not None, [(x.get("text"),x.get("content-desc")) for x in tree.iter("node")]
    m,s=map(int,v.split(" / ")[0].split(":"))
    return m*60+s
def capture(name=None):
    b=adb("exec-out","screencap","-p",binary=True)
    assert b[:8]==b"\x89PNG\r\n\x1a\n"
    if name:
        args.screenshots.mkdir(parents=True,exist_ok=True)
        (args.screenshots/name).write_bytes(b)
    return struct.unpack(">II",b[16:24])
def wait_for_rotation():
    for _ in range(10):
        w,h=capture()
        if w>h: return
        time.sleep(.25)
    raise AssertionError("Did not rotate into landscape")

adb("shell","am","force-stop",pkg)
adb("shell","am","start","-W","-n",pkg+"/.DemoActivity")
action(screen(),"打开视频播放器")
root=screen()
assert lookup(root,"关闭视频") is not None
action(root,"视频设置")
root=screen()
assert lookup(root,"循环播放") is not None
capture("video-settings.png")
action(root,"循环播放")
action(screen(),"更多视频选项")
action(screen(),"静音")
action(screen(),"更多视频选项")
root=screen()
assert lookup(root,"恢复声音") is not None
capture("video-more.png")
action(root,"恢复声音")
root=screen()
start=timestamp(root)
assert start==0 and lookup(root,"播放视频") is not None
action(root,"视频进度",.28)
root=screen()
before=timestamp(root)
assert 8<=before<=16,before
w,h=capture()
x=round(w*.85); y=round(h*.40)
adb("shell",f"input tap {x} {y}; sleep 0.12; input tap {x} {y}")
root=screen()
advanced=timestamp(root)
assert 9<=advanced-before<=11,(before,advanced)
capture("video-portrait.png")
action(root,"全屏")
if args.landscape: wait_for_rotation()
root=screen()
if lookup(root,"Got it") is not None:
    action(root,"Got it")
    root=screen()
assert lookup(root,"退出全屏") is not None and lookup(root,"本地视频") is None
assert abs(timestamp(root)-advanced)<=1
capture("video-fullscreen.png")
if args.landscape:
    image = Image.open(args.screenshots/"video-fullscreen.png").convert("RGB")
    w,h=image.size
    if abs(w/h-16/9)<.04:
        assert image.getpixel((round(w*.12),round(h*.57)))[2]>20, "16:9 video did not fill matching display"
adb("shell","input","keyevent","KEYCODE_BACK")
root=screen()
assert lookup(root,"全屏") is not None and lookup(root,"本地视频") is not None
assert abs(timestamp(root)-advanced)<=1
play=point(root,"播放视频")
tap(*play)
time.sleep(4)
# After automatic hide, a side tap on the video reveals the center controls.
w,h=capture()
tap(round(w*.76),round(h*.46))
time.sleep(.5)
tap(*play)
root=screen()
assert lookup(root,"播放视频") is not None
assert timestamp(root)>advanced
# Left-side double tap rewinds while paused.
x=round(w*.15); y=round(h*.40)
prior=timestamp(root)
adb("shell",f"input tap {x} {y}; sleep 0.12; input tap {x} {y}")
root=screen()
assert 8<=prior-timestamp(root)<=11
action(root,"关闭视频")
assert lookup(screen(),"打开视频播放器") is not None
print("PASS: local decoded timecode, scrub, +/-10s, toolbar menus, mute/restore, fullscreen, Back, auto-hide/reveal, no position reset.")
