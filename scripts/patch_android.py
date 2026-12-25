"""Patches the freshly generated Capacitor Android project.

 1. permissions (notifications, exact alarms, boot)
 2. home-screen widget, app icon, splash, notification icon (java + resources + manifest receiver)
 3. fixed signing key so every new APK can be installed over the old one
"""
import json, os, re, shutil, sys

root = os.getcwd()
cfg = json.load(open(os.path.join(root, "capacitor.config.json"), encoding="utf-8"))
app_id = cfg["appId"]
main = os.path.join(root, "android", "app", "src", "main")
manifest_path = os.path.join(main, "AndroidManifest.xml")
gradle_path = os.path.join(root, "android", "app", "build.gradle")
java_dir = os.path.join(main, "java", *app_id.split("."))

def fail(msg):
    print("PATCH ERROR:", msg)
    sys.exit(1)

for p in (manifest_path, gradle_path):
    if not os.path.isfile(p):
        fail("missing " + p)
if not os.path.isdir(java_dir):
    fail("missing java dir " + java_dir)
if not os.path.isfile(os.path.join(root, "signing", "debug.keystore")):
    fail("signing/debug.keystore not found")

# ---- 1+2: manifest
m = open(manifest_path, encoding="utf-8").read()
perms = [
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.SCHEDULE_EXACT_ALARM",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.USE_BIOMETRIC",
]
add = ""
for p in perms:
    if p not in m:
        add += '    <uses-permission android:name="%s"/>\n' % p
if "</manifest>" not in m or "</application>" not in m:
    fail("unexpected AndroidManifest.xml")
m = m.replace("</manifest>", add + "</manifest>", 1)
if ".SavingWidget" not in m:
    receiver = (
        '        <receiver android:name=".SavingWidget" android:label="365 Saving" android:exported="true">\n'
        '            <intent-filter>\n'
        '                <action android:name="android.appwidget.action.APPWIDGET_UPDATE"/>\n'
        '            </intent-filter>\n'
        '            <meta-data android:name="android.appwidget.provider" android:resource="@xml/saving_widget_info"/>\n'
        '        </receiver>\n'
    )
    m = m.replace("</application>", receiver + "    </application>", 1)
open(manifest_path, "w", encoding="utf-8").write(m)

# ---- widget files
for f in os.listdir(os.path.join(root, "native", "java")):
    shutil.copy(os.path.join(root, "native", "java", f), os.path.join(java_dir, f))
# layouts, drawables, xml, app icons, splash images, colours
shutil.copytree(os.path.join(root, "native", "res"), os.path.join(main, "res"), dirs_exist_ok=True)
for must in ("mipmap-xxxhdpi/ic_launcher.png", "mipmap-xxxhdpi/ic_launcher_foreground.png",
             "drawable/splash.png", "drawable/ic_stat_saving.xml", "layout/widget_saving.xml",
             "xml/saving_widget_info.xml", "values/ic_launcher_background.xml"):
    if not os.path.isfile(os.path.join(main, "res", must)):
        fail("resource missing after copy: " + must)

# the java files must live in the app's package
for f in os.listdir(java_dir):
    if f.endswith(".java"):
        src = open(os.path.join(java_dir, f), encoding="utf-8").read()
        if not src.startswith("package " + app_id + ";"):
            fail(f + " has the wrong package, expected " + app_id)

# ---- 3: fixed signing key for the debug build
g = open(gradle_path, encoding="utf-8").read()
if "signing/debug.keystore" not in g:
    block = (
        "android {\n"
        "    signingConfigs {\n"
        "        debug {\n"
        '            storeFile file("${rootProject.projectDir}/../signing/debug.keystore")\n'
        '            storePassword "android"\n'
        '            keyAlias "androiddebugkey"\n'
        '            keyPassword "android"\n'
        "        }\n"
        "    }\n"
    )
    g2, n = re.subn(r"^android\s*\{\s*\n", lambda _m: block, g, count=1, flags=re.M)
    if n != 1:
        fail("could not find the android { block in build.gradle")
    open(gradle_path, "w", encoding="utf-8").write(g2)

# ---- also use the same key as the default debug keystore (belt and braces)
home_android = os.path.join(os.path.expanduser("~"), ".android")
os.makedirs(home_android, exist_ok=True)
shutil.copy(os.path.join(root, "signing", "debug.keystore"), os.path.join(home_android, "debug.keystore"))

print("Android project patched OK for", app_id)
