import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("luma_minify", ROOT / "minify.py")
MINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MINIFIER)


class JavaMinifierTests(unittest.TestCase):
    def test_tokenizer_preserves_literals_and_removes_comments(self):
        source = 'class A { String url = "https://example.test/a//b"; /* hidden */ int n = 1 + 2; // tail\n }'
        tokens = MINIFIER.java_tokens(source)
        rendered = MINIFIER.render_java(tokens)
        self.assertIn('"https://example.test/a//b"', rendered)
        self.assertIn("1+2", rendered)
        self.assertNotIn("hidden", rendered)
        self.assertNotIn("tail", rendered)

    def test_minifier_removes_unused_imports_without_editing_string_literals(self):
        source = '''import java.util.List;
import java.util.ArrayList;
public final class MainActivity {
    private String hexInput;
    public String value() { return "hexInput"; }
}
'''
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "MainActivity.java"
            path.write_text(source, encoding="utf-8")
            before, after, removed, renamed = MINIFIER.minify_java(path, set())
            output = path.read_text(encoding="utf-8")
        self.assertGreater(before, after)
        self.assertEqual(removed, 2)
        self.assertEqual(renamed, 0)
        self.assertNotIn("import java.util.List", output)
        self.assertNotIn("import java.util.ArrayList", output)
        self.assertIn('return "hexInput";', output)
        self.assertIn("hexInput", output)

    def test_reflection_disables_unsafe_identifier_renaming(self):
        source = '''public final class MainActivity {
    private String hexInput;
    public void inspect() { getClass().getDeclaredField("hexInput"); }
}
'''
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "MainActivity.java"
            path.write_text(source, encoding="utf-8")
            MINIFIER.minify_java(path, set())
            output = path.read_text(encoding="utf-8")
        self.assertIn("hexInput", output)
        self.assertNotIn("a1", output)


class XmlAndResourceTests(unittest.TestCase):
    def test_xml_minifier_preserves_string_whitespace_and_namespaces(self):
        source = '''<?xml version="1.0" encoding="utf-8"?>
<resources xmlns:tools="http://schemas.android.com/tools">
    <!-- build-only comment -->
    <string name="spaced">  keep this text  </string>
    <item name="accent" type="color" tools:ignore="NewApi">#FFFFFF</item>
</resources>
'''
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "values.xml"
            path.write_text(source, encoding="utf-8")
            MINIFIER.minify_xml(path)
            output = path.read_text(encoding="utf-8")
        self.assertIn("  keep this text  ", output)
        self.assertIn("tools:", output)
        self.assertNotIn("build-only comment", output)

    def test_resource_shrinker_keeps_transitive_references(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "src/com/example").mkdir(parents=True)
            (root / "res/layout").mkdir(parents=True)
            (root / "res/drawable").mkdir(parents=True)
            (root / "res/values").mkdir(parents=True)
            (root / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example"/>',
                encoding="utf-8",
            )
            (root / "src/com/example/Main.java").write_text(
                "package com.example; final class Main { int x = R.layout.main; }",
                encoding="utf-8",
            )
            (root / "res/layout/main.xml").write_text(
                '<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:background="@drawable/panel"/>',
                encoding="utf-8",
            )
            (root / "res/drawable/panel.xml").write_text(
                '<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="@color/live"/></shape>',
                encoding="utf-8",
            )
            (root / "res/drawable/dead.xml").write_text(
                '<shape xmlns:android="http://schemas.android.com/apk/res/android"/>',
                encoding="utf-8",
            )
            (root / "res/values/colors.xml").write_text(
                '<resources><color name="live">#FFFFFF</color><color name="dead">#000000</color></resources>',
                encoding="utf-8",
            )
            unused = MINIFIER.shrink_resources(root, [root / "src/com/example/Main.java"])
            self.assertIn("drawable/dead", unused)
            self.assertIn("color/dead", unused)
            self.assertTrue((root / "res/drawable/panel.xml").exists())
            self.assertTrue((root / "res/layout/main.xml").exists())
            values = (root / "res/values/colors.xml").read_text(encoding="utf-8")
            self.assertIn('name="live"', values)
            self.assertNotIn('name="dead"', values)

    def test_dynamic_resource_lookup_disables_resource_pruning(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "src/com/example").mkdir(parents=True)
            (root / "res/drawable").mkdir(parents=True)
            (root / "res/values").mkdir(parents=True)
            (root / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example"/>',
                encoding="utf-8",
            )
            java = root / "src/com/example/Main.java"
            java.write_text(
                'package com.example; final class Main { void x() { getResources().getIdentifier("x", "drawable", getPackageName()); } }',
                encoding="utf-8",
            )
            (root / "res/drawable/possibly_dynamic.xml").write_text(
                '<shape xmlns:android="http://schemas.android.com/apk/res/android"/>',
                encoding="utf-8",
            )
            unused = MINIFIER.shrink_resources(root, [java])
            self.assertEqual(unused, [])
            self.assertTrue((root / "res/drawable/possibly_dynamic.xml").exists())


if __name__ == "__main__":
    unittest.main()
