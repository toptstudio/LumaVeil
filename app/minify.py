#!/usr/bin/env python3
import argparse
import re
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

OPS=("...",">>>=","<<=",">>=",">>>","==","!=","<=",">=","&&","||","++","--","+=","-=","*=","/=","%=","&=","|=","^=","->","::","<<",">>")
OP_PREFIXES={op[:n] for op in OPS for n in range(2,len(op)+1)}
NUMBER=re.compile(r"(?:0[xX][0-9a-fA-F_]+[lL]?|0[bB][01_]+[lL]?|(?:[0-9][0-9_]*(?:\.[0-9_]*)?|\.[0-9][0-9_]*)(?:[eE][+-]?[0-9_]+)?[fFdDlL]?)")
RESOURCE_REF=re.compile(r"[@?]\+?(?:(?P<pkg>[A-Za-z0-9_.]+):)?(?P<type>[A-Za-z_][A-Za-z0-9_]*)/(?P<name>[A-Za-z_][A-Za-z0-9_.]*)")
JAVA_RESOURCE_REF=re.compile(r"\bR\.(?P<type>[A-Za-z_]\w*)\.(?P<name>[A-Za-z_]\w*)\b")
RENAMES={
"MainActivity.java":{
"NOTIFICATION_PERMISSION_REQUEST":"a0",
"hexInput":"a1","opacitySeekBar":"a2","opacityValue":"a3","statusTitle":"a4",
"statusDetail":"a5","filterActionButton":"a6","permissionCard":"a7",
"suppressControlEvents":"a8","pendingFilterHex":"a9","stateReceiverRegistered":"aa",
"serviceStateReceiver":"ab","hasOverlayPermission":"b0","registerStateReceiver":"b1",
"unregisterStateReceiver":"b2","reconcileStateOnResume":"b3","refreshUiFromSettings":"b4",
"buildScreen":"b5","loadControls":"b6","toggleFilter":"b7","applyFilter":"b8",
"startFilter":"b9","stopFilter":"ba","refreshRunningService":"bb",
"startOverlayService":"bc","openOverlayPermissionSettings":"bd",
"applyValidHexInput":"be","saveSelectedColor":"bf","tintSeekBar":"bg",
"refreshStatus":"bh","isHexDigit":"bi","prepareWindow":"bj","apply":"bk","BG":"c0","S":"c1","SR":"c2","B":"c3","PT":"c4","ST":"c5","A":"c6","AT":"c7","AB":"c8","card":"l0","label":"l1","actionButton":"l2","divider":"l3","rounded":"l4","space":"l5","spaceHorizontal":"l6","dp":"l7"
},
"FilterSettings.java":{
"FILE":"a0","LIMIT":"a1","settingsFile":"a2","defaults":"a3","isHexDigit":"a4"
},
"OverlayService.java":{
"NOTIFICATION_ID":"a0","windowManager":"a1","appOpsManager":"a2","filterView":"a3",
"receiverRegistered":"a4","appOpsWatcherRegistered":"a5","serviceDestroyed":"a6",
"mainHandler":"a7","configurationReceiver":"a8","overlayPermissionListener":"a9",
"startAsForeground":"b0","syncOverlayPermission":"b1","handleOverlayPermissionChanged":"b2",
"refreshWindows":"b3","showOrUpdateFilter":"b4","stopAfterFailure":"b5",
"publishState":"b6","removeFilterWindow":"b7"
},
"OverlayCompat.java":{"Api23":"a0"}
}

def java_tokens(s):
 out=[];i=0
 while i<len(s):
  c=s[i]
  if c.isspace():i+=1;continue
  if s.startswith("//",i):
   i+=2
   while i<len(s) and s[i] not in "\r\n":i+=1
   continue
  if s.startswith("/*",i):
   j=s.find("*/",i+2)
   if j<0:raise ValueError("Unclosed Java block comment")
   i=j+2;continue
  if s.startswith('"""',i):
   j=s.find('"""',i+3)
   if j<0:raise ValueError("Unclosed Java text block")
   out.append((s[i:j+3],"literal"));i=j+3;continue
  if c in "\"'":
   q=c;j=i+1
   while j<len(s):
    x=s[j];j+=1
    if x=="\\" and j<len(s):j+=1
    elif x==q:break
   out.append((s[i:j],"literal"));i=j;continue
  if c.isalpha() or c in "_$":
   j=i+1
   while j<len(s) and (s[j].isalnum() or s[j] in "_$"):j+=1
   out.append((s[i:j],"word"));i=j;continue
  if c.isdigit() or (c=="." and i+1<len(s) and s[i+1].isdigit()):
   m=NUMBER.match(s,i)
   if m:out.append((m.group(0),"number"));i=m.end();continue
  op=next((x for x in OPS if s.startswith(x,i)),None)
  if op:out.append((op,"operator"));i+=len(op)
  else:out.append((c,"punctuation"));i+=1
 return out

def render_java(tokens):
 out=[];prev=None
 for token,kind in tokens:
  if prev:
   old,old_kind=prev;edge=old[-1]+token[0]
   if (old_kind in ("word","number") and kind in ("word","number")) or (old_kind=="number" and token.startswith(".")) or (old=="." and kind=="number") or edge in OP_PREFIXES or edge in ("//","/*"):
    out.append(" ")
  out.append(token);prev=(token,kind)
 return "".join(out)

def minify_java(path,onclick_names):
 source=path.read_text(encoding="utf-8");tokens=java_tokens(source)
 import_ranges=[];skip=set()
 for i,(token,kind) in enumerate(tokens):
  if token!="import" or kind!="word" or i in skip:continue
  j=i+1
  if j<len(tokens) and tokens[j][0]=="static":j+=1
  last=None;wildcard=False
  while j<len(tokens) and tokens[j][0]!=";":
   if tokens[j][0]=="*":wildcard=True
   if tokens[j][1]=="word":last=tokens[j][0]
   j+=1
  if j<len(tokens):
   import_ranges.append((i,j,last,wildcard))
   skip.update(range(i,j+1))
 counts=defaultdict(int)
 for i,(token,kind) in enumerate(tokens):
  if i not in skip and kind=="word":counts[token]+=1
 unused_ranges=[]
 for start,end,last,wildcard in import_ranges:
  if not wildcard and last and counts[last]==0:unused_ranges.append((start,end))
 if unused_ranges:
  remove={i for start,end in unused_ranges for i in range(start,end+1)}
  tokens=[item for i,item in enumerate(tokens) if i not in remove]
 rename=dict(RENAMES.get(path.name,{}))
 if re.search(r"\b(?:getDeclaredMethod|getDeclaredField|getMethod|getField|forName)\s*\(",source):rename.clear()
 for handler in onclick_names:
  for old,new in list(rename.items()):
   if old==handler or new==handler:rename.pop(old,None)
 identifiers={t for t,k in tokens if k=="word"}
 conflicts={new for old,new in rename.items() if new in identifiers and new not in rename}
 for old,new in list(rename.items()):
  if new in conflicts:rename.pop(old,None)
 tokens=[(rename.get(t,t) if k=="word" else t,k) for t,k in tokens]
 output=render_java(tokens);path.write_text(output,encoding="utf-8")
 return len(source.encode()),len(output.encode()),len(unused_ranges),len(rename)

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
 java=sorted((root/"src").rglob("*.java"));xml=[root/"AndroidManifest.xml"]+sorted((root/"res").rglob("*.xml"))
 handlers=set()
 for path in xml:handlers.update(re.findall(r"android:onClick\s*=\s*['\"]([A-Za-z_$][\w$]*)['\"]",path.read_text(encoding="utf-8")))
 before=after=imports=renamed=0
 for path in java:
  a,b,c,d=minify_java(path,handlers);before+=a;after+=b;imports+=c;renamed+=d
 for path in xml:minify_xml(path)
 unused=shrink_resources(root,java)
 print(f"Java: {before} -> {after} bytes; {imports} unused imports removed; {renamed} private identifiers shortened.")
 print(f"XML minified: {len(xml)} files.")
 print(f"Unused resources removed: {len(unused)}"+(f" ({', '.join(unused)})" if unused else " (none)."))

if __name__=="__main__":main()
