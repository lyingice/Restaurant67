# -*- coding: utf-8 -*-
"""程序化生成无限手套物品贴图（16x16 像素画）。
造型：四指朝上的金色拳套 + 左侧拇指 + 下方护腕；六颗宝石 = MJ 宇宙六颗原石配色。
"""
from PIL import Image
import os
import sys

W = H = 16
PAL = {
    '.': (0, 0, 0, 0),
    'D': (0x2E, 0x1F, 0x08, 255),   # 轮廓深褐
    'd': (0x9C, 0x6E, 0x10, 255),   # 暗金（背光面）
    'Y': (0xE3, 0xA8, 0x1C, 255),   # 金
    'L': (0xFF, 0xD7, 0x61, 255),   # 亮金
    'H': (0xFF, 0xF1, 0xBC, 255),   # 高光
    'P': (0x7B, 0x2F, 0xD6, 255),   # 紫（力量）
    'R': (0xD6, 0x2B, 0x2B, 255),   # 红（现实）
    'B': (0x2B, 0x5B, 0xD6, 255),   # 蓝（空间）
    'G': (0x2B, 0xD6, 0x4A, 255),   # 绿（时间）
    'J': (0xE8, 0xE0, 0x2B, 255),   # 黄（心灵）
    'O': (0xE8, 0x84, 0x2B, 255),   # 橙（灵魂）
}
OUT = sys.argv[1] if len(sys.argv) > 1 else "preview.png"

grid = [['.'] * W for _ in range(H)]

def fill(x0, y0, x1, y1, ch):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if 0 <= x < W and 0 <= y < H:
                grid[y][x] = ch

# 四根手指：高矮错落（中指最高），指间留 1 像素空档，描边补成暗缝
FINGERS = ((3, 4, 3), (6, 7, 2), (9, 10, 2), (12, 13, 3))
for x0, x1, ytop in FINGERS:
    fill(x0, ytop, x1, 6, 'Y')
    fill(x0, ytop, x1, ytop, 'L')    # 指尖亮金
    fill(x1, ytop + 1, x1, 6, 'd')   # 右侧背光
# 手背（拳面）
fill(3, 7, 13, 10, 'Y')
fill(13, 7, 13, 10, 'd')
# 拇指（左侧凸出）
fill(1, 7, 2, 9, 'Y')
fill(1, 7, 1, 7, 'L')
# 护腕：暗金一圈 + 亮金底沿
fill(2, 11, 13, 12, 'd')
fill(2, 13, 13, 13, 'Y')
# 高光
fill(4, 8, 5, 8, 'H')
fill(3, 11, 4, 11, 'L')
fill(6, 13, 9, 13, 'L')

# 六颗宝石：四个指节 + 拇指 + 手背
GEMS = [(3, 5, 'P'), (6, 4, 'R'), (9, 4, 'B'), (12, 5, 'G'),
        (1, 8, 'J'), (8, 9, 'O')]
for gx, gy, ch in GEMS:
    grid[gy][gx] = ch

# 深色描边：空像素若与实心像素四邻接则画轮廓
FILLED = set('dYLHPGRBGJO')
outline = []
for y in range(H):
    for x in range(W):
        if grid[y][x] != '.':
            continue
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < W and 0 <= ny < H and grid[ny][nx] in FILLED:
                outline.append((x, y))
                break
for x, y in outline:
    grid[y][x] = 'D'

img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
px = img.load()
for y in range(H):
    for x in range(W):
        px[x, y] = PAL[grid[y][x]]
img.save(OUT)
img.resize((W * 16, H * 16), Image.NEAREST).save(os.path.splitext(OUT)[0] + "_preview.png")
print("saved", OUT)
for row in grid:
    print(''.join(row))
