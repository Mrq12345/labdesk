"""Verify package layer dependencies and XML mapper bindings."""
from pathlib import Path
import re
from xml.etree import ElementTree

root = Path(__file__).resolve().parents[1]
src = root / "src/main/java/dev/labdesk"
xml = root / "src/main/resources/mapper"
controllers = sorted((src / "controller").glob("*.java"))
mappings = sorted(xml.glob("*.xml"))
assert controllers and mappings
for path in controllers:
    text = path.read_text(encoding="utf-8")
    assert not re.search(r"import dev\.labdesk\.(mapper|integration|service\.impl)\.", text), path
    assert "@Transactional" not in text, path
for path in mappings:
    tree = ElementTree.parse(path).getroot()
    assert tree.attrib["namespace"] == f"dev.labdesk.mapper.{path.stem}"
    interface = (src / "mapper" / f"{path.stem}.java").read_text(encoding="utf-8")
    for element in tree:
        if element.tag in {"select", "insert", "update", "delete"}:
            assert re.search(rf"\b{element.attrib['id']}\(", interface)
print(f"PASS controller layering ({len(controllers)}) and MyBatis XML bindings ({len(mappings)})")
