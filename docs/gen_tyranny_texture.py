# -*- coding: utf-8 -*-
from PIL import Image
import os
S = 16
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
px = img.load()
GOLD = (212, 175, 55, 255)
GOLD_D = (150, 118, 30, 255)
RED = (158, 27, 32, 255)
RED_D = (108, 15, 20, 255)
INK = (46, 10, 12, 255)
HOLE = (60, 42, 20, 255)
# 竖直符卡：金边 x4..11, y2..14
for y in range(2, 15):
    for x in range(4, 12):
        edge = (x == 4 or x == 11 or y == 2 or y == 14)
        px[x, y] = GOLD if edge else RED
# 内侧暗红描边
for y in range(3, 14):
    px[5, y] = RED_D
    px[10, y] = RED_D
for x in range(5, 11):
    px[x, 3] = RED_D
    px[x, 13] = RED_D
# 顶部挂环
px[7, 0] = GOLD_D; px[8, 0] = GOLD_D
px[6, 1] = GOLD; px[9, 1] = GOLD
px[7, 1] = HOLE; px[8, 1] = HOLE
# 中央「霸」意抽象符文（横竖笔画）
for x in range(6, 10):
    px[x, 5] = INK
    px[x, 8] = INK
    px[x, 11] = INK
for y in range(5, 12):
    px[7, y] = INK
px[6, 6] = INK; px[9, 6] = INK
px[6, 9] = INK; px[9, 9] = INK
px[8, 10] = INK; px[6, 12] = INK; px[9, 12] = INK
# 金边角点缀
px[4, 2] = GOLD_D; px[11, 2] = GOLD_D; px[4, 14] = GOLD_D; px[11, 14] = GOLD_D
out = r"D:/0CreaterMods/Github/Restaurant67/shared/resources/assets/restaurant67/textures/item/tyranny_talisman.png"
os.makedirs(os.path.dirname(out), exist_ok=True)
img.save(out)
print("saved", out, img.size)
