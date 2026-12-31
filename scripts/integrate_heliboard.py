#!/usr/bin/env python3
"""Overlay Ada Flow's offline voice input onto the upstream HeliBoard IME."""
from pathlib import Path
import re
import shutil
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: integrate_heliboard.py /path/to/HeliBoard")

root = Path(sys.argv[1]).resolve()
repo = Path(__file__).resolve().parents[1]
app_src = repo / "app" / "src" / "main"
hb_app = root / "app"

# Reuse the complete, already implemented Ada Flow voice/model pipeline.
dst_java = hb_app / "src/main/java/app/adaflow"
dst_java.mkdir(parents=True, exist_ok=True)
for source in (app_src / "java/app/adaflow").glob("*.kt"):
    shutil.copy2(source, dst_java / source.name)

for relative in (
    "res/drawable/ic_ada_flow.xml",
    "res/xml/accessibility_service.xml",
):
    source = app_src / relative
    destination = hb_app / "src/main" / relative
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, destination)

# The native TinyASR shared library is built separately by the workflow and
# packaged from jniLibs; copy its CMake inputs and Rust static library.
native_dst = hb_app / "src/main/cpp"
native_dst.mkdir(parents=True, exist_ok=True)
shutil.copytree(app_src / "cpp", native_dst, dirs_exist_ok=True)

# Bridge dictation through HeliBoard's RichInputConnection so its composition cache
# stays synchronized with the text field while TinyASR streams partial results.
bridge_path = hb_app / "src/main/java/helium314/keyboard/latin/AdaVoiceBridge.kt"
bridge_path.write_text("""package helium314.keyboard.latin

/** Keeps HeliBoard's internal composing-text cache synchronized with voice input. */
object AdaVoiceBridge {
    @JvmStatic fun finishComposingText(ime: LatinIME) {
        ime.mInputLogic.mConnection.finishComposingText()
    }

    @JvmStatic fun setComposingText(ime: LatinIME, text: String) {
        ime.mInputLogic.mConnection.setComposingText(text, 1)
    }

    @JvmStatic fun commitText(ime: LatinIME, text: String) {
        ime.mInputLogic.mConnection.commitText(text, 1)
    }
}
""", encoding="utf-8")

# Add the setup screen and Ada services while retaining HeliBoard's own IME.
manifest_path = hb_app / "src/main/AndroidManifest.xml"
manifest = manifest_path.read_text(encoding="utf-8")
manifest = manifest.replace(
    '<uses-permission android:name="android.permission.VIBRATE" />',
    '<uses-permission android:name="android.permission.VIBRATE" />\n'
    '    <uses-permission android:name="android.permission.RECORD_AUDIO" />\n'
    '    <uses-permission android:name="android.permission.INTERNET" />\n'
    '    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />\n'
    '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />\n'
    '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />\n'
    '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n'
    '    <uses-feature android:name="android.hardware.microphone" android:required="false" />'
)
manifest = manifest.replace(
    'android:label="@string/english_ime_name"',
    'android:label="Ada Flow"',
    1
).replace(
    'android:icon="@mipmap/ic_launcher"',
    'android:icon="@drawable/ic_ada_flow"',
    1
).replace(
    'android:roundIcon="@mipmap/ic_launcher_round"',
    'android:roundIcon="@drawable/ic_ada_flow"',
    1
)
# Give the IME service a clear user-facing name.
manifest = manifest.replace(
    '<service android:name="LatinIME"\n                android:label="@string/english_ime_name"',
    '<service android:name="LatinIME"\n                android:label="Ada Flow Keyboard"'
)

# HeliBoard's SettingsActivity remains available from its own settings flow,
# but Ada Flow is the single launcher entry.
settings_start = manifest.find('<activity android:name="helium314.keyboard.settings.SettingsActivity"')
if settings_start >= 0:
    settings_end = manifest.find('</activity>', settings_start)
    if settings_end >= 0:
        block = manifest[settings_start:settings_end]
        block = re.sub(
            r'\s*<intent-filter>\s*<action android:name="android.intent.action.MAIN"\s*/>\s*'
            r'<category android:name="android.intent.category.LAUNCHER"\s*/>\s*</intent-filter>',
            '',
            block,
            count=1
        )
        manifest = manifest[:settings_start] + block + manifest[settings_end:]

activity_and_services = """
        <activity android:name="app.adaflow.MainActivity"
            android:label="Ada Flow"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <service android:name="app.adaflow.VoiceOverlayService"
            android:exported="false"
            android:foregroundServiceType="microphone" />
        <service android:name="app.adaflow.FlowAccessibilityService"
            android:label="Ada Flow text insertion"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service" />
        </service>
"""
if 'android:name="app.adaflow.MainActivity"' not in manifest:
    manifest = manifest.replace("    </application>", activity_and_services + "    </application>")
manifest_path.write_text(manifest, encoding="utf-8")

# The copied accessibility-service XML references this localized description.
strings_path = hb_app / "src/main/res/values/strings.xml"
strings = strings_path.read_text(encoding="utf-8")
if 'name="accessibility_description"' not in strings:
    strings = strings.replace(
        "</resources>",
        '    <string name="accessibility_description">Allow Ada Flow to insert dictated text into the focused field.</string>\n</resources>'
    )
    strings_path.write_text(strings, encoding="utf-8")

# Rebrand the package while keeping HeliBoard's namespace and resources intact.
gradle_path = hb_app / "build.gradle.kts"
gradle = gradle_path.read_text(encoding="utf-8")
gradle = gradle.replace('applicationId = "helium314.keyboard"', 'applicationId = "app.adaflow"')
gradle = gradle.replace('minSdk = 21', 'minSdk = 26')
gradle = gradle.replace('versionCode = 4301', 'versionCode = 2')
gradle = gradle.replace('versionName = "4.3-beta2"', 'versionName = "0.2.0"')
gradle = gradle.replace(
    'abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))',
    'abiFilters.addAll(listOf("arm64-v8a"))'
)
gradle = gradle.replace('            applicationIdSuffix = ".debug"\n', '')
if 'androidx.activity:activity-compose' not in gradle:
    gradle = gradle.replace(
        '    implementation("androidx.core:core-ktx:1.17.0")',
        '    implementation("androidx.core:core-ktx:1.17.0")\n'
        '    implementation("androidx.activity:activity-compose:1.10.0")\n'
        '    implementation("androidx.compose.material:material-icons-extended")\n'
        '    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")'
    )
gradle_path.write_text(gradle, encoding="utf-8")

# Add the microphone bar above HeliBoard's real keyboard view. Text is written
# through the active IME InputConnection, not clipboard or Accessibility.
latin_path = hb_app / "src/main/java/helium314/keyboard/latin/LatinIME.java"
latin = latin_path.read_text(encoding="utf-8")
field_anchor = '    private final ClipboardHistoryManager mClipboardHistoryManager = new ClipboardHistoryManager(this);'
if 'mAdaVoiceBar' not in latin:
    latin = latin.replace(
        field_anchor,
        field_anchor + '\n    private app.adaflow.AdaVoiceBar mAdaVoiceBar;'
    )
old_view = '        return mKeyboardSwitcher.onCreateInputView(KtxKt.getDisplayContext(this), mIsHardwareAcceleratedDrawingEnabled);'
new_view = (
    '        View keyboard = mKeyboardSwitcher.onCreateInputView(KtxKt.getDisplayContext(this), mIsHardwareAcceleratedDrawingEnabled);\n'
    '        mAdaVoiceBar = new app.adaflow.AdaVoiceBar(this);\n'
    '        return mAdaVoiceBar.wrap(keyboard);'
)
if old_view not in latin and 'mAdaVoiceBar.wrap(keyboard)' not in latin:
    raise SystemExit("Could not locate LatinIME.onCreateInputView insertion point")
latin = latin.replace(old_view, new_view)
finish_anchor = '    public void onFinishInputView(final boolean finishingInput) {'
if finish_anchor in latin and 'mAdaVoiceBar.stop();' not in latin:
    latin = latin.replace(
        finish_anchor,
        finish_anchor + '\n        if (mAdaVoiceBar != null) mAdaVoiceBar.stop();'
    )
latin_path.write_text(latin, encoding="utf-8")

print("Ada Flow voice pipeline integrated into HeliBoard source.")
