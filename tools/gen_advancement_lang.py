import json, pathlib
zh = {
 "root": ("67餐厅", "右键领域道具展开领域。坐下、吃饭，或者直接被配掉。"),
 "license": ("营业执照", "拿到 67营业执照。右键展开「67餐厅」领域，蹲下右键是开放式。"),
 "domain_67": ("都给我坐下", "成功展开一次 67餐厅领域。领域内的人会被拉上桌，15 秒吃不上饭就会被配。"),
 "station": ("入场券", "拿到饥饿站台门票。右键使用，附近 48 格内的玩家和实体都会被拉进站台。"),
 "station_arrive": ("上层先吃", "被拉进饥饿站台。平台每层都会下降，抢不到饭就会饿死。"),
 "station_summon": ("召唤蟒塔", "蹲下 + 右键平台，把空盘子变成黄金巨蟒和草莓塔。"),
 "gauntlet": ("无限手套", "拿到无限手套。每次发动前都要通过「灭建国」人脸识别。"),
 "zhapi_domain": ("扎啤石螺母", "展开扎啤石螺母领域。领域内每 2 秒对每个目标掷一次 30% 抹除。"),
 "sorcery": ("奇异法术", "拿到奇异法术。右键对视野内目标加速消化，蹲下右键打开法术面板。"),
 "sorcery_domain": ("消化领域", "展开奇异法术领域。每 5 秒对球内目标施加反胃与饥饿。"),
 "antman": ("蚁人出击", "拿到蚁人出击。右键变成蚁人，没有持续时间限制。"),
 "intestine": ("奇怪的蚁人去哪了", "站到目标背后 2 格内右键，钻进他的肠道。之后可以切到他的视角。"),
 "simple_domain": ("简易领域", "拿到简易领域。激活后圆内完全中和术式必中，但在别人领域里会快速流失。"),
 "blossom": ("落花之情", "拿到落花之情。它不是免疫，是按 65% 概率弹开必中，每次弹开消耗 8 秒。"),
}
en = {
 "root": ("67 Restaurant", "Right-click a domain item to expand a domain. Sit down, eat, or get dealt with."),
 "license": ("Business License", "Obtained the 67 business license. Right-click to expand the 67 Restaurant domain; sneak for the open form."),
 "domain_67": ("Everybody Sit Down", "Successfully expanded the 67 Restaurant domain once. Anyone inside gets seated; skip a meal for 15s and you are done for."),
 "station": ("Ticket", "Obtained the Hunger Station ticket. Right-click to pull every player and entity within 48 blocks into the station."),
 "station_arrive": ("Top Floor Eats First", "Pulled into the Hunger Station. The platform drops floor by floor; those who cannot grab food starve."),
 "station_summon": ("Summon the Towers", "Sneak + right-click the platform to turn empty plates into golden pythons and strawberry towers."),
 "gauntlet": ("Infinity Gauntlet", "Obtained the Infinity Gauntlet. Every activation must pass Mie-Jianguo face recognition."),
 "zhapi_domain": ("Zhapi Stone Nut", "Expanded the Zhapi Stone Nut domain. Every 2s each target inside rolls a 30% erase."),
 "sorcery": ("Bizarre Spell", "Obtained Bizarre Spell. Right-click to accelerate digestion of what you see; sneak + right-click for the spell panel."),
 "sorcery_domain": ("Digestion Domain", "Expanded the Bizarre Spell domain. Applies nausea and hunger to targets inside every 5s."),
 "antman": ("Ant-Man Deploy", "Obtained Ant-Man Deploy. Right-click to become Ant-Man; there is no duration limit."),
 "intestine": ("Where Did the Weird Ant Go", "Stand behind a target within 2 blocks and right-click to crawl into their gut. You can then ride their view."),
 "simple_domain": ("Simple Domain", "Obtained Simple Domain. Inside its circle sure-hits are fully neutralized, but it drains fast inside another domain."),
 "blossom": ("Falling Blossom", "Obtained Falling Blossom. It is not immunity: 65% chance to deflect a sure-hit, each deflection costs 8s."),
}
def merge(path, table):
    p = pathlib.Path(path)
    data = json.loads(p.read_text(encoding="utf-8"))
    for k, (t, d) in table.items():
        data[f"advancements.restaurant67.{k}.title"] = t
        data[f"advancements.restaurant67.{k}.description"] = d
    p.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return len(data)
a = merge("shared/resources/assets/restaurant67/lang/zh_cn.json", zh)
b = merge("shared/resources/assets/restaurant67/lang/en_us.json", en)
print("zh keys", a, "en keys", b)
