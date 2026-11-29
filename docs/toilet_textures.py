# -*- coding: utf-8 -*-
# toilet 模块占位贴图生成：物品图标 + 三种实体贴图（64x64，与 ToiletBoxModel 的 UV 对应）
import os, random
from PIL import Image

random.seed(67)
ROOT = r"D:\0CreaterMods\Github\Restaurant67\shared\resources\assets\restaurant67"
os.makedirs(os.path.join(ROOT, "textures", "item"), exist_ok=True)
os.makedirs(os.path.join(ROOT, "textures", "entity"), exist_ok=True)

def noise_fill(img, base, vary=8, box=None):
    px = img.load()
    x0, y0, x1, y1 = box or (0, 0, img.width, img.height)
    for y in range(y0, y1):
        for x in range(x0, x1):
            d = random.randint(-vary, vary)
            px[x, y] = tuple(max(0, min(255, c + d)) for c in base) + (255,)

def rect(img, box, color):
    px = img.load()
    for y in range(box[1], box[3]):
        for x in range(box[0], box[2]):
            px[x, y] = color + (255,)

# ---- 物品：扎啤石螺母（金色六角螺母 + 啤酒泡沫点缀），16x16 ----
item = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
px = item.load()
gold = (212, 160, 40); gold_hi = (245, 205, 90); gold_lo = (140, 95, 20); outline = (70, 45, 10)
# 六角螺母轮廓（像素六边形）
hex_rows = {
    3: (5, 10), 4: (4, 11), 5: (3, 12), 6: (3, 12), 7: (3, 12),
    8: (3, 12), 9: (3, 12), 10: (3, 12), 11: (4, 11), 12: (5, 10),
}
for y, (x0, x1) in hex_rows.items():
    for x in range(x0, x1 + 1):
        edge = x in (x0, x1) or y in (3, 12)
        px[x, y] = (outline if edge else (gold_hi if y < 6 else gold)) + (255,)
# 中心孔
for y in range(6, 10):
    for x in range(6, 10):
        px[x, y] = (gold_lo if (x, y) not in ((6, 6), (9, 9)) else outline) + (255,)
# 啤酒泡沫（左上角白色小泡）
for (x, y) in ((2, 2), (3, 1), (4, 2), (2, 3), (3, 3), (1, 2)):
    px[x, y] = (250, 248, 235, 255)
item.save(os.path.join(ROOT, "textures", "item", "draft_stone_nut.png"))

# ---- 公厕：白色陶瓷 + 马桶水面（桶身顶面 UV 位于 (10,16)-(20,26)）----
toilet = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
noise_fill(toilet, (242, 244, 246), 5)
rect(toilet, (10, 16, 20, 26), (120, 180, 220))   # 水面（浅蓝）
rect(toilet, (12, 18, 18, 24), (150, 205, 235))   # 水面高光
rect(toilet, (0, 32, 22, 46), (230, 232, 236))    # 水箱略灰
rect(toilet, (8, 34, 14, 37), (180, 185, 195))    # 冲水按钮
toilet.save(os.path.join(ROOT, "textures", "entity", "public_toilet.png"))

# ---- 黄金巨蟒（大便）：金棕色盘绕 + 眼睛（UV (48,36) 与 (48,40)，前面在 (49,37)/(49,41)）----
python = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
noise_fill(python, (178, 128, 42), 12)
rect(python, (0, 20, 48, 36), (160, 110, 34))     # 中层盘绕略深
rect(python, (0, 36, 32, 47), (190, 140, 50))     # 上层略亮
rect(python, (32, 36, 48, 42), (205, 155, 62))    # 尖顶
rect(python, (48, 36, 54, 39), (250, 250, 250))   # 左眼白
rect(python, (48, 40, 54, 43), (250, 250, 250))   # 右眼白
rect(python, (49, 37, 51, 39), (20, 20, 20))      # 左瞳孔
rect(python, (49, 41, 51, 43), (20, 20, 20))      # 右瞳孔
python.save(os.path.join(ROOT, "textures", "entity", "golden_python.png"))

# ---- 围观群众：灰蓝外套 + 浅色头（头前面 UV (8,8)-(16,16) 画眼睛）----
spec = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
noise_fill(spec, (108, 118, 138), 8)
rect(spec, (0, 0, 32, 16), (222, 196, 168))       # 头部肤色
rect(spec, (8, 8, 16, 16), (228, 204, 178))       # 脸前面
rect(spec, (9, 10, 11, 12), (30, 30, 30))         # 左眼
rect(spec, (13, 10, 15, 12), (30, 30, 30))        # 右眼
rect(spec, (10, 14, 14, 15), (150, 90, 80))       # 嘴
rect(spec, (0, 16, 24, 32), (86, 96, 116))        # 躯干外套
rect(spec, (24, 16, 48, 32), (78, 88, 108))       # 手臂
rect(spec, (0, 32, 32, 46), (60, 66, 82))         # 腿
spec.save(os.path.join(ROOT, "textures", "entity", "spectator_mob.png"))

print("textures done")
