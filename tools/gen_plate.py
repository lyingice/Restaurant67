from PIL import Image, ImageDraw
S=64
img=Image.new("RGBA",(S,S),(245,245,240,255))
d=ImageDraw.Draw(img)
# 顶面区 (16,0)-(24,8)：画白瓷盘的中心凹陷
d.ellipse([17,1,23,7], fill=(232,232,226,255))
d.ellipse([18,2,22,6], fill=(240,240,234,255))
# 底面区 (8,0)-(16,8)：略暗
d.rectangle([8,0,15,7], fill=(232,232,226,255))
# 侧面行 v=1..1：一条浅灰高光/阴影分隔
d.rectangle([0,1,63,1], fill=(226,226,220,255))
d.rectangle([0,2,63,2], fill=(250,250,246,255))
# 四边描边（盘沿）
d.rectangle([15,0,16,7], fill=(214,214,208,255))
d.rectangle([23,0,24,7], fill=(214,214,208,255))
img.save("shared/resources/assets/restaurant67/textures/entity/plate.png")
print("ok")
