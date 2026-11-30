import math, os, random
from PIL import Image, ImageDraw
S=64
img=Image.new("RGBA",(S,S),(0,0,0,0))
d=ImageDraw.Draw(img)
# 亮红棕渐变底：更像草莓果肉
for y in range(S):
    t=y/S
    r=int(214-52*t); g=int(70-24*t); b=int(64-22*t)
    d.line([(0,y),(S,y)],fill=(r,g,b,255))
random.seed(67)
# 草莓籽：浅黄点，带高光
for i in range(160):
    x=random.randrange(1,S-1); y=random.randrange(1,S-1)
    d.point((x,y),fill=(255,236,170,255))
    if random.random()<0.45 and x+1<S:
        d.point((x+1,y),fill=(255,214,132,255))
# 旋涡暗纹（四臂）
for k in range(4):
    for a in range(0,360,2):
        ang=math.radians(a+k*90)
        rr=(S*0.10)+(S*0.38)*(a/360.0)
        x=int(S/2+math.cos(ang)*rr); y=int(S/2+math.sin(ang)*rr)
        if 1<=x<S-1 and 1<=y<S-1:
            px=img.getpixel((x,y))
            d.point((x,y),fill=(max(0,px[0]-46),max(0,px[1]-20),max(0,px[2]-18),255))
# 中心高光
d.ellipse([S//2-5,S//2-5,S//2+5,S//2+5],fill=(238,120,104,255))
d.ellipse([S//2-3,S//2-3,S//2+3,S//2+3],fill=(252,158,138,255))
out="shared/resources/assets/restaurant67/textures/entity/strawberry_tower.png"
os.makedirs(os.path.dirname(out),exist_ok=True)
img.save(out)
print("saved",out,img.size)
