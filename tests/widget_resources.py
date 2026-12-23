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
assert len(providers) == len(set(layouts)) == 30
for item in providers:
    name = item.get(android + "name").split("$")[1]
    assert "class " + name + " extends ClockWidgets" in source
    key = name.lower()
    assert key in layouts
    path = item.find("meta-data").get(android + "resource").replace("@", "")
    config = ET.parse(root / "res" / (path + ".xml")).getroot()
    assert config.get(android + "initialLayout") == "@layout/widget_" + key
    preview = config.get(android + "previewImage")
    assert preview == "@drawable/preview_" + key
    png = root / "res/drawable-nodpi" / ("preview_" + key + ".png")
    assert png.read_bytes().startswith(b"\x89PNG\r\n\x1a\n")
    sample = config.get(android + "previewLayout")
    assert sample == "@layout/sample_" + key
    image = ET.parse(root / "res" / (sample[1:] + ".xml")).getroot()
    assert image.tag == "ImageView" and image.get(android + "src") == preview
    assert "R.layout.sample_" + key in source
    assert set(config.get(android + "resizeMode").split("|")) == {"horizontal", "vertical"}
    for dimension in ("Width", "Height"):
        minimum = int(config.get(android + "minResize" + dimension).rstrip("dp"))
        assert 0 < minimum <= int(config.get(android + "min" + dimension).rstrip("dp"))
    layout = ET.parse(root / "res/layout" / ("widget_" + key + ".xml")).getroot()
    assert layout.get(android + "id") == "@+id/widget_clock"
    clocks = list(layout.iter("TextClock"))
    assert clocks or layout.find(".//AnalogClock") is not None or layout.find(".//Chronometer") is not None
    if key == "atlas":
        assert len(clocks) == 4
        assert all(android + "timeZone" not in clock.attrib for clock in clocks)
    elif key in layouts[18:]:
        for clock in clocks:
            assert clock.get(android + "id"), key
    else:
        for index, clock in enumerate(clocks):
            assert clock.get(android + "id") == "@+id/size_" + str(index)
print("30 widget providers, layouts, previews and resize declarations checked.")
