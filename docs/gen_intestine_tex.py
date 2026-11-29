# -*- coding: utf-8 -*-
# 生成肠道方块肉质占位贴图：粉红肉色底 + 暗红血丝纹理 + 少量脂肪亮点
import random
from PIL import Image
random.seed(67)
W = H = 16
img = Image.new("RGBA", (W, H))
px = img.load()
base = (178, 76, 92)
for y in range(H):
    for x in range(W):
        n = random.randint(-14, 14)
        r = max(0, min(255, base[0] + n))
        g = max(0, min(255, base[1] + n // 2))
        b = max(0, min(255, base[2] + n // 2))
        px[x, y] = (r, g, b, 255)
# 暗红血丝：几条横向波浪暗纹
for i in range(4):
    y0 = random.randint(1, 14)
    for x in range(W):
        y = (y0 + int(2 * ((x * 7 + i * 3) % 5 - 2) // 2)) % H
        r, g, b, a = px[x, y]
        px[x, y] = (max(0, r - 46), max(0, g - 30), max(0, b - 28), 255)
# 脂肪亮点
for i in range(10):
    x = random.randint(0, 15); y = random.randint(0, 15)
    px[x, y] = (226, 168, 158, 255)
out = r"D:/0CreaterMods/Github/Restaurant67/shared/resources/assets/restaurant67/textures/block/intestine_block.png"
img.save(out)
print("saved", out, img.size)
