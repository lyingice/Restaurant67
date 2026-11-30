# -*- coding: utf-8 -*-
# 生成奇异法术「圆形橙色传送门」贴图：圆形橙色旋涡门面（中心亮、边缘暗）+ 深色金属门框边环，四角透明。
# 用法: python tools/gen_sorcery_portal.py
# 输出: shared/resources/assets/restaurant67/textures/entity/sorcery_portal.png (128x128 RGBA)
import math
import os

from PIL import Image

SIZE = 128
HALF = SIZE / 2.0
CENTER = (SIZE - 1) / 2.0

OUT = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "shared", "resources", "assets", "restaurant67", "textures", "entity", "sorcery_portal.png")

# ---- 几何参数（归一化半径，1.0 = 图像半宽） ----
R_VORTEX = 0.870      # 内盘（旋涡）外边界
R_RIM_OUT = 0.995     # 门框边环外沿
EDGE_FEATHER = 0.014  # 外沿抗锯齿宽度
RIM_LIP = 0.20        # 边环内侧「热光唇」占比

# ---- 旋涡径向配色（中心亮白 -> 橙 -> 暗红） ----
STOPS = [
    (0.00, (255, 252, 238)),
    (0.12, (255, 234, 172)),
    (0.26, (255, 188, 78)),
    (0.46, (255, 146, 30)),
    (0.68, (250, 98, 10)),
    (0.86, (206, 60, 4)),
    (1.00, (156, 38, 2)),
]


def lerp(a, b, t):
    return a + (b - a) * t


def lerp3(c1, c2, t):
    return (lerp(c1[0], c2[0], t), lerp(c1[1], c2[1], t), lerp(c1[2], c2[2], t))


def clamp01(x):
    return 0.0 if x < 0.0 else (1.0 if x > 1.0 else x)


def smoothstep(e0, e1, x):
    if e0 == e1:
        return 0.0 if x < e0 else 1.0
    t = clamp01((x - e0) / (e1 - e0))
    return t * t * (3.0 - 2.0 * t)


def gradient(t):
    """按 t(0..1) 采样旋涡径向配色。"""
    t = clamp01(t)
    for i in range(len(STOPS) - 1):
        t0, c0 = STOPS[i]
        t1, c1 = STOPS[i + 1]
        if t <= t1:
            local = 0.0 if t1 == t0 else (t - t0) / (t1 - t0)
            return lerp3(c0, c1, local)
    return STOPS[-1][1]


def hash_noise(ix, iy):
    """确定性像素噪声 (-1..1)，给旋涡加细微颗粒，避免死板渐变。"""
    n = (ix * 374761393 + iy * 668265263) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n >> 8) & 0xFFFF) / 32767.5 - 1.0


def vortex_color(r, theta, t):
    """内盘颜色：径向渐变 + 三条螺旋转臂 + 高热核心。"""
    color = gradient(t)
    # 螺旋调亮/调暗：沿半径扭转的旋臂
    phase = 6.2 * (1.0 - t)
    arm = math.sin(3.0 * theta + phase)
    arm2 = math.sin(6.0 * theta - phase * 1.7)
    mod = 0.86 + 0.30 * (0.5 + 0.5 * arm) + 0.10 * (0.5 + 0.5 * arm2)
    # 旋臂高光：冲到接近白的亮纹
    if arm > 0.72:
        color = lerp3(color, (255, 246, 214), 0.34 * (arm - 0.72) / 0.28)
    color = (color[0] * mod, color[1] * mod, color[2] * mod)
    # 中心高热核
    core = smoothstep(0.24, 0.02, t)
    if core > 0.0:
        color = lerp3(color, (255, 250, 232), 0.88 * core)
    return color


def rim_color(r, theta):
    """门框边环：深棕金属，一侧高光，内侧一圈橙色热光。"""
    t2 = (r - R_VORTEX) / (R_RIM_OUT - R_VORTEX)
    light = 0.32 + 0.68 * max(0.0, math.cos(theta - 2.35)) ** 2
    color = lerp3((44, 27, 12), (132, 92, 44), light)
    # 内侧热光唇：与门面衔接
    lip = 1.0 - smoothstep(0.0, RIM_LIP, t2)
    color = lerp3(color, (255, 168, 58), 0.88 * lip)
    # 外沿压暗，形成硬轮廓
    outer = smoothstep(0.78, 1.0, t2)
    color = lerp3(color, (24, 14, 6), 0.88 * outer)
    return color


def main():
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for y in range(SIZE):
        for x in range(SIZE):
            dx = (x - CENTER) / HALF
            dy = (y - CENTER) / HALF
            r = math.hypot(dx, dy)
            if r >= R_RIM_OUT:
                continue
            alpha = 1.0 - smoothstep(R_RIM_OUT - EDGE_FEATHER, R_RIM_OUT, r)
            if alpha <= 0.0:
                continue
            theta = math.atan2(dy, dx)
            if r >= R_VORTEX:
                color = rim_color(r, theta)
            else:
                t = r / R_VORTEX
                color = vortex_color(r, theta, t)
                # 轻微像素噪声
                n = hash_noise(x, y) * 5.0
                color = (color[0] + n, color[1] + n * 0.8, color[2] + n * 0.6)
            r8 = int(max(0, min(255, round(color[0]))))
            g8 = int(max(0, min(255, round(color[1]))))
            b8 = int(max(0, min(255, round(color[2]))))
            px[x, y] = (r8, g8, b8, int(round(alpha * 255)))

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img.save(OUT)
    print("saved", OUT, img.size)


if __name__ == "__main__":
    main()
