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

def namespaces(source):
 for prefix,uri in re.findall(r"\bxmlns(?::([A-Za-z_][\w.-]*))?\s*=\s*['\"]([^'\"]+)['\"]",source):
  ET.register_namespace(prefix or "",uri)

def trim_xml_formatting(root):
 text_tags={"string","string-array","plurals","array"}
 parents={child:parent for parent in root.iter() for child in parent}
 for node in root.iter():
  tag=node.tag.rsplit("}",1)[-1]
  parent=parents.get(node)
  parent_tag=parent.tag.rsplit("}",1)[-1] if parent is not None else ""
  preserve=tag in text_tags or parent_tag in text_tags
  ancestor=node
  while ancestor is not None and not preserve:
   if ancestor.attrib.get("{http://www.w3.org/XML/1998/namespace}space")=="preserve":preserve=True
   ancestor=parents.get(ancestor)
  if node.text is not None and not node.text.strip() and not preserve:node.text=None
  if node.tail is not None and not node.tail.strip() and parent_tag not in text_tags and not preserve:node.tail=None

def minify_xml(path):
 source=path.read_text(encoding="utf-8");namespaces(source)
 parser=ET.XMLParser(target=ET.TreeBuilder(insert_comments=False))
 root=ET.fromstring(source,parser=parser)
 trim_xml_formatting(root)
 data=ET.tostring(root,encoding="utf-8",xml_declaration=True,short_empty_elements=True)
 path.write_bytes(data)
 return len(source.encode()),len(data)

def key_for_value(node):
 tag=node.tag.rsplit("}",1)[-1]
 if tag=="public":return None
 typ=node.attrib.get("type") if tag=="item" else tag
 name=node.attrib.get("name")
 return f"{typ}/{name}" if typ and name else None

def refs(text,package):
 found=set()
 for m in RESOURCE_REF.finditer(text):
  pkg=m.group("pkg")
  if pkg and pkg!=package:continue
  found.add(f"{m.group('type')}/{m.group('name')}")
 for m in JAVA_RESOURCE_REF.finditer(text):
  found.add(f"{m.group('type')}/{m.group('name')}")
 return found

def shrink_resources(root,java_files):
 res=root/"res";manifest=root/"AndroidManifest.xml"
 pkg_match=re.search(r"\bpackage\s*=\s*['\"]([^'\"]+)['\"]",manifest.read_text(encoding="utf-8"))
 package=pkg_match.group(1) if pkg_match else ""
 inventory=defaultdict(list);edges=defaultdict(set);values=set()
 for path in sorted(p for p in res.rglob("*") if p.is_file()):
  folder=path.relative_to(res).parts[0].split("-",1)[0]
  if folder=="values":
   values.add(path);xml=ET.parse(path).getroot()
   for child in list(xml):
    key=key_for_value(child)
    if key:
     inventory[key].append((path,True))
     edges[key].update(refs(ET.tostring(child,encoding="unicode"),package))
  else:
   key=f"{folder}/{path.stem}";inventory[key].append((path,False))
   if path.suffix.lower()==".xml":edges[key].update(refs(path.read_text(encoding="utf-8"),package))
 roots=refs(manifest.read_text(encoding="utf-8"),package);sources=[]
 for path in java_files:
  s=path.read_text(encoding="utf-8");sources.append(s);roots.update(refs(s,package))
  for m in re.finditer(r"\bR\.styleable\.([A-Za-z_]\w*)",s):
   symbol=m.group(1)
   for key in inventory:
    if key.startswith("styleable/") and symbol.startswith(key.split("/",1)[1]):roots.add(key)
 if any(re.search(r"\bgetIdentifier\s*\(",s) for s in sources):roots.update(inventory)
 live=set();pending=[x for x in roots if x in inventory]
 while pending:
  key=pending.pop()
  if key in live:continue
  live.add(key)
  pending.extend(x for x in edges.get(key,()) if x in inventory and x not in live)
 unused=set(inventory)-live
 removed_files=set()
 for key in unused:
  for path,is_value in inventory[key]:
   if not is_value and path.exists():path.unlink();removed_files.add(path)
 for path in sorted(values):
  if not path.exists():continue
  xml=ET.parse(path).getroot();changed=False
  for child in list(xml):
   if key_for_value(child) in unused:xml.remove(child);changed=True
  if changed:
   if not list(xml):path.unlink();removed_files.add(path)
   else:
    trim_xml_formatting(xml)
    path.write_bytes(ET.tostring(xml,encoding="utf-8",xml_declaration=True,short_empty_elements=True))
 return sorted(unused)

def main():
 p=argparse.ArgumentParser();p.add_argument("--app-root",required=True,type=Path);root=p.parse_args().app_root.resolve()
 java=sorted((root/"src").rglob("*.java"))
 xml=[root/"AndroidManifest.xml"]+sorted((root/"res").rglob("*.xml"))
 for path in xml:minify_xml(path)
 unused=shrink_resources(root,java)
 print(f"Java source files scanned and preserved: {len(java)}.")
 print(f"XML minified: {len(xml)} files.")
 print(f"Unused resources removed: {len(unused)}"+(f" ({', '.join(unused)})" if unused else " (none)."))

if __name__=="__main__":main()
