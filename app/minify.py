#!/usr/bin/env python3
import argparse
import re
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

RESOURCE_REF = re.compile(
    r"[@?]\+?(?:(?P<pkg>[A-Za-z0-9_.]+):)?"
    r"(?P<type>[A-Za-z_][A-Za-z0-9_]*)/(?P<name>[A-Za-z_][A-Za-z0-9_.]*)"
)
JAVA_RESOURCE_REF = re.compile(
    r"\bR\.(?P<type>[A-Za-z_]\w*)\.(?P<name>[A-Za-z_]\w*)\b"
)
STYLEABLE_REF = re.compile(r"\bR\.styleable\.([A-Za-z_]\w*)\b")
DYNAMIC_RESOURCE_REF = re.compile(r"\bgetIdentifier\s*\(")
XML_SPACE = "{http://www.w3.org/XML/1998/namespace}space"


def namespaces(source):
    for prefix, uri in re.findall(
        r"\bxmlns(?::([A-Za-z_][\w.-]*))?\s*=\s*['\"]([^'\"]+)['\"]",
        source,
    ):
        ET.register_namespace(prefix or "", uri)


def trim_xml_formatting(root):
    text_tags = {"string", "string-array", "plurals", "array"}
    parents = {child: parent for parent in root.iter() for child in parent}

    for node in root.iter():
        tag = node.tag.rsplit("}", 1)[-1]
        parent = parents.get(node)
        parent_tag = parent.tag.rsplit("}", 1)[-1] if parent is not None else ""
        preserve = tag in text_tags or parent_tag in text_tags

        ancestor = node
        while ancestor is not None and not preserve:
            if ancestor.attrib.get(XML_SPACE) == "preserve":
                preserve = True
            ancestor = parents.get(ancestor)

        if node.text is not None and not node.text.strip() and not preserve:
            node.text = None
        if (
            node.tail is not None
            and not node.tail.strip()
            and parent_tag not in text_tags
            and not preserve
        ):
            node.tail = None


def minify_xml(path):
    source = path.read_text(encoding="utf-8")
    namespaces(source)
    parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=False))
    root = ET.fromstring(source, parser=parser)
    trim_xml_formatting(root)
    data = ET.tostring(
        root,
        encoding="utf-8",
        xml_declaration=True,
        short_empty_elements=True,
    )
    path.write_bytes(data)
    return len(source.encode("utf-8")), len(data)


def key_for_value(node):
    tag = node.tag.rsplit("}", 1)[-1]
    if tag == "public":
        return None
    name = node.attrib.get("name")
    if not name:
        return None
    if tag == "declare-styleable":
        return f"styleable/{name}"
    resource_type = node.attrib.get("type") if tag == "item" else tag
    return f"{resource_type}/{name}" if resource_type else None


def refs(text, package):
    found = set()
    for match in RESOURCE_REF.finditer(text):
        resource_package = match.group("pkg")
        if resource_package and resource_package != package:
            continue
        found.add(f"{match.group('type')}/{match.group('name')}")

    for match in JAVA_RESOURCE_REF.finditer(text):
        found.add(f"{match.group('type')}/{match.group('name')}")
    return found


def shrink_resources(root, java_files):
    res_dir = root / "res"
    manifest = root / "AndroidManifest.xml"
    package_match = re.search(
        r"\bpackage\s*=\s*['\"]([^'\"]+)['\"]",
        manifest.read_text(encoding="utf-8"),
    )
    package = package_match.group(1) if package_match else ""

    inventory = defaultdict(list)
    edges = defaultdict(set)
    styleable_owners = defaultdict(set)
    value_files = set()

    for path in sorted(path for path in res_dir.rglob("*") if path.is_file()):
        folder = path.relative_to(res_dir).parts[0].split("-", 1)[0]
        if folder == "values":
            value_files.add(path)
            xml_root = ET.parse(path).getroot()
            for child in list(xml_root):
                key = key_for_value(child)
                if not key:
                    continue

                inventory[key].append((path, True))
                edges[key].update(refs(ET.tostring(child, encoding="unicode"), package))

                if key.startswith("styleable/"):
                    for attribute in list(child):
                        if attribute.tag.rsplit("}", 1)[-1] != "attr":
                            continue
                        attribute_name = attribute.attrib.get("name", "")
                        if attribute_name and not attribute_name.startswith("android:"):
                            styleable_owners[f"attr/{attribute_name}"].add(key)
        else:
            key = f"{folder}/{path.stem}"
            inventory[key].append((path, False))
            if path.suffix.lower() == ".xml":
                edges[key].update(refs(path.read_text(encoding="utf-8"), package))

    roots = refs(manifest.read_text(encoding="utf-8"), package)
    sources = []
    for path in java_files:
        source = path.read_text(encoding="utf-8")
        sources.append(source)
        roots.update(refs(source, package))
        for match in STYLEABLE_REF.finditer(source):
            symbol = match.group(1)
            for key in inventory:
                if not key.startswith("styleable/"):
                    continue
                styleable_name = key.split("/", 1)[1]
                if symbol == styleable_name or symbol.startswith(styleable_name + "_"):
                    roots.add(key)

    # A referenced custom attr also requires its enclosing declare-styleable.
    for resource in tuple(roots):
        roots.update(styleable_owners.get(resource, ()))

    # Reflection-based resource names cannot be proven statically; retain everything.
    if any(DYNAMIC_RESOURCE_REF.search(source) for source in sources):
        roots.update(inventory)

    live = set()
    pending = [resource for resource in roots if resource in inventory]
    while pending:
        key = pending.pop()
        if key in live:
            continue
        live.add(key)
        for resource in edges.get(key, ()):
            if resource in inventory and resource not in live:
                pending.append(resource)
            pending.extend(styleable_owners.get(resource, ()))

    unused = set(inventory) - live
    for key in unused:
        for path, is_value in inventory[key]:
            if not is_value and path.exists():
                path.unlink()

    for path in sorted(value_files):
        if not path.exists():
            continue
        xml_root = ET.parse(path).getroot()
        changed = False
        for child in list(xml_root):
            if key_for_value(child) in unused:
                xml_root.remove(child)
                changed = True

        if not changed:
            continue
        if not list(xml_root):
            path.unlink()
        else:
            trim_xml_formatting(xml_root)
            path.write_bytes(
                ET.tostring(
                    xml_root,
                    encoding="utf-8",
                    xml_declaration=True,
                    short_empty_elements=True,
                )
            )

    return sorted(unused)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--app-root", required=True, type=Path)
    root = parser.parse_args().app_root.resolve()

    java_files = sorted((root / "src").rglob("*.java"))
    xml_files = [root / "AndroidManifest.xml"] + sorted((root / "res").rglob("*.xml"))
    for path in xml_files:
        minify_xml(path)

    unused = shrink_resources(root, java_files)
    print(f"Java source files scanned and preserved: {len(java_files)}.")
    print(f"XML minified: {len(xml_files)} files.")
    description = f" ({', '.join(unused)})" if unused else " (none)."
    print(f"Unused resources removed: {len(unused)}{description}")


if __name__ == "__main__":
    main()
