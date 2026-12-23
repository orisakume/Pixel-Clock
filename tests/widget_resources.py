"""Run with Python 3 from the project root. No device required."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path("app/src/main")
android = "{http://schemas.android.com/apk/res/android}"
manifest = ET.parse(root / "AndroidManifest.xml")
providers = [
    item for item in manifest.iter("receiver")
    if "ClockWidgets$" in item.get(android + "name")
]
source = (root / "java/com/tempclock/app/ClockWidgets.java").read_text(encoding="utf-8")
layouts = re.findall(r"R.layout.widget_(\w+)", source)
assert len(providers) == len(set(layouts)) == 18
for item in providers:
    name = item.get(android + "name").split("$")[1]
    assert "class " + name + " extends ClockWidgets" in source
    key = name.lower()
    assert key in layouts
    path = item.find("meta-data").get(android + "resource").replace("@", "")
    config = ET.parse(root / "res" / (path + ".xml")).getroot()
    assert config.get(android + "initialLayout") == "@layout/widget_" + key
    assert set(config.get(android + "resizeMode").split("|")) == {"horizontal", "vertical"}
    for dimension in ("Width", "Height"):
        minimum = int(config.get(android + "minResize" + dimension).rstrip("dp"))
        assert 0 < minimum <= int(config.get(android + "min" + dimension).rstrip("dp"))
    layout = ET.parse(root / "res/layout" / ("widget_" + key + ".xml")).getroot()
    assert layout.get(android + "id") == "@+id/widget_clock"
    clocks = list(layout.iter("TextClock"))
    assert clocks or layout.find(".//AnalogClock") is not None
    if key == "atlas":
        assert len(clocks) == 4
        assert all(android + "timeZone" not in clock.attrib for clock in clocks)
    else:
        for index, clock in enumerate(clocks):
            assert clock.get(android + "id") == "@+id/size_" + str(index)
print("18 widget providers, layouts and resize declarations checked.")
