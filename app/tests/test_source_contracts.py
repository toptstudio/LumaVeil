import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

APP = Path(__file__).resolve().parents[1]



def contrast_ratio(foreground, background):
    def luminance(value):
        channels = [
            int(value[index:index + 2], 16) / 255
            for index in (1, 3, 5)
        ]
        linear = [
            channel / 12.92 if channel <= 0.04045
            else ((channel + 0.055) / 1.055) ** 2.4
            for channel in channels
        ]
        return (
            0.2126 * linear[0]
            + 0.7152 * linear[1]
            + 0.0722 * linear[2]
        )

    lighter, darker = sorted(
        (luminance(foreground), luminance(background)),
        reverse=True,
    )
    return (lighter + 0.05) / (darker + 0.05)


class CompactJava(str):
    def __contains__(self, value):
        return super().__contains__("".join(str(value).split()))

    def split(self, separator=None, maxsplit=-1):
        if separator is not None:
            separator = "".join(separator.split())
        return super().split(separator, maxsplit)


def read(path):
    content = (APP / path).read_text(encoding="utf-8")
    return CompactJava("".join(content.split())) if path.endswith(".java") else content


class AndroidSourceContracts(unittest.TestCase):

    def test_settings_activity_uses_xml_and_preserves_all_xml_input_filters(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        layout = read("res/layout/activity_settings.xml")
        home = read("res/layout/activity_main.xml")
        self.assertIn("setContentView(R.layout.activity_settings)", activity)
        self.assertIn("InputFilter[]existingFilters=hexInput.getFilters()", activity)
        self.assertIn("System.arraycopy(existingFilters", activity)
        self.assertIn('android:maxLength="6"', layout)
        self.assertNotIn('android:id="@+id/hex_input"', home)
        self.assertNotRegex(activity, r"new(?:LinearLayout|TextView|EditText|SeekBar)\(")

    def test_static_layouts_do_not_keep_unused_view_ids_or_dead_copy(self):
        main = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        guide = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        navigation = ET.parse(APP / "res/layout/navigation_bar.xml").getroot()
        android = "{http://schemas.android.com/apk/res/android}"
        declared_ids = {
            node.attrib.get(android + "id")
            for root in (main, guide, navigation)
            for node in root.iter()
            if node.attrib.get(android + "id")
        }
        for unused in (
            "@+id/home_settings_hint_guide",
            "@+id/home_settings_hint_settings",
            "@+id/device_model_step_1",
            "@+id/device_model_step_2",
            "@+id/device_model_step_3",
            "@+id/guide_night_recommendation",
            "@+id/guide_night_recommendation_color",
        ):
            self.assertNotIn(unused, declared_ids)
        self.assertNotIn(android + "id", navigation.attrib)
        strings = read("res/values/strings.xml")
        self.assertNotIn("device_model_privacy_note", strings)

    def test_system_overlay_is_non_touchable_and_edge_to_edge(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("FLAG_NOT_TOUCHABLE", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("FLAG_LAYOUT_IN_SCREEN", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("FLAG_SHOW_WHEN_LOCKED", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertNotIn("FLAG_DISMISS_KEYGUARD", service)
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("OverlayCompat.configureOverlayWindow(params)", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("params.setFitInsetsTypes(0)", compat)
        self.assertIn("LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS", compat)
        self.assertIn("LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES", compat)

    def test_filter_uses_one_shared_window_controller_without_duplicate_views(self):
        controller = read("src/com/luma/veil/FilterOverlayController.java")
        overlay = read("src/com/luma/veil/OverlayService.java")
        accessibility = read("src/com/luma/veil/VolumeSafetyAccessibilityService.java")
        self.assertIn("manager.addView(view,params)", controller)
        self.assertIn("TYPE_ACCESSIBILITY_OVERLAY", controller)
        self.assertIn("getMaximumObscuringOpacityForTouch()", controller)
        self.assertIn("FLAG_NOT_TOUCHABLE", controller)
        self.assertIn("accessibilityServiceConnected()", accessibility)
        self.assertIn("if(!accessibilityCaller&&(canUseAccessibilityWindow||isAccessibilityWindowActive()))", "".join(controller.split()))
        self.assertIn("FilterOverlayController.show(this,settings,true)", accessibility)
        refresh = accessibility.split("privatevoidrefreshFilterWindow", 1)[1].split("privatevoidcleanup", 1)[0]
        self.assertNotIn("OverlayCompat.notifyStateChanged(this)", refresh)
        self.assertIn("FilterOverlayController.show(this,settings,false)", overlay)
        self.assertNotIn("manager.addView", overlay)
        self.assertNotIn("newView(this)", overlay)
        self.assertNotIn("manager.addView", accessibility)
        self.assertNotIn("newView(this)", accessibility)

    def test_accessibility_permission_disables_application_overlay_fallback(self):
        controller = read("src/com/luma/veil/FilterOverlayController.java")
        overlay = read("src/com/luma/veil/OverlayService.java")
        accessibility = read("src/com/luma/veil/VolumeSafetyAccessibilityService.java")
        compact_controller = "".join(controller.split())
        guard = "if(!accessibilityCaller&&(canUseAccessibilityWindow||isAccessibilityWindowActive()))"
        self.assertIn(guard, compact_controller)
        self.assertLess(
            compact_controller.index(guard),
            compact_controller.index("WindowManager.LayoutParamsparams="),
        )
        self.assertIn("FilterOverlayController.show(this,settings,true)", "".join(accessibility.split()))
        self.assertIn("FilterOverlayController.show(this,settings,false)", "".join(overlay.split()))
        self.assertEqual(compact_controller.count("manager.addView(view,params)"), 1)
        self.assertNotIn("addView(", overlay)
        self.assertNotIn("addView(", accessibility)
        self.assertNotIn("filterView", "".join(overlay.split()))
        self.assertNotIn("filterView", "".join(accessibility.split()))

    def test_turning_filter_off_removes_the_active_shared_window_owner(self):
        controller = read("src/com/luma/veil/FilterOverlayController.java")
        compat = read("src/com/luma/veil/OverlayCompat.java")
        service = read("src/com/luma/veil/OverlayService.java")

        removal = controller.split("static synchronized boolean removeFilterWindow()", 1)[1].split(
            "static synchronized boolean removeApplicationWindow()", 1
        )[0]
        compact_removal = "".join(removal.split())
        self.assertIn("returnremoveWindow();", compact_removal)
        self.assertNotIn("accessibilityOwner||", compact_removal)

        application_removal = controller.split(
            "static synchronized boolean removeApplicationWindow()", 1
        )[1].split("static synchronized boolean removeAccessibilityWindow()", 1)[0]
        compact_application_removal = "".join(application_removal.split())
        self.assertIn("returnaccessibilityOwner||removeWindow();", compact_application_removal)

        request_stop = compat.split("public static void requestServiceStop(Context context)", 1)[1].split(
            "public static FilterSettings stopFilter", 1
        )[0]
        compact_request_stop = "".join(request_stop.split())
        self.assertIn("FilterOverlayController.removeFilterWindow();", compact_request_stop)
        self.assertLess(
            compact_request_stop.index("FilterOverlayController.removeFilterWindow();"),
            compact_request_stop.index("context.sendBroadcast(stop);"),
        )
        self.assertIn("return FilterOverlayController.removeFilterWindow();", service)
        teardown = service.split("@Override public void onDestroy()", 1)[1]
        self.assertIn("FilterOverlayController.removeApplicationWindow();", teardown)

    def test_connected_accessibility_window_updates_without_creating_a_second_window(self):
        controller = read("src/com/luma/veil/FilterOverlayController.java")
        show = controller.split("static synchronized boolean show(", 1)[1].split(
            "static synchronized boolean removeFilterWindow()", 1
        )[0]
        self.assertIn("canUseAccessibilityWindow||isAccessibilityWindowActive()", show)
        self.assertIn("if(!isAccessibilityWindowActive()){returnfalse;}", show)
        self.assertIn("filterView.setBackgroundColor(tint);returnisAttached();", show)
        self.assertIn("returnremoveFilterWindow();", show)
        self.assertEqual(controller.count("manager.addView(view,params)"), 1)

    def test_existing_accessibility_service_draws_system_filter_without_reading_screen_content(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        services = manifest.find("application").findall("service")
        accessibility_services = [
            node for node in services
            if node.attrib.get(android + "permission") == "android.permission.BIND_ACCESSIBILITY_SERVICE"
        ]
        self.assertEqual(len(accessibility_services), 1)
        self.assertEqual(accessibility_services[0].attrib.get(android + "label"), "@string/volume_shortcut_service_label")
        self.assertEqual(
            accessibility_services[0].attrib.get(android + "name"),
            "com.luma.veil.VolumeSafetyAccessibilityService",
        )
        config = ET.parse(APP / "res/xml/volume_safety_accessibility.xml").getroot()
        self.assertEqual(config.attrib.get(android + "canRetrieveWindowContent"), "false")
        self.assertEqual(config.attrib.get(android + "canRequestFilterKeyEvents"), "true")
        source = read("src/com/luma/veil/VolumeSafetyAccessibilityService.java")
        self.assertIn("TYPE_ACCESSIBILITY_OVERLAY", read("src/com/luma/veil/FilterOverlayController.java"))
        rules = read("proguard-rules.pro")
        service_keep = rules.split("class com.luma.veil.VolumeSafetyAccessibilityService", 1)[1].split("}", 1)[0]
        self.assertIn("onServiceConnected()", service_keep)
        self.assertIn("onUnbind(android.content.Intent)", service_keep)
        self.assertIn("FLAG_NOT_TOUCHABLE", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("FLAG_NOT_FOCUSABLE", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("OverlayService.ACTION_STATE_CHANGED", source)
        self.assertIn("KeyEvent.KEYCODE_VOLUME_UP", source)
        self.assertIn("KeyEvent.KEYCODE_VOLUME_DOWN", source)
        self.assertNotIn("getRootInActiveWindow", source)
        self.assertNotIn("getWindows()", source)
        overlay = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("isAccessibilityWindowActive()", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("if(!isDisplayInteractive()||settings.opacityPercent==0)", overlay)
        layout = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        ids = {node.attrib.get(android + "id") for node in layout.iter()}
        self.assertIn("@+id/volume_shortcut_status", ids)
        self.assertIn("@+id/volume_shortcut_button", ids)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertIn("SYSTEM-WIDE FILTER", strings["volume_shortcut_heading"])
        self.assertEqual(strings["volume_shortcut_service_label"], "LumaVeil Service")
        self.assertIn("find LumaVeil Service in Android Accessibility settings", strings["volume_shortcut_dialog_detail"])
        self.assertIn("does not read screen text", strings["volume_shortcut_detail"])
        self.assertIn("enable this service yourself", strings["volume_shortcut_dialog_detail"].lower())

    def test_lock_screen_overlay_stays_active_without_accessibility(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("privatebooleanisDisplayInteractive()", service)
        refresh = service.split("privatebooleanrefreshWindows", 1)[1].split(
            "privatevoidshowOrUpdateFilter", 1
        )[0]
        self.assertIn("if(!isDisplayInteractive()||settings.opacityPercent==0)", refresh)
        self.assertIn("showOrUpdateFilter(settings)", refresh)
        self.assertIn("booleanlocked=!isDisplayInteractive()||isKeyguardShowing()", refresh)
        self.assertNotIn("if(isScreenLocked())", refresh)

        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {
            node.attrib["name"]: node.text
            for node in strings_root.findall("string")
        }
        self.assertEqual(strings["notification_locked_text"], "The filter is active on the lock screen.")

        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        permissions = {
            node.attrib.get("{http://schemas.android.com/apk/res/android}name")
            for node in manifest.findall("uses-permission")
        }
        self.assertIn("android.permission.SYSTEM_ALERT_WINDOW", permissions)
        self.assertNotIn("android.permission.BIND_ACCESSIBILITY_SERVICE", permissions)

    def test_fixed_eye_modes_and_color_presets_are_available_without_manual_hex(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        layout = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        android = "{http://schemas.android.com/apk/res/android}"
        ids = {node.attrib.get(android + "id") for node in layout.iter()}
        for name in (
            "mode_dim_light",
            "mode_blue_light",
            "preset_warm",
            "preset_amber",
            "preset_rose",
            "preset_sunset",
            "preset_tungsten",
            "preset_green",
        ):
            self.assertIn("@+id/" + name, ids)
            self.assertIn("R.id." + name, activity)
        for preset in (
            'PRESET_DIM_LIGHT="000000"',
            'PRESET_BLUE_LIGHT="FFB56B"',
            'PRESET_SUNSET="FF8A4C"',
            'PRESET_TUNGSTEN="FFD6A1"',
            'PRESET_GREEN="8FA86B"',
        ):
            self.assertIn(preset, activity)
        self.assertIn("selectPreset(PRESET_DIM_LIGHT)", activity)
        self.assertIn("selectPreset(PRESET_BLUE_LIGHT)", activity)
        self.assertIn("six HEX digits without #", read("res/values/strings.xml"))


    def test_only_the_requested_colour_section_has_one_bordered_card(self):
        android = "{http://schemas.android.com/apk/res/android}"
        root = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        scroll = next(node for node in root.iter() if node.attrib.get(android + "id") == "@+id/settings_scroll")
        content = next(node for node in scroll if node.tag == "LinearLayout")
        children = list(content)
        colour_index = next(
            index for index, node in enumerate(children)
            if any(desc.attrib.get(android + "id") == "@+id/hex_input" for desc in node.iter())
        )
        colour_section = children[colour_index]
        self.assertEqual(colour_section.tag, "LinearLayout")
        self.assertEqual(colour_section.attrib.get(android + "background"), "@drawable/bg_card")
        self.assertEqual(colour_section.attrib.get(android + "layout_marginTop"), "30dp")
        self.assertEqual(sum(
            1 for node in root.iter()
            if node.attrib.get(android + "background") == "@drawable/bg_card"
        ), 6)
        card_children = list(colour_section)
        self.assertEqual(card_children[0].tag, "TextView")
        self.assertEqual(card_children[0].attrib.get(android + "text"), "@string/section_filter_settings")
        self.assertEqual(card_children[0].attrib.get(android + "textColor"), "@color/accent")
        self.assertEqual(card_children[0].attrib.get(android + "layout_marginBottom"), "14dp")
        self.assertFalse(any(
            node.tag == "TextView"
            and node.attrib.get(android + "text") == "@string/section_filter_settings"
            for node in children
        ))
        ids = {
            node.attrib.get(android + "id")
            for node in colour_section.iter()
        }
        for name in (
            "hex_input", "color_preview",
            "mode_dim_light", "mode_blue_light",
            "preset_warm", "preset_amber", "preset_rose",
            "preset_sunset", "preset_tungsten", "preset_green",
        ):
            self.assertIn("@+id/" + name, ids)
        texts = {
            node.attrib.get(android + "text")
            for node in colour_section.iter()
            if node.tag == "TextView"
        }
        for value in (
            "@string/section_filter_settings",
            "@string/field_color", "@string/hex_help",
            "@string/eye_modes_heading", "@string/eye_modes_detail",
            "@string/color_presets",
        ):
            self.assertIn(value, texts)
        self.assertFalse(any(
            node.attrib.get(android + "background") == "@drawable/bg_card"
            for node in list(colour_section.iter())[1:]
        ))
        colour_divider = children[colour_index + 1]
        self.assertEqual(colour_divider.tag, "View")
        self.assertEqual(colour_divider.attrib.get(android + "layout_marginTop"), "26dp")
        strength_card = children[colour_index + 2]
        self.assertEqual(strength_card.attrib.get(android + "background"), "@drawable/bg_card")
        self.assertTrue(any(
            node.attrib.get(android + "text") == "@string/filter_strength"
            for node in strength_card.iter()
        ))


    def test_notification_channel_upgrade_preserves_explicit_legacy_privacy_choices(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn('NOTIFICATION_CHANNEL_ID="lumaveil_filter_v2"', service)
        self.assertIn('LEGACY_NOTIFICATION_CHANNEL_ID="lumaveil_filter"', service)
        self.assertIn("resolveNotificationChannelId(Contextcontext)", service)
        self.assertIn("legacy.getImportance()==NotificationManager.IMPORTANCE_NONE", service)
        self.assertIn("visibility==Notification.VISIBILITY_SECRET", service)
        self.assertIn("visibility==Notification.VISIBILITY_PRIVATE", service)
        self.assertIn("NotificationManager.IMPORTANCE_DEFAULT", service)
        self.assertIn("channel.setSound(null,null)", service)
        self.assertIn("channel.enableVibration(false)", service)
        self.assertIn("builder.setVisibility(Notification.VISIBILITY_PUBLIC)", service)
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("OverlayService.resolveNotificationChannelId(context)", compat)
        settings = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("OverlayService.resolveNotificationChannelId(this)", settings)


    def test_settings_persistence_failures_are_logged_without_exposing_saved_values(self):
        source = read("src/com/luma/veil/FilterSettings.java")
        self.assertIn("Log.e(TAG,\"Could not read saved filter settings", source)
        self.assertIn("Log.e(TAG,\"Could not persist filter settings.", source)
        self.assertIn("Log.e(TAG,\"Could not roll back the failed settings write.", source)
        self.assertIn("AtomicFile", source)
        self.assertNotIn("Log.e(TAG,hexColor", source)
        self.assertNotIn("Log.e(TAG,json.toString()", source)

    def test_state_schema_remains_compact_and_local(self):
        settings = read("src/com/luma/veil/FilterSettings.java")
        self.assertIn('private static final String H="H",O="O",OP="OP",R="R",DT="DT",RS="RS"', settings)
        self.assertIn("withDisplayType(Stringtype)", settings)
        self.assertIn("DISPLAY_MINILED=\"MINILED\"", settings)
        self.assertIn("withDisplayType(Stringtype)", settings)
        self.assertIn("json.length()!=6", settings)
        self.assertIn('"luma-veil.json"', settings)
        self.assertNotIn("SharedPreferences", settings)


    def test_r8_entry_points_are_kept_narrowly(self):
        rules = read("proguard-rules.pro")
        for name in ("MainActivity", "SettingsActivity", "DisplayGuideActivity", "OverlayService", "PauseTileService", "VolumeSafetyAccessibilityService"):
            self.assertIn("com.luma.veil." + name, rules)
        self.assertIn("allowoptimization", rules)
        self.assertNotIn("-keep class com.luma.veil.** { *; }", rules)

    def test_build_uses_r8_and_minifies_isolated_build_copy(self):
        build = read("build.sh")
        self.assertIn("com.android.tools.r8.R8", build)
        self.assertIn('--pg-conf "$PROJECT_DIR/proguard-rules.pro"', build)
        self.assertIn('cp -a "$PROJECT_DIR/src" "$WORK_DIR/src"', build)
        self.assertIn('cp -a "$PROJECT_DIR/res" "$WORK_DIR/res"', build)
        self.assertIn('--app-root "$WORK_DIR"', build)
        self.assertNotIn('--app-root "$PROJECT_DIR"', build)
        self.assertIn("com.android.tools.r8.R8", build)
        self.assertIn('PROFGEN="${PROFGEN:-$SDK_ROOT/cmdline-tools/latest/bin/profgen}"', build)
        self.assertIn("assets/dexopt/baseline.prof", build)
        self.assertIn("assets/dexopt/baseline.profm", build)


    def test_home_activity_reuses_one_settings_snapshot_for_status(self):
        activity = read("src/com/luma/veil/MainActivity.java")
        self.assertIn("privateFilterSettingsreadCurrentSettings()", activity)
        self.assertIn("refreshStatus(settings)", activity)
        self.assertIn("current_filter_summary", read("res/layout/activity_main.xml"))
        self.assertNotRegex(activity, r"refreshStatus\(\)")

    def test_service_does_not_recreate_foreground_notification_or_broadcast_redundantly(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("if (foregroundStarted)", service)
        self.assertIn("status.equals(lastPublishedStatus)", service)
        self.assertIn("lastPublishedPermission == permission", service)
        self.assertIn("publishState(FilterSettings settings)", service)

    def test_service_stops_using_cached_settings_snapshot(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("FilterSettings.setEnabled(this,false)", service)
        self.assertIn("handleManualStop()", service)
        self.assertIn("FilterSettings.setEnabled(context,false)", read("src/com/luma/veil/OverlayCompat.java"))

    def test_activity_uses_transparent_edge_to_edge_bars(self):
        activity = read("src/com/luma/veil/MainActivity.java")
        self.assertIn("window.setDecorFitsSystemWindows(false)", activity)
        self.assertIn("window.setStatusBarColor(Color.TRANSPARENT)", activity)
        self.assertIn("window.setNavigationBarColor(Color.TRANSPARENT)", activity)
        self.assertIn("window.setNavigationBarContrastEnforced(false)", activity)


    def test_settings_activity_reuses_snapshots_without_duplicate_focus_loss_saves(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("privateFilterSettingsensureRunningService(FilterSettingssettings)", activity)
        self.assertIn("current.withOpacity(opacity)", activity)
        self.assertIn("current.withHexColor(normalized)", activity)
        self.assertNotIn("setOnFocusChangeListener", activity)

    def test_service_state_broadcast_has_no_unused_payload_fields(self):
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertNotIn("EXTRA_RUNNING", service)
        self.assertNotIn("EXTRA_OVERLAY_PERMISSION", service)
        self.assertNotIn("changed.putExtra(", service)

    def test_activity_uses_one_initial_settings_refresh(self):
        activity = read("src/com/luma/veil/MainActivity.java")
        on_create = activity.split("protectedvoidonCreate", 1)[1].split(
            "protectedvoidonSaveInstanceState", 1
        )[0]
        on_resume = activity.split("protectedvoidonResume", 1)[1].split(
            "protectedvoidonPause", 1
        )[0]
        self.assertNotIn("refreshUiFromSettings()", on_create)
        self.assertIn("syncRunningState()", on_resume)


    def test_color_preview_tracks_intensity_while_dragging(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("updateColorPreviewOpacity(progress)", activity)
        self.assertNotIn("updateColorPreview(selectedHex,progress)", activity)
        self.assertIn("updateColorPreview(StringhexColor,intopacityPercent)", activity)


    def test_color_picker_has_preview_presets_and_associated_label(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        layout = read("res/layout/activity_settings.xml")
        self.assertIn('android:labelFor="@id/hex_input"', layout)
        self.assertIn('android:id="@+id/color_preview"', layout)
        self.assertIn("updateColorPreview(FilterSettingssettings)", activity)
        for preset in ("warm", "amber", "rose"):
            self.assertIn("R.id.preset_" + preset, activity)
        self.assertGreaterEqual(layout.count('android:minHeight="48dp"'), 4)

    def test_primary_actions_use_accessible_button_widgets(self):
        layout = read("res/layout/activity_main.xml")
        self.assertRegex(layout, r'<Button\s+android:id="@\+id/permission_action_button"')
        self.assertRegex(layout, r'<Button\s+android:id="@\+id/filter_action_button"')


    def test_edge_to_edge_insets_include_display_cutout_and_keyboard(self):
        for path in (
            "src/com/luma/veil/MainActivity.java",
            "src/com/luma/veil/SettingsActivity.java",
            "src/com/luma/veil/DisplayGuideActivity.java",
        ):
            activity = read(path)
            self.assertIn("WindowInsets.Type.displayCutout()", activity)
            self.assertIn("Math.max(bars.left,cutout.left)", activity)
            self.assertIn("Math.max(bars.top,cutout.top)", activity)
            self.assertIn("WindowInsets.Type.ime()", activity)
            self.assertIn("navigation.setPadding", activity)

    def test_bottom_navigation_stays_clear_of_android_three_button_controls(self):
        android = "{http://schemas.android.com/apk/res/android}"
        for path in (
            "src/com/luma/veil/MainActivity.java",
            "src/com/luma/veil/DisplayGuideActivity.java",
            "src/com/luma/veil/SettingsActivity.java",
        ):
            activity = read(path)
            self.assertIn(
                "bars.bottom+Math.round(18*view.getResources().getDisplayMetrics().density)",
                activity,
            )
        nav = ET.parse(APP / "res/layout/navigation_bar.xml").getroot()
        self.assertEqual(nav.attrib[android + "paddingBottom"], "20dp")
        self.assertEqual(nav.attrib[android + "orientation"], "vertical")
        for name in ("nav_home", "nav_guide", "nav_settings"):
            button = next(
                node for node in nav.iter()
                if node.attrib.get(android + "id") == "@+id/" + name
            )
            self.assertEqual(button.attrib.get(android + "layout_height"), "56dp")
            self.assertEqual(button.attrib.get(android + "minHeight"), "48dp")

    def test_guide_highlights_black_filter_for_dim_rooms(self):
        android = "{http://schemas.android.com/apk/res/android}"
        home = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        guide = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        colors_root = ET.parse(APP / "res/values/colors.xml").getroot()
        home_ids = {node.attrib.get(android + "id") for node in home.iter()}
        guide_ids = {node.attrib.get(android + "id") for node in guide.iter()}
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        colors = {node.attrib["name"]: node.text.strip() for node in colors_root.findall("color")}

        self.assertNotIn("@+id/home_night_use_card", home_ids)
        self.assertIn("@+id/guide_night_recommendation", guide_ids)
        self.assertIn("@+id/guide_night_recommendation_color", guide_ids)
        self.assertEqual(strings["guide_night_recommendation_color"], "#000000")
        self.assertIn("lowest Android brightness", strings["guide_night_recommendation_detail"])
        self.assertIn("IPS/LCD", strings["guide_night_recommendation_detail"])
        self.assertIn("does not dim the backlight", strings["guide_night_recommendation_detail"])
        self.assertIn("PWM", strings["guide_night_recommendation_detail"])
        self.assertIn("text remains clear", strings["guide_night_recommendation_detail"])
        self.assertIn("medical eye protection", strings["guide_night_recommendation_detail"])
        self.assertIn("@drawable/bg_guide_highlight", next(
            node for node in guide.iter()
            if node.attrib.get(android + "id") == "@+id/guide_night_recommendation"
        ).attrib.values())
        self.assertGreaterEqual(
            contrast_ratio(colors["guide_highlight_text"], colors["guide_highlight_background"]),
            4.5,
        )

    def test_hex_keyboard_done_action_validates_and_closes_ime(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("EditorInfo.IME_ACTION_DONE", activity)
        self.assertIn("hideSoftInputFromWindow", activity)
        self.assertIn("saveSelectedColor(normalized)", activity)

    def test_small_text_color_combinations_meet_wcag_aa_contrast(self):
        root = ET.parse(APP / "res/values/colors.xml").getroot()
        palette = {
            node.attrib["name"]: node.text.strip()
            for node in root.findall("color")
        }
        combinations = [
            ("hint_text", "field_background"),
            ("text_secondary", "card_background"),
            ("text_secondary", "screen_background"),
            ("text_primary", "card_background"),
            ("text_primary", "field_background"),
            ("accent", "card_background"),
            ("accent_text", "accent"),
        ]
        for foreground, background in combinations:
            with self.subTest(foreground=foreground, background=background):
                self.assertGreaterEqual(
                    contrast_ratio(palette[foreground], palette[background]),
                    4.5,
                )

    def test_tracked_java_and_xml_sources_are_minified(self):
        java_files = sorted((APP / "src").rglob("*.java"))
        xml_files = [APP / "AndroidManifest.xml"] + sorted((APP / "res").rglob("*.xml"))
        self.assertTrue(java_files)
        self.assertTrue(xml_files)
        for path in java_files + xml_files:
            with self.subTest(path=path.relative_to(APP)):
                content = path.read_text(encoding="utf-8")
                self.assertNotIn("\\n", content)
                if path.suffix == ".xml":
                    ET.parse(path)


    def test_color_preview_reuses_cached_drawable_and_color_while_dragging(self):
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("colorPreviewDrawable=(GradientDrawable)colorPreview.getBackground().mutate()", activity)
        self.assertIn("privateintpreviewBaseColor=Color.BLACK", activity)
        self.assertIn("updateColorPreviewOpacity(progress)", activity)
        self.assertIn("colorPreviewDrawable.setColor(Color.argb(", activity)
        listener = activity.split(
            "onProgressChanged(SeekBarseekBar,intprogress,booleanfromUser)", 1
        )[1].split("onStartTrackingTouch", 1)[0]
        self.assertNotIn("FilterSettings.parseHex", listener)
        self.assertNotIn("currentHexColor()", listener)
        load_controls = activity.split("privatevoidloadControls", 1)[1].split(
            "privatevoidselectPreset", 1
        )[0]
        self.assertLess(
            load_controls.index("updateColorPreview(settings)"),
            load_controls.index("opacitySeekBar.setProgress(settings.opacityPercent)"),
        )


    def test_home_primary_action_is_uncluttered_and_uses_clear_touch_targets(self):
        layout = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        ids = {node.attrib.get("{http://schemas.android.com/apk/res/android}id") for node in layout.iter()}
        self.assertIn("@+id/filter_action_button", ids)
        for removed in ("@+id/hex_input", "@+id/display_amoled", "@+id/device_model_info"):
            self.assertNotIn(removed, ids)
        action = next(
            node for node in layout.iter()
            if node.attrib.get("{http://schemas.android.com/apk/res/android}id") == "@+id/filter_action_button"
        )
        self.assertEqual(action.attrib.get("{http://schemas.android.com/apk/res/android}minHeight"), "54dp")
        nav = ET.parse(APP / "res/layout/navigation_bar.xml").getroot()
        for name in ("nav_home", "nav_guide", "nav_settings"):
            button = next(
                node for node in nav.iter()
                if node.attrib.get("{http://schemas.android.com/apk/res/android}id") == "@+id/" + name
            )
            self.assertEqual(button.attrib.get("{http://schemas.android.com/apk/res/android}minHeight"), "48dp")

    def test_launcher_and_in_app_logo_use_adaptive_vector_artwork(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        application = manifest.find("application")
        self.assertEqual(application.attrib[android + "icon"], "@mipmap/ic_launcher")
        self.assertEqual(application.attrib[android + "roundIcon"], "@mipmap/ic_launcher")

        adaptive = ET.parse(APP / "res/mipmap-anydpi-v26/ic_launcher.xml").getroot()
        self.assertEqual(adaptive.tag, "adaptive-icon")
        layers = {child.tag: child.attrib.get(android + "drawable") for child in adaptive}
        self.assertEqual(layers.get("background"), "@drawable/ic_launcher_background")
        self.assertEqual(layers.get("foreground"), "@drawable/ic_launcher_foreground")
        self.assertEqual(layers.get("monochrome"), "@drawable/ic_launcher_monochrome")

        foreground = ET.parse(APP / "res/drawable/ic_launcher_foreground.xml").getroot()
        self.assertEqual(foreground.tag, "vector")
        self.assertEqual(foreground.attrib[android + "viewportWidth"], "108")
        self.assertEqual(foreground.attrib[android + "viewportHeight"], "108")
        paths = foreground.findall("path")
        self.assertEqual(len(paths), 3)
        self.assertTrue(all(path.attrib.get(android + "pathData") for path in paths))
        self.assertEqual(foreground.attrib[android + "width"], "108dp")
        self.assertEqual(foreground.attrib[android + "height"], "108dp")

        monochrome = ET.parse(APP / "res/drawable/ic_launcher_monochrome.xml").getroot()
        self.assertEqual(monochrome.tag, "vector")
        mono_paths = monochrome.findall("path")
        self.assertEqual(len(mono_paths), 1)
        self.assertEqual(mono_paths[0].attrib.get(android + "fillType"), "evenOdd")
        self.assertEqual(monochrome.attrib[android + "viewportWidth"], "108")
        self.assertEqual(monochrome.attrib[android + "viewportHeight"], "108")

        in_app = ET.parse(APP / "res/drawable-v21/ic.xml").getroot()
        self.assertEqual(in_app.tag, "vector")
        fallback = ET.parse(APP / "res/mipmap/ic_launcher.xml").getroot()
        self.assertEqual(fallback.tag, "layer-list")
        legacy = ET.parse(APP / "res/drawable/ic.xml").getroot()
        self.assertEqual(legacy.tag, "layer-list")



    def test_display_type_choices_persist_and_show_hardware_specific_guidance(self):
        settings = read("src/com/luma/veil/FilterSettings.java")
        activity = read("src/com/luma/veil/DisplayGuideActivity.java")
        layout = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        ids = {node.attrib.get("{http://schemas.android.com/apk/res/android}id") for node in layout.iter()}
        for name in ("display_amoled", "display_lcd", "display_miniled", "display_eink", "display_unknown",
                     "display_recommendation", "display_recommendation_value", "display_warning"):
            self.assertIn("@+id/" + name, ids)
        for name in ("display_amoled", "display_lcd", "display_miniled", "display_eink", "display_unknown"):
            button = next(node for node in layout.iter()
                          if node.attrib.get("{http://schemas.android.com/apk/res/android}id") == "@+id/" + name)
            self.assertGreaterEqual(int(button.attrib.get("{http://schemas.android.com/apk/res/android}minHeight", "0").removesuffix("dp")), 48)
        self.assertIn("DISPLAY_MINILED=\"MINILED\"", settings)
        self.assertIn("withDisplayType(Stringtype)", settings)
        self.assertIn("json.put(DT,displayType)", settings)
        self.assertIn("DISPLAY_MINILED.equals(settings.displayType)", activity)
        self.assertIn("Settings.ACTION_DEVICE_INFO_SETTINGS", activity)
        self.assertIn("Each OLED pixel emits its own light", strings["display_recommendation_oled"])
        self.assertIn("backlight", strings["display_recommendation_lcd"])
        self.assertIn("local dimming", strings["display_recommendation_miniled"])
        self.assertIn("static E-Ink page", strings["display_recommendation_eink"])
        self.assertIn("PWM dimming", strings["display_warning_oled"])
        self.assertIn("cannot read your panel type", strings["display_general_note"])
        for key in (
            "display_recommendation_oled", "display_recommendation_lcd",
            "display_recommendation_miniled", "display_recommendation_eink",
            "display_recommendation_unknown", "display_warning_oled",
            "display_warning_lcd", "display_warning_miniled",
            "display_warning_eink", "display_warning_unknown",
        ):
            self.assertNotIn("%", strings[key])


    def test_device_model_identification_guide_is_local_and_panel_selection_is_confirmed(self):
        activity = read("src/com/luma/veil/DisplayGuideActivity.java")
        layout = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        ids = {node.attrib.get("{http://schemas.android.com/apk/res/android}id") for node in layout.iter()}
        for view_id in ("@+id/device_model_info", "@+id/device_info_button", "@+id/device_model_help_button"):
            self.assertIn(view_id, ids)
        self.assertIn("Build.MANUFACTURER", activity)
        self.assertIn("Build.MODEL", activity)
        self.assertNotIn("Build.SERIAL", activity)
        self.assertNotIn("Build.getSerial", activity)
        steps = " ".join(strings[key] for key in ("device_model_step_1", "device_model_step_2", "device_model_step_3"))
        self.assertIn("exact Model or Model number", steps)
        self.assertIn("official product or support page", steps)
        self.assertIn("manufacturer\\'s", strings["device_model_step_2"])
        self.assertNotIn("device_model_steps", strings)
        self.assertNotIn("device_model_terms", strings)
        self.assertIn("Never share your IMEI, serial number", strings["device_model_privacy_note"])
        self.assertIn("cannot read your panel type", strings["display_general_note"])


    def test_home_guide_and_settings_are_separate_destinations(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        activities = {
            node.attrib.get(android + "name"): node.attrib.get(android + "exported")
            for node in manifest.find("application").findall("activity")
        }
        self.assertEqual(activities.get("com.luma.veil.MainActivity"), "true")
        self.assertEqual(activities.get("com.luma.veil.DisplayGuideActivity"), "false")
        self.assertEqual(activities.get("com.luma.veil.SettingsActivity"), "false")
        home = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        settings = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        guide = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        home_ids = {node.attrib.get(android + "id") for node in home.iter()}
        settings_ids = {node.attrib.get(android + "id") for node in settings.iter()}
        guide_ids = {node.attrib.get(android + "id") for node in guide.iter()}
        self.assertNotIn("@+id/hex_input", home_ids)
        self.assertNotIn("@+id/display_amoled", home_ids)
        self.assertIn("@+id/hex_input", settings_ids)
        self.assertIn("@+id/opacity_seek_bar", settings_ids)
        self.assertIn("@+id/device_model_info", guide_ids)
        self.assertIn("@+id/display_amoled", guide_ids)
        nav = (APP / "res/layout/navigation_bar.xml").read_text(encoding="utf-8")
        for name in ("nav_home", "nav_guide", "nav_settings"):
            self.assertIn("@+id/" + name, nav)

    def test_logo_artwork_is_centered_with_equal_outer_margins(self):
        android = "{http://schemas.android.com/apk/res/android}"
        launcher = ET.parse(APP / "res/drawable/ic_launcher_foreground.xml").getroot()
        self.assertEqual(launcher.attrib[android + "viewportWidth"], "108")
        self.assertEqual(launcher.attrib[android + "viewportHeight"], "108")
        paths = {node.attrib.get(android + "name"): node.attrib.get(android + "pathData")
                 for node in launcher.findall("path")}
        self.assertEqual(set(paths), {"orb", "veil", "light"})
        self.assertTrue(paths["orb"].startswith("M54,23"))
        self.assertIn("85,54", paths["orb"])
        self.assertIn("54,85", paths["orb"])
        self.assertIn("23,54", paths["orb"])
        self.assertTrue(paths["veil"].startswith("M28,54"))
        self.assertIn("80,54", paths["veil"])
        self.assertIn("54,72", paths["veil"])
        self.assertTrue(paths["light"].startswith("M54,48.8"))

        app_logo = ET.parse(APP / "res/drawable-v21/ic.xml").getroot()
        app_paths = {node.attrib.get(android + "name"): node.attrib.get(android + "pathData")
                     for node in app_logo.findall("path")}
        self.assertTrue(app_paths["orb"].startswith("M24,7"))
        self.assertIn("41,24", app_paths["orb"])
        self.assertIn("24,41", app_paths["orb"])
        self.assertTrue(app_paths["veil"].startswith("M10,24"))


    def test_home_current_settings_shows_strength_then_hex_on_separate_lines(self):
        android = "{http://schemas.android.com/apk/res/android}"
        layout = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        ids = {node.attrib.get(android + "id") for node in layout.iter()}
        self.assertIn("@+id/current_filter_summary", ids)
        self.assertIn("@+id/current_filter_color", ids)
        nodes = list(layout.iter())
        strength_index = next(i for i, node in enumerate(nodes)
                              if node.attrib.get(android + "id") == "@+id/current_filter_summary")
        color_index = next(i for i, node in enumerate(nodes)
                           if node.attrib.get(android + "id") == "@+id/current_filter_color")
        self.assertLess(strength_index, color_index)
        self.assertEqual(strings["home_filter_summary"], "%1$d%% strength")
        self.assertEqual(strings["home_filter_summary_default"], "38% strength")
        self.assertEqual(strings["home_filter_color_default"], "000000")
        self.assertNotIn("·", strings["home_filter_summary"])
        self.assertEqual(strings["home_settings_hint_guide"],
                         "Check your panel guidance in Display guide.")
        self.assertEqual(strings["home_settings_hint_settings"],
                         "Change the filter colour or strength in Settings.")
        nodes = list(layout.iter())
        guide_hint_index = next(i for i, node in enumerate(nodes)
                                if node.attrib.get(android + "id") == "@+id/home_settings_hint_guide")
        settings_hint_index = next(i for i, node in enumerate(nodes)
                                   if node.attrib.get(android + "id") == "@+id/home_settings_hint_settings")
        self.assertLess(guide_hint_index, settings_hint_index)
        activity = read("src/com/luma/veil/MainActivity.java")
        self.assertIn("getString(R.string.home_filter_summary,settings.opacityPercent)", activity)
        self.assertIn("filterColor.setText(settings.hexColor)", activity)

    def test_missing_display_access_replaces_status_block_and_moves_header_up(self):
        android = "{http://schemas.android.com/apk/res/android}"
        layout = ET.parse(APP / "res/layout/activity_main.xml").getroot()
        ids = {node.attrib.get(android + "id") for node in layout.iter()}
        for view_id in ("@+id/permission_card", "@+id/permission_action_button",
                        "@+id/filter_action_button", "@+id/main_content"):
            self.assertIn(view_id, ids)
        for view_id in ("@+id/home_status_heading", "@+id/status_title",
                        "@+id/status_detail"):
            self.assertNotIn(view_id, ids)
        activity = read("src/com/luma/veil/MainActivity.java")
        self.assertNotIn("statusHeading", activity)
        self.assertNotIn("statusTitle", activity)
        self.assertNotIn("statusDetail", activity)
        self.assertNotIn("R.string.status_", activity)
        self.assertIn("permissionCard.setVisibility(hasPermission?View.GONE:View.VISIBLE)", activity)
        self.assertIn("filterActionButton.setVisibility(hasPermission?View.VISIBLE:View.GONE)", activity)
        self.assertIn("mainContent.setPadding(mainContent.getPaddingLeft(),dp(hasPermission?24:12)", activity)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        for name in ("home_status_heading", "status_off_title", "status_off_detail",
                     "status_permission_missing", "status_on_title", "status_on_detail",
                     "status_running_notification_missing"):
            self.assertNotIn(name, strings)
        self.assertEqual(strings["permission_title"], "Display access required")
        self.assertEqual(strings["permission_detail"],
                         "Allow LumaVeil to appear over other apps to apply the screen filter.")
        self.assertEqual(strings["permission_action"], "Allow display access")

    def test_overlay_permission_return_opens_app_settings_only_if_still_denied(self):
        activity = read("src/com/luma/veil/MainActivity.java")
        settings_activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn('STATE_AWAITING_OVERLAY_PERMISSION="awaiting_overlay_permission"', activity)
        self.assertIn("savedInstanceState.getBoolean(STATE_AWAITING_OVERLAY_PERMISSION)", activity)
        self.assertIn("outState.putBoolean(STATE_AWAITING_OVERLAY_PERMISSION,awaitingOverlayPermission)", activity)
        self.assertIn("awaitingOverlayPermission=true", activity)
        self.assertIn("Settings.ACTION_MANAGE_OVERLAY_PERMISSION", activity)
        self.assertIn('Uri.parse("package:"+getPackageName())', activity)
        self.assertIn("catch(RuntimeExceptionerror)", activity)
        self.assertIn("if(awaitingOverlayPermission)", activity)
        self.assertIn("if(!settings.overlayPermissionGranted)navigate(SettingsActivity.class)", activity)
        self.assertNotIn("if(settings.overlayPermissionGranted)navigate(SettingsActivity.class)", activity)
        self.assertIn("syncRunningState()", activity)
        self.assertIn("styleNavigation(navigation,R.id.nav_settings)", settings_activity)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertEqual(strings["toast_overlay_settings_unavailable"],
                         "Android could not open overlay access settings for LumaVeil.")

    def test_runtime_logging_is_limited_to_service_start_and_overlay_recovery_diagnostics(self):
        for path in (APP / "src").rglob("*.java"):
            content = path.read_text(encoding="utf-8")
            if path.name == "OverlayService.java":
                self.assertIn("Log.e(TAG,", content)
                self.assertIn("Log.w(TAG,", content)
            elif path.name == "OverlayCompat.java":
                self.assertIn("Log.e(\"LumaVeilStart\"", content)
            elif path.name == "FilterSettings.java":
                self.assertIn("Log.e(TAG,", content)
            else:
                self.assertNotRegex(content, r"\b(?:android\.util\.)?Log\.(?:v|d|i|w|e|wtf)\s*\(")


    def test_device_model_steps_use_separate_paragraphs_and_remove_name_guide(self):
        android = "{http://schemas.android.com/apk/res/android}"
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        guide = ET.parse(APP / "res/layout/activity_display_guide.xml").getroot()
        guide_text = " ".join(node.attrib.get(android + "text", "") for node in guide.iter())

        step_ids = ("@+id/device_model_step_1", "@+id/device_model_step_2", "@+id/device_model_step_3")
        nodes = list(guide.iter())
        for step_id in step_ids:
            self.assertIn(step_id, {node.attrib.get(android + "id") for node in nodes})
        step_nodes = [
            next(node for node in nodes if node.attrib.get(android + "id") == step_id)
            for step_id in step_ids
        ]
        self.assertEqual(
            [node.attrib.get(android + "text") for node in step_nodes],
            ["@string/device_model_step_1", "@string/device_model_step_2", "@string/device_model_step_3"],
        )
        self.assertGreater(int(step_nodes[1].attrib.get(android + "layout_marginTop", "0").removesuffix("dp")), 0)
        self.assertGreater(int(step_nodes[2].attrib.get(android + "layout_marginTop", "0").removesuffix("dp")), 0)
        self.assertEqual(
            [strings[key] for key in ("device_model_step_1", "device_model_step_2", "device_model_step_3")],
            [
                "1. Open About phone and note the exact Model or Model number (menu wording varies).",
                "2. Check that exact regional variant on the manufacturer\\'s official product or support page.",
                "3. Under Display, confirm OLED/AMOLED, LCD/IPS/TFT, Mini-LED LCD or E-Ink/ePaper before selecting it here.",
            ],
        )
        self.assertNotIn("LTPO is a backplane/refresh technology", strings["display_recommendation_oled"])
        self.assertNotIn("device_model_terms", strings)
        self.assertNotIn("@string/device_model_terms", guide_text)
        self.assertNotIn("NAME GUIDE", " ".join(strings.values()))

    def test_game_compatibility_pause_is_non_intrusive_and_does_not_claim_ban_protection(self):
        android = "{http://schemas.android.com/apk/res/android}"
        layout = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        layout_ids = {node.attrib.get(android + "id") for node in layout.iter()}
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        activity = read("src/com/luma/veil/SettingsActivity.java")
        service = read("src/com/luma/veil/OverlayService.java")
        manifest = read("AndroidManifest.xml")

        self.assertIn("@+id/game_pause_button", layout_ids)
        self.assertIn(
            "findViewById(R.id.game_pause_button).setOnClickListener(view->pauseBeforeGaming())",
            activity,
        )
        pause_method = activity.split("privatevoidpauseBeforeGaming", 1)[1].split("privatevoidopenNotificationSettings", 1)[0]
        self.assertIn("OverlayCompat.stopFilter(this)", pause_method)
        self.assertNotIn("stopService(newIntent(this,OverlayService.class))", pause_method)
        self.assertIn("FLAG_NOT_TOUCHABLE", read("src/com/luma/veil/FilterOverlayController.java"))
        self.assertIn("Free Fire", strings["settings_game_compatibility_detail"])
        self.assertIn("PUBG Mobile", strings["settings_game_compatibility_detail"])
        self.assertIn("BGMI", strings["settings_game_compatibility_detail"])
        self.assertIn("No screen-filter app can promise zero ban risk", strings["settings_game_compatibility_detail"])
        self.assertNotIn("PACKAGE_USAGE_STATS", manifest)
        self.assertIn("com.luma.veil.VolumeSafetyAccessibilityService", manifest)


    def test_quick_settings_tile_is_registered_and_permission_gated(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        tile = next(
            node for node in manifest.find("application").findall("service")
            if node.attrib.get(android + "name") == "com.luma.veil.PauseTileService"
        )
        self.assertEqual(tile.attrib.get(android + "exported"), "true")
        self.assertEqual(tile.attrib.get(android + "permission"), "android.permission.BIND_QUICK_SETTINGS_TILE")
        self.assertEqual(tile.find("intent-filter/action").attrib.get(android + "name"), "android.service.quicksettings.action.QS_TILE")
        self.assertEqual(tile.attrib.get(android + "icon"), "@drawable/ic_qs_lumaveil")
        tile_source = read("src/com/luma/veil/PauseTileService.java")
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("Tile.STATE_ACTIVE", tile_source)
        self.assertIn("Tile.STATE_INACTIVE", tile_source)
        self.assertIn("OverlayCompat.stopFilter(this)", tile_source)
        self.assertIn("settings.withEnabled(true)", tile_source)
        self.assertIn("OverlayCompat.hasPermission(this)", tile_source)
        self.assertIn("OverlayCompat.hasNotificationAccess(this)", tile_source)
        self.assertIn("NotificationManager.IMPORTANCE_NONE", compat)

    def test_lock_screen_keeps_overlay_active_and_exposes_public_stop_notification(self):
        service = read("src/com/luma/veil/OverlayService.java")
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertIn("KeyguardManager", service)
        self.assertIn("isKeyguardLocked()", service)
        self.assertIn("Intent.ACTION_SCREEN_OFF", service)
        self.assertIn("Intent.ACTION_USER_PRESENT", service)
        self.assertIn("privatebooleanisDisplayInteractive()", service)
        self.assertIn("if(!isDisplayInteractive()||settings.opacityPercent==0)", service)
        self.assertIn("showOrUpdateFilter(settings)", service)
        self.assertIn("booleanlocked=!isDisplayInteractive()||isKeyguardShowing()", service)
        self.assertIn("if(!removeFilterWindow())", service)
        self.assertIn("updateNotification(locked)", service)
        self.assertIn("Notification.VISIBILITY_PUBLIC", service)
        self.assertIn("builder.setVisibility(Notification.VISIBILITY_PUBLIC)", service)
        self.assertNotIn("channel.setLockscreenVisibility", service)
        self.assertIn("ACTION_STOP", service)
        self.assertEqual(strings["notification_locked_text"], "The filter is active on the lock screen.")
        self.assertIn("builder.addAction(0,getString(R.string.action_turn_off),stopService)", service)
        self.assertEqual(strings["notification_text"], "Filter active.")
        activity = read("src/com/luma/veil/MainActivity.java")
        self.assertIn("if(!OverlayCompat.hasNotificationAccess(this))", activity)
        self.assertIn("grantResults[0]!=PackageManager.PERMISSION_GRANTED){", activity)
        self.assertIn("return;}startFilter(readCurrentSettings())", activity)


    def test_manual_stop_broadcast_runs_overlay_cleanup_before_service_shutdown(self):
        service = read("src/com/luma/veil/OverlayService.java")
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("filter.addAction(ACTION_STOP)", service)
        self.assertIn("if(ACTION_STOP.equals(action)){handleManualStop();return;}", service)
        stop = service.split("privatevoidhandleManualStop", 1)[1].split("privatevoidscheduleRecovery", 1)[0]
        self.assertIn("FilterSettings.setEnabled(this,false)", stop)
        self.assertIn("if(!removeFilterWindow())", stop)
        self.assertIn("scheduleRecovery(", stop)
        self.assertIn("stopSelf()", stop)
        self.assertIn("Intentstop=newIntent(OverlayService.ACTION_STOP)", compat)
        self.assertIn("context.sendBroadcast(stop)", compat)
        request_stop = compat.split("publicstaticvoidrequestServiceStop", 1)[1].split("publicstaticFilterSettingsstopFilter", 1)[0]
        self.assertNotIn("notifyStateChanged(context)", request_stop)
        stop_filter = compat.split("publicstaticFilterSettingsstopFilter", 1)[1].split("publicstaticvoidnotifyStateChanged", 1)[0]
        self.assertIn("notifyStateChanged(context)", stop_filter)
        self.assertIn("publicstaticvoidrequestServiceStop(Contextcontext)", compat)
        self.assertIn("requestServiceStop(context)", compat)
        main = read("src/com/luma/veil/MainActivity.java")
        settings = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("if(!granted)OverlayCompat.requestServiceStop(this)", main)
        self.assertIn("if(!granted)OverlayCompat.requestServiceStop(this)", settings)
        self.assertNotIn("context.stopService(newIntent(context,OverlayService.class))", compat)

    def test_overlay_removal_failure_retries_even_after_manual_off(self):
        service = read("src/com/luma/veil/OverlayService.java")
        recovery = service.split("privatefinalRunnablerecoveryRunnable", 1)[1].split("privatefinalBroadcastReceiver", 1)[0]
        self.assertIn("if(!settings.overlayPermissionGranted||!settings.enabled)", recovery)
        self.assertIn("if(!removeFilterWindow())", recovery)
        self.assertIn("scheduleRecovery(", recovery)
        on_start = service.split("publicintonStartCommand", 1)[1].split("privateFilterSettingssyncOverlayPermission", 1)[0]
        stop = on_start.split("if(ACTION_STOP.equals(action))", 1)[1].split("FilterSettingssettings=syncOverlayPermission()", 1)[0]
        self.assertIn("FilterSettings.setEnabled(this,false)", stop)
        self.assertIn("returnSTART_STICKY", stop)
        self.assertIn("removeFilterWindow()", stop)

    def test_all_stop_controls_share_one_json_state_refresh_path(self):
        compat = read("src/com/luma/veil/OverlayCompat.java")
        main = read("src/com/luma/veil/MainActivity.java")
        settings = read("src/com/luma/veil/SettingsActivity.java")
        tile = read("src/com/luma/veil/PauseTileService.java")
        service = read("src/com/luma/veil/OverlayService.java")
        filter_settings = read("src/com/luma/veil/FilterSettings.java")
        self.assertIn("FilterSettings.setEnabled(context,false)", compat)
        self.assertIn("stop.setPackage(context.getPackageName())", compat)
        self.assertIn("context.sendBroadcast(stop)", compat)
        self.assertIn("context.sendBroadcast(changed)", compat)
        self.assertIn("TileService.requestListeningState", compat)
        self.assertIn('FILE="luma-veil.json"', filter_settings)
        self.assertIn("OverlayCompat.stopFilter(this)", main)
        self.assertIn("OverlayCompat.stopFilter(this)", settings)
        self.assertIn("OverlayCompat.stopFilter(this)", tile)
        self.assertIn("if(!removeFilterWindow())", service)
        self.assertIn("publishState(settings);stopSelf(startId);returnSTART_NOT_STICKY", service)

    def test_quick_settings_tile_requests_refresh_after_external_stop(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        tile = next(
            node for node in manifest.find("application").findall("service")
            if node.attrib.get(android + "name") == "com.luma.veil.PauseTileService"
        )
        metadata = {node.attrib.get(android + "name"): node.attrib.get(android + "value") for node in tile.findall("meta-data")}
        self.assertEqual(metadata.get("android.service.quicksettings.ACTIVE_TILE"), "true")
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("Api24.requestTileRefresh(context)", compat)
        self.assertIn("newComponentName(context,PauseTileService.class)", compat)

    def test_settings_targets_lock_screen_notification_controls_and_reports_channel_state(self):
        android = "{http://schemas.android.com/apk/res/android}"
        layout = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        ids = {node.attrib.get(android + "id") for node in layout.iter()}
        self.assertIn("@+id/notification_settings_button", ids)
        self.assertIn("@+id/lock_screen_notification_status", ids)
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("R.id.notification_settings_button", activity)
        self.assertIn("Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS", activity)
        self.assertIn("Settings.EXTRA_CHANNEL_ID", activity)
        self.assertIn("Settings.EXTRA_CHANNEL_FILTER_LIST", activity)
        self.assertIn("putStringArrayListExtra(Settings.EXTRA_CHANNEL_FILTER_LIST,channelFilters)", activity)
        self.assertNotIn("newString[]{NotificationChannel.EDIT_LOCKED_DEVICE}", activity)
        self.assertIn("NotificationChannel.EDIT_LOCKED_DEVICE", activity)
        self.assertIn("updateLockScreenNotificationStatus()", activity)
        self.assertIn("channel.getLockscreenVisibility()", activity)
        self.assertIn("Notification.VISIBILITY_SECRET", activity)
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("Notification.VISIBILITY_PUBLIC", service)
        self.assertIn("builder.setVisibility(Notification.VISIBILITY_PUBLIC)", service)
        self.assertNotIn("channel.setLockscreenVisibility", service)
        self.assertIn("Notification.FOREGROUND_SERVICE_IMMEDIATE", service)
        self.assertIn("OverlayService.resolveNotificationChannelId(this)", activity)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertIn("ongoing notification with a Turn off action", strings["settings_lock_screen_detail"])
        self.assertEqual(strings["notification_locked_text"], "The filter is active on the lock screen.")
        self.assertIn("LumaVeil", strings["lock_screen_status_ready"])


    def test_volume_key_safety_shortcut_is_opt_in_and_accepts_lock_screen_holds(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        service_node = next(
            node for node in manifest.find("application").findall("service")
            if node.attrib.get(android + "name") == "com.luma.veil.VolumeSafetyAccessibilityService"
        )
        self.assertEqual(service_node.attrib.get(android + "permission"), "android.permission.BIND_ACCESSIBILITY_SERVICE")
        self.assertEqual(service_node.attrib.get(android + "exported"), "true")
        config = ET.parse(APP / "res/xml/volume_safety_accessibility.xml").getroot()
        self.assertEqual(config.attrib.get(android + "canRequestFilterKeyEvents"), "true")
        self.assertEqual(config.attrib.get(android + "canRetrieveWindowContent"), "false")
        self.assertIn("flagRequestFilterKeyEvents", config.attrib.get(android + "accessibilityFlags", ""))
        source = read("src/com/luma/veil/VolumeSafetyAccessibilityService.java")
        self.assertIn("KeyEvent.KEYCODE_VOLUME_UP", source)
        self.assertIn("KeyEvent.KEYCODE_VOLUME_DOWN", source)
        self.assertIn("handler.postDelayed(stopOnHold,HOLD_MS)", source)
        self.assertNotIn("KeyguardManager", source)
        self.assertNotIn("isKeyguardLocked()", source)
        self.assertIn("FilterSettings.load(this).enabled", source)
        self.assertIn("OverlayCompat.stopFilter(this)", source)
        self.assertIn("returnfalse", source)
        activity = read("src/com/luma/veil/SettingsActivity.java")
        self.assertIn("Settings.ACTION_ACCESSIBILITY_SETTINGS", activity)
        self.assertIn("showVolumeShortcutDisclosure()", activity)
        settings_layout = ET.parse(APP / "res/layout/activity_settings.xml").getroot()
        ids = {node.attrib.get(android + "id") for node in settings_layout.iter()}
        self.assertIn("@+id/volume_shortcut_button", ids)
        self.assertIn("@+id/volume_shortcut_status", ids)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertIn("lock screen is showing", strings["volume_shortcut_detail"])
        self.assertIn("enable this service yourself", strings["volume_shortcut_dialog_detail"].lower())

    def test_explicit_apply_enables_filter_but_sticky_restart_requires_saved_on_state(self):
        source = read("src/com/luma/veil/OverlayService.java")
        start = source.split("publicintonStartCommand", 1)[1].split("privateFilterSettingssyncOverlayPermission", 1)[0]
        self.assertIn("Stringaction=intent==null?null:intent.getAction()", start)
        self.assertIn("if(ACTION_STOP.equals(action))", start)
        self.assertIn("if(!settings.overlayPermissionGranted)", start)
        self.assertIn("if(ACTION_APPLY.equals(action)){settings=settings.withEnabled(true).withServiceStatus(FilterSettings.SERVICE_STARTING);settings.save(this);}", start)
        self.assertIn("elseif(!settings.enabled)", start)
        permission_guard = start.split("if(ACTION_APPLY.equals(action))", 1)[0]
        self.assertNotIn("||!settings.enabled", permission_guard)
        self.assertIn("returnSTART_STICKY", start.split("try{startAsForeground", 1)[1])

    def test_failed_overlay_removal_retains_attached_view_reference(self):
        source = read("src/com/luma/veil/FilterOverlayController.java")
        removal = source.split("privatestaticbooleanremoveWindow()", 1)[1]
        self.assertIn("Viewold=filterView", removal)
        self.assertNotIn("filterView=null;try", removal)
        self.assertIn("if(!attached)", removal)
        self.assertIn("returnfalse", removal)
        self.assertIn("old.isAttachedToWindow()", removal)

    def test_overlay_retries_transient_failures_without_clearing_the_saved_running_flag(self):
        source = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("RECOVERY_DELAYS", source)
        self.assertIn("mainHandler.postDelayed(recoveryRunnable,delay)", source)
        self.assertIn("Filter operation failed; retrying without changing the saved running state.", source)
        self.assertNotIn("stopAfterFailure", source)
        recovery = source.split("privatevoidscheduleRecovery", 1)[1].split("privatevoidcancelRecovery", 1)[0]
        self.assertNotIn("withEnabled(false)", recovery)
        start = source.split("publicintonStartCommand", 1)[1].split("privateFilterSettingssyncOverlayPermission", 1)[0]
        recovery_start = start.split("try{startAsForeground", 1)[1]
        self.assertIn("returnSTART_STICKY", recovery_start)
        self.assertNotIn("returnSTART_NOT_STICKY", recovery_start)
        self.assertIn("returnSTART_NOT_STICKY", start.split("try{startAsForeground", 1)[0])

    def test_screen_state_reconciliation_uses_power_keyguard_and_system_events(self):
        source = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("PowerManager", source)
        self.assertIn("manager.isInteractive()", source)
        self.assertIn("isKeyguardShowing()", source)
        self.assertIn("Intent.ACTION_SCREEN_OFF", source)
        self.assertIn("Intent.ACTION_SCREEN_ON", source)
        self.assertIn("Intent.ACTION_USER_PRESENT", source)
        self.assertIn("refreshFromSystem()", source)
        self.assertIn("if(!isDisplayInteractive()||settings.opacityPercent==0)", source)
        self.assertIn("booleanlocked=!isDisplayInteractive()||isKeyguardShowing()", source)
        self.assertIn("manager.isScreenOn()", source)

    def test_home_settings_and_tile_never_clear_saved_on_after_transient_start_rejection(self):
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("publicstaticbooleanstartService(Contextcontext,Intentintent)", compat)
        self.assertIn("returnfalse", compat)
        self.assertIn("Savedrunningstateisunchanged.", compat)
        main = read("src/com/luma/veil/MainActivity.java")
        main_ensure = main.split("privateFilterSettingsensureRunningService", 1)[1].split("privatevoidrefreshStatus", 1)[0]
        main_start = main.split("privatevoidstartFilter", 1)[1].split("privatevoidstopFilter", 1)[0]
        self.assertNotIn("withEnabled(false)", main_ensure)
        self.assertNotIn("setEnabled(this,false)", main_start)
        self.assertNotIn("R.string.status_start_pending", main)
        refresh_status = main.split("privatevoidrefreshStatus", 1)[1].split("privateintdp", 1)[0]
        self.assertIn("filterActionButton.setText(enabled?R.string.action_turn_off:R.string.action_turn_on)", refresh_status)
        self.assertNotIn("statusHeading", main)
        self.assertNotIn("statusTitle", main)
        self.assertNotIn("statusDetail", main)
        self.assertIn("OverlayCompat.hasNotificationAccess(this)", main)
        refresh = main.split("privatevoidrefreshUiFromSettings", 1)[1].split("privatevoidsyncRunningState", 1)[0]
        self.assertNotIn("serviceStartFailed", main)
        start = main.split("privatevoidstartFilter", 1)[1].split("privatevoidstopFilter", 1)[0]
        self.assertIn("FilterSettingsnext=current.withEnabled(true)", start)
        self.assertIn("next.save(this);refreshStatus(next);booleanstarted=startOverlayService(OverlayService.ACTION_APPLY)", start)
        settings = read("src/com/luma/veil/SettingsActivity.java")
        settings_ensure = settings.split("privateFilterSettingsensureRunningService", 1)[1].split("privatevoidrefreshRunningService", 1)[0]
        self.assertNotIn("withEnabled(false)", settings_ensure)
        tile = read("src/com/luma/veil/PauseTileService.java")
        self.assertNotIn("next.withEnabled(false).save(this)", tile)
        self.assertIn("booleanstartAccepted=OverlayCompat.startService", tile)
        strings_root = ET.parse(APP / "res/values/strings.xml").getroot()
        strings = {node.attrib["name"]: node.text for node in strings_root.findall("string")}
        self.assertNotIn("status_start_pending_title", strings)
        self.assertNotIn("status_start_pending_detail", strings)
        self.assertIn("reopen Home to retry", strings["toast_start_failed"])

    def test_notification_open_rechecks_and_restores_saved_running_service(self):
        activity = read("src/com/luma/veil/MainActivity.java")
        on_new_intent = activity.split("protectedvoidonNewIntent", 1)[1].split("privatevoidregisterStateReceiver", 1)[0]
        self.assertIn("syncRunningState()", on_new_intent)
        self.assertIn("ensureRunningService(readCurrentSettings())", activity)


    def test_service_teardown_preserves_json_running_state_unless_user_stopped_it(self):
        source = read("src/com/luma/veil/OverlayService.java")
        teardown = source.split("@OverridepublicvoidonDestroy()", 1)[1].split("@OverridepublicIBinder", 1)[0]
        self.assertNotIn("withEnabled(false)", teardown)
        self.assertNotIn("settings.save(this)", teardown)
        self.assertIn("returnSTART_STICKY", source)
        compat = read("src/com/luma/veil/OverlayCompat.java")
        self.assertIn("FilterSettings.setEnabled(context,false)", compat)
        self.assertIn("stop.setPackage(context.getPackageName())", compat)
        self.assertIn("context.sendBroadcast(stop)", compat)


    def test_json_tracks_desired_filter_state_separately_from_actual_service_runtime(self):
        source = read("src/com/luma/veil/FilterSettings.java")
        self.assertIn('R="R",DT="DT",RS="RS"', source)
        self.assertIn("publicfinalStringserviceStatus", source)
        self.assertIn("publicfinalbooleanserviceRunning", source)
        self.assertIn("SERVICE_RUNNING_LOCKED", source)
        self.assertIn("SERVICE_STOPPED.equals(status)", source)
        self.assertIn("withServiceStatus(Stringstatus)", source)
        self.assertIn("json.put(RS,serviceStatus)", source)
        self.assertIn("json.length()!=6", source)

    def test_swiping_home_task_keeps_service_started_and_reconciles_saved_json(self):
        android = "{http://schemas.android.com/apk/res/android}"
        manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
        service_node = next(
            node for node in manifest.find("application").findall("service")
            if node.attrib.get(android + "name") == "com.luma.veil.OverlayService"
        )
        self.assertEqual(service_node.attrib.get(android + "stopWithTask"), "false")
        service = read("src/com/luma/veil/OverlayService.java")
        self.assertIn("publicvoidonTaskRemoved(IntentrootIntent)", service)
        self.assertIn("App task removed; reconciling the foreground service from the saved JSON state.", service)
        task_removed = service.split("publicvoidonTaskRemoved", 1)[1].split("@OverridepublicvoidonDestroy", 1)[0]
        self.assertIn("syncOverlayPermission()", task_removed)
        self.assertIn("if(!settings.enabled||!settings.overlayPermissionGranted)", task_removed)
        self.assertIn("refreshWindows(settings)", task_removed)
        self.assertIn("returnSTART_STICKY", service)

    def test_home_and_settings_restart_saved_on_when_json_runtime_status_is_not_running(self):
        main = read("src/com/luma/veil/MainActivity.java")
        ensure = main.split("privateFilterSettingsensureRunningService", 1)[1].split("privatevoidrefreshStatus", 1)[0]
        self.assertIn("if(!settings.isServiceRunning())", ensure)
        self.assertIn("withServiceStatus(FilterSettings.SERVICE_STARTING)", ensure)
        self.assertIn("OverlayService.ACTION_REFRESH", ensure)
        settings = read("src/com/luma/veil/SettingsActivity.java")
        settings_ensure = settings.split("privateFilterSettingsensureRunningService", 1)[1].split("privatevoidrefreshRunningService", 1)[0]
        self.assertIn("if(!settings.isServiceRunning())", settings_ensure)
        self.assertIn("withServiceStatus(FilterSettings.SERVICE_STARTING)", settings_ensure)
        self.assertIn("settings.isServiceRunning()", main)


if __name__ == "__main__":
    unittest.main()
