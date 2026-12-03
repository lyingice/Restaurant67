import json, pathlib
root = pathlib.Path("shared/resources/data/restaurant67/advancements")
root.mkdir(parents=True, exist_ok=True)

def adv(name, parent, icon, title, desc, trigger="impossible", items=None, frame="task", bg=None):
    d = {
        "display": {
            "icon": {"item": icon},
            "title": {"translate": f"advancements.restaurant67.{name}.title"},
            "description": {"translate": f"advancements.restaurant67.{name}.description"},
            "frame": frame,
            "show_toast": True,
            "announce_to_chat": True,
        },
        "criteria": {},
    }
    if bg:
        d["display"]["background"] = bg
    if parent:
        d["parent"] = f"restaurant67:{parent}"
    if trigger == "impossible":
        d["criteria"]["manual"] = {"trigger": "minecraft:impossible"}
    else:
        d["criteria"]["has_item"] = {
            "trigger": "minecraft:inventory_changed",
            "conditions": {"items": [{"items": items}]},
        }
    (root / f"{name}.json").write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

# 根：拿到任意一件领域道具
adv("root", None, "restaurant67:business_license_67",
    "67餐厅", "右键领域道具展开领域。坐下、吃饭，或者直接被配掉。",
    trigger="inventory",
    items=["restaurant67:business_license_67", "restaurant67:station_talisman",
           "restaurant67:draft_stone_nut", "restaurant67:sorcery_spell",
           "restaurant67:tyranny_talisman"],
    frame="task", bg="minecraft:textures/block/oak_planks.png")

# 67餐厅
adv("license", "root", "restaurant67:business_license_67",
    "营业执照", "拿到 67营业执照。右键展开「67餐厅」领域，蹲下右键是开放式。",
    trigger="inventory", items=["restaurant67:business_license_67"])
adv("domain_67", "license", "restaurant67:business_license_67",
    "都给我坐下", "成功展开一次 67餐厅领域。领域内的人会被拉上桌，15 秒吃不上饭就会被配。",
    frame="goal")

# 饥饿站台
adv("station", "root", "restaurant67:station_talisman",
    "入场券", "拿到饥饿站台门票。右键使用，附近 48 格内的玩家和实体都会被拉进站台。",
    trigger="inventory", items=["restaurant67:station_talisman"])
adv("station_arrive", "station", "restaurant67:station_talisman",
    "上层先吃", "被拉进饥饿站台。平台每层都会下降，抢不到饭就会饿死。",
    frame="goal")
adv("station_summon", "station_arrive", "restaurant67:station_strawberry_tower",
    "召唤蟒塔", "蹲下 + 右键平台，把空盘子变成黄金巨蟒和草莓塔。",
    frame="goal")

# 无限手套
adv("gauntlet", "root", "restaurant67:draft_stone_nut",
    "无限手套", "拿到无限手套。每次发动前都要通过「灭建国」人脸识别。",
    trigger="inventory", items=["restaurant67:draft_stone_nut"])
adv("zhapi_domain", "gauntlet", "restaurant67:draft_stone_nut",
    "扎啤石螺母", "展开扎啤石螺母领域。领域内每 2 秒对每个目标掷一次 30% 抹除。",
    frame="goal")

# 奇异法术
adv("sorcery", "root", "restaurant67:sorcery_spell",
    "奇异法术", "拿到奇异法术。右键对视野内的目标加速消化，蹲下右键打开法术面板。",
    trigger="inventory", items=["restaurant67:sorcery_spell"])
adv("sorcery_domain", "sorcery", "restaurant67:sorcery_spell",
    "消化领域", "展开奇异法术领域。每 5 秒对球内目标施加反胃与饥饿。",
    frame="goal")

# 蚁人出战
adv("antman", "root", "restaurant67:tyranny_talisman",
    "蚁人出击", "拿到蚁人出击。右键变成蚁人，没有持续时间限制。",
    trigger="inventory", items=["restaurant67:tyranny_talisman"])
adv("intestine", "antman", "restaurant67:tyranny_talisman",
    "奇怪的蚁人去哪了", "站到目标背后 2 格内右键，钻进他的肠道。之后可以切到他的视角。",
    frame="goal")

# 防御
adv("simple_domain", "root", "restaurant67:simple_domain_talisman",
    "简易领域", "拿到简易领域。激活后圆内可以完全中和术式必中，但在别人领域里会快速流失。",
    trigger="inventory", items=["restaurant67:simple_domain_talisman"])
adv("blossom", "simple_domain", "restaurant67:falling_blossom_charm",
    "落花之情", "拿到落花之情。它不是免疫，是按 65% 概率弹开必中，每次弹开消耗 8 秒。",
    trigger="inventory", items=["restaurant67:falling_blossom_charm"])

print("generated", len(list(root.glob("*.json"))), "advancements")
