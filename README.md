# LumaVeil

LumaVeil is an Android screen filter designed for more comfortable viewing in dim environments.

## Features

- System-wide, non-interactive colour overlay across apps.
- Built-in Dim Light and Blue Light Filter modes, plus Warm, Amber, Rose, Sunset, Tungsten and Bean Green fixed colour presets and optional custom HEX colours.
- Adjustable filter strength with quick on/off controls.
- Display guidance for OLED/AMOLED, LCD/IPS/TFT, Mini-LED LCD and E-Ink/ePaper panels.
- Device-model and regional-variant checks to help identify the correct display technology.
- Panel-specific guidance covering pixel emission, LCD backlights, PWM and low-brightness limitations.
- Dark-room recommendation with an optional `#000000` tint and gradual strength adjustment.
- One-tap Quick Settings tile and lock-screen notification action to pause the filter before games.
- Optional Volume Up/Down long-press safety shortcut, enabled explicitly through Android Accessibility settings and available while the screen is on, including at the lock screen.
- Overlay recovery after system process reclamation and retry handling for temporary window failures without clearing the saved running state.
- The colour overlay remains active while the display is awake, including on supported lock screens. It is removed while the display sleeps and restored as soon as the display wakes, without requiring Accessibility.

## Built-in filter limit

- Filter strength is capped at **80%**. The app clamps higher values to this maximum when settings are saved or loaded.
- The 80% cap is an application limit, not a medical recommendation or a guarantee of eye comfort. Choose a level that keeps content readable and turn the filter off if viewing feels uncomfortable.

## Permissions

- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Required to show the colour overlay over apps and on supported, awake lock screens. Android asks the user to grant this special app access in system settings. It can be revoked at any time; without it, the overlay cannot run. No Accessibility access is needed for the normal screen filter.
- **Notifications (`POST_NOTIFICATIONS`, Android 13+):** Required by LumaVeil's start flow so the running filter can provide its ongoing notification and quick **Turn off** action. On older Android versions, app notifications must still be enabled.
- **Foreground service (`FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`):** Declared for the user-started filter service and its ongoing notification. These are Android manifest permissions, not extra runtime prompts.
- **Quick Settings tile (`BIND_QUICK_SETTINGS_TILE`):** Android protects the tile service with this system binding permission. The user adds the LumaVeil tile from the Quick Settings edit screen; no separate permission prompt is required.
- **Optional Accessibility service (`BIND_ACCESSIBILITY_SERVICE`):** Required only for the Volume Up/Down hold shortcut. Android requires the user to enable LumaVeil in Accessibility settings after reading the in-app disclosure; an app cannot grant this access through a normal runtime permission dialog. The service listens for volume-key events only and does not read screen content.

Lock-screen notification display and actions remain subject to the phone's lock-screen notification settings and privacy controls. The app upgrades its own default low-priority channel to a silent default-priority channel, while preserving a legacy channel that the user explicitly blocked or hid. Settings provides a channel-level shortcut to Android's locked-device notification controls and reports the app permission, channel state and channel lock-screen visibility. Android can still hide all notifications through device-wide privacy settings. A system force-stop is different from a normal process reclaim: Android does not automatically restart a force-stopped app.
