# 生成模组贴图(PIL)与音效(合成WAV->ffmpeg转OGG)。输出目录由参数传入。
import math
import os
import struct
import subprocess
import sys
import wave

from PIL import Image, ImageDraw, ImageFont

OUT = sys.argv[1]  # .../shared/resources/assets/restaurant67
TEX_ITEM = os.path.join(OUT, "textures", "item")
TEX_EFF = os.path.join(OUT, "textures", "mob_effect")
SND = os.path.join(OUT, "sounds")
for d in (TEX_ITEM, TEX_EFF, SND):
    os.makedirs(d, exist_ok=True)


def font(size):
    for p in ("C:/Windows/Fonts/arialbd.ttf", "C:/Windows/Fonts/arial.ttf"):
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


# --- 67营业执照 16x16 ---
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rectangle([1, 1, 14, 14], fill=(243, 233, 210, 255), outline=(120, 30, 30, 255))
d.rectangle([2, 2, 13, 3], fill=(178, 34, 34, 255))  # 顶部红条
d.text((3, 4), "67", font=font(8), fill=(178, 34, 34, 255))
d.ellipse([10, 10, 13, 13], fill=(212, 175, 55, 255))  # 金色印章
d.line([3, 12, 8, 12], fill=(120, 30, 30, 255))
img.save(os.path.join(TEX_ITEM, "business_license_67.png"))

# --- 67食客 效果图标 18x18 ---
eff = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
e = ImageDraw.Draw(eff)
e.ellipse([2, 7, 15, 15], fill=(178, 34, 34, 255))  # 红碗
e.ellipse([4, 6, 13, 10], fill=(243, 233, 210, 255))  # 碗口
e.line([5, 2, 5, 5], fill=(200, 200, 200, 255))  # 蒸汽
e.line([9, 1, 9, 5], fill=(200, 200, 200, 255))
e.line([13, 2, 13, 5], fill=(200, 200, 200, 255))
eff.save(os.path.join(TEX_EFF, "diner_67.png"))


# --- 音效合成 ---
def write_wav(path, samples, rate=44100):
    with wave.open(path, "w") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", max(-32767, min(32767, int(s * 32767)))) for s in samples))


def bell(freq, dur, rate=44100):
    n = int(dur * rate)
    out = []
    for i in range(n):
        t = i / rate
        env = math.exp(-3.5 * t)
        s = (math.sin(2 * math.pi * freq * t) * 0.6
             + math.sin(2 * math.pi * freq * 2 * t) * 0.25
             + math.sin(2 * math.pi * freq * 3 * t) * 0.12)
        out.append(s * env * 0.7)
    return out


def mix(a, b):
    n = max(len(a), len(b))
    return [(a[i] if i < len(a) else 0) + (b[i] if i < len(b) else 0) for i in range(n)]


# 展开：开饭铃(双音) + 低沉空间置换音
open_samples = mix(bell(880, 1.2), bell(1320, 1.0))
low = []
for i in range(int(0.8 * 44100)):
    t = i / 44100
    low.append(math.sin(2 * math.pi * 90 * t) * math.exp(-2 * t) * 0.4)
open_samples = mix(open_samples, low)
write_wav(os.path.join(SND, "domain_open.wav"), open_samples)

# 溃散：下行音
close_samples = []
for i in range(int(0.9 * 44100)):
    t = i / 44100
    f = 660 - 300 * t
    close_samples.append(math.sin(2 * math.pi * f * t) * math.exp(-3 * t) * 0.6)
write_wav(os.path.join(SND, "domain_close.wav"), close_samples)

for name in ("domain_open", "domain_close"):
    wav = os.path.join(SND, name + ".wav")
    ogg = os.path.join(SND, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5", ogg],
                   check=True, capture_output=True)
    os.remove(wav)

print("assets generated:")
for root, _, files in os.walk(OUT):
    for f in files:
        if f.endswith((".png", ".ogg")):
            print(" ", os.path.relpath(os.path.join(root, f), OUT))
