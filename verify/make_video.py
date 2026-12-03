"""Generate a 42-second local timecoded clip without third-party media."""
import subprocess
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

target = Path(__file__).resolve().parents[1] / "demo/src/main/res/raw/video_demo.mp4"
width, height, fps = 480,270,24
ff = subprocess.Popen(["ffmpeg","-y","-hide_banner","-loglevel","error","-f","rawvideo","-pixel_format","rgb24",
    "-video_size",f"{width}x{height}","-framerate",str(fps),"-i","-","-c:v","libx264","-preset","fast",
    "-crf","24","-pix_fmt","yuv420p","-movflags","+faststart","-g","48",str(target)], stdin=subprocess.PIPE)
assert ff.stdin
bg = Image.new("RGB",(width,height),"#172944")
d=ImageDraw.Draw(bg)
for x in range(0,width,40): d.line((x,0,x,height), fill="#263d59")
for y in range(0,height,40): d.line((0,y,width,y), fill="#263d59")
try:
    label=ImageFont.truetype("/System/Library/Fonts/Menlo.ttc", 42)
    time_font=ImageFont.truetype("/System/Library/Fonts/Menlo.ttc", 28)
except OSError:
    label=ImageFont.load_default(size=42)
    time_font=ImageFont.load_default(size=28)
d.text((30,70),"Video preview",font=label,fill="#e3f5ff")
for frame in range(42*fps):
    image=bg.copy(); draw=ImageDraw.Draw(image)
    s=frame//fps
    draw.text((32,133),f"00:{s:02d}.{(frame % fps)*100//fps:02d}",font=time_font,fill="#86e4d3")
    x=32+int(410*frame/(42*fps))
    draw.rounded_rectangle((32,206,448,211),radius=2,fill="#415670")
    draw.rounded_rectangle((32,206,max(36,x),211),radius=2,fill="#86e4d3")
    ff.stdin.write(image.tobytes())
ff.stdin.close()
if ff.wait(): raise SystemExit("ffmpeg failed")
