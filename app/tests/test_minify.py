import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("luma_minify", ROOT / "minify.py")
MINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MINIFIER)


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

    def test_java_styleable_reference_keeps_declare_styleable_and_nested_attributes(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "src/com/example").mkdir(parents=True)
            (root / "res/values").mkdir(parents=True)
            (root / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example"/>',
                encoding="utf-8",
            )
            java = root / "src/com/example/Main.java"
            java.write_text(
                "package com.example; final class Main { "
                "int[] style = R.styleable.GlowView; "
                "int tint = R.styleable.GlowView_glowTint; }",
                encoding="utf-8",
            )
            values = root / "res/values/attrs.xml"
            values.write_text(
                '<resources><declare-styleable name="GlowView">'
                '<attr name="glowTint" format="color"/>'
                '<attr name="android:textColor"/>'
                '</declare-styleable></resources>',
                encoding="utf-8",
            )

            unused = MINIFIER.shrink_resources(root, [java])
            self.assertNotIn("styleable/GlowView", unused)
            self.assertTrue(values.exists())
            output = values.read_text(encoding="utf-8")
            self.assertIn('name="GlowView"', output)
            self.assertIn('name="glowTint"', output)
            self.assertIn('name="android:textColor"', output)

    def test_custom_attribute_reference_keeps_its_declaring_styleable(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "src/com/example").mkdir(parents=True)
            (root / "res/layout").mkdir(parents=True)
            (root / "res/values").mkdir(parents=True)
            (root / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example"/>',
                encoding="utf-8",
            )
            java = root / "src/com/example/Main.java"
            java.write_text(
                "package com.example; final class Main { int layout = R.layout.main; }",
                encoding="utf-8",
            )
            (root / "res/layout/main.xml").write_text(
                '<View xmlns:android="http://schemas.android.com/apk/res/android" '
                'android:tag="?attr/glowTint"/>',
                encoding="utf-8",
            )
            values = root / "res/values/attrs.xml"
            values.write_text(
                '<resources><declare-styleable name="GlowView">'
                '<attr name="glowTint" format="color"/>'
                '</declare-styleable></resources>',
                encoding="utf-8",
            )

            unused = MINIFIER.shrink_resources(root, [java])
            self.assertNotIn("styleable/GlowView", unused)
            self.assertTrue(values.exists())
            self.assertIn('name="glowTint"', values.read_text(encoding="utf-8"))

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
