import json, pathlib
p = pathlib.Path("shared/resources/data/restaurant67/advancements/station_summon.json")
d = json.loads(p.read_text(encoding="utf-8"))
old = d["display"]["icon"]["item"]
d["display"]["icon"]["item"] = "restaurant67:station_talisman"
p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print("icon", old, "->", d["display"]["icon"]["item"])
