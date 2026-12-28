#!/usr/bin/env python3
"""The author's other apps really installed on the running emulator, from the buttons of
Settings > About > My other apps, as a user does it: Install, the question with the size,
Install again, Android's own question, then the app is installed and offered as Open.

Adapted from tools/ci/apps-test.py of IndexNotes. Usage: other-apps-test.py <Lisio APK> [names of the apps; all of them by default]
"""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

LISIO = "org.grakovne.lissen.access.preview"
ACTIVITY = "org.grakovne.lissen.ui.activity.AppActivity"

APPS = {
    "IndexNotes": "fr.tzimmer.indexnotes",
    "XFiles": "io.github.thomaszimmer13.xfiles",
    "JellyAccess": "com.tzimmer.jellyaccess",
}


def adb(*args):
    """What the command prints; nothing if the emulator, too slow, does not answer."""
    try:
        return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=180).stdout
    except subprocess.TimeoutExpired:
        print("No answer:", *args[:4])
        return ""


def installed(package):
    found = re.search(r"versionName=(.+)", adb("shell", "dumpsys", "package", package))
    return found.group(1).strip() if found else None


def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    try:
        return ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
    except ET.ParseError:
        return ET.Element("hierarchy")


def texts(root):
    return [t for n in root.iter("node") for t in (n.get("text"), n.get("content-desc")) if t]


def find(root, text=None, desc=None, rid=None, pkg=None):
    """The first node matching every pattern given (full match)."""
    for node in root.iter("node"):
        if text is not None and not re.fullmatch(text, node.get("text") or ""):
            continue
        if desc is not None and not re.fullmatch(desc, node.get("content-desc") or ""):
            continue
        if rid is not None and not re.fullmatch(rid, node.get("resource-id") or ""):
            continue
        if pkg is not None and not re.fullmatch(pkg, node.get("package") or ""):
            continue
        return node
    return None


def wait_for(seconds, quiet=False, **patterns):
    end = time.time() + seconds
    root = ET.Element("hierarchy")
    while time.time() < end:
        root = screen()
        node = find(root, **patterns)
        if node is not None:
            return node
        time.sleep(1)
    if not quiet:
        print(f"Not found: {patterns}\nOn the screen: {texts(root)}")
    return None


def tap(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def scroll_to(swipes=30, **patterns):
    """The node, looked for further and further down the settings."""
    for _ in range(swipes):
        node = wait_for(3, quiet=True, **patterns)
        if node is not None:
            return node
        adb("shell", "input", "swipe", "540", "1700", "540", "1000", "500")
    return wait_for(3, **patterns)


def fail(why):
    print(why)
    print(adb("logcat", "-d", "-t", "200"))
    sys.exit(1)


def open_settings():
    """Lisio, from its start, signed out: the settings button of the sign-in screen."""
    adb("shell", "am", "force-stop", LISIO)
    adb("shell", "am", "start", "-W", "-n", f"{LISIO}/{ACTIVITY}")
    button = wait_for(60, rid="loginSettingsButton")
    if button is None:
        fail("The sign-in screen does not show")
    tap(button)
    if wait_for(30, rid="settingsScreen") is None:
        fail("The settings do not open")


def prepare(apk):
    """Lisio alone, without its data, allowed to install apps."""
    # an app of the emulator that stops answering puts a window over everything
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    time.sleep(20)
    adb("uninstall", LISIO)
    print(adb("install", "-r", apk))
    print("Lisio installed:", installed(LISIO))
    adb("shell", "appops", "set", LISIO, "REQUEST_INSTALL_PACKAGES", "allow")
    # the question of Android about notifications would cover the screen
    adb("shell", "pm", "grant", LISIO, "android.permission.POST_NOTIFICATIONS")


def main():
    prepare(sys.argv[1])
    chosen = {name: APPS[name] for name in sys.argv[2:]} or APPS
    for name, package in chosen.items():
        adb("uninstall", package)
        open_settings()
        button = scroll_to(desc=f"Install, {name}")
        if button is None:
            fail(f"{name} is not offered")
        tap(button)

        if wait_for(60, text=f"Install {name}\\?") is None:
            fail(f"Nothing asked before downloading {name}")
        print("Asked:", [t for t in texts(screen()) if "GitHub" in t])
        # the button of the question, not the one of the list (read "Install, <app>")
        confirm = wait_for(10, text="Install", desc="")
        if confirm is None:
            fail(f"No Install in the question about {name}")
        tap(confirm)
        # the question closes as the download starts: its button must not be taken for Android's
        end = time.time() + 20
        while find(screen(), text=f"Install {name}\\?") is not None and time.time() < end:
            time.sleep(1)

        # Android's own question, in the language of the emulator, once the file is downloaded and checked
        # (only in Android's installer: Lisio's settings have an "Update" heading of their own)
        question = wait_for(300, text="(?i)install|update", pkg=".*packageinstaller.*")
        if question is None:
            fail(f"Android did not ask about {name}: {texts(screen())}")
        print("Android asks:", texts(screen()))
        tap(question)

        end = time.time() + 180
        while installed(package) is None and time.time() < end:
            time.sleep(3)
        if installed(package) is None:
            fail(f"{name} is not installed")
        print(f"{name} installed:", installed(package))

        # Android's "App installed" window may stay over Lisio: closed as a user does
        done = wait_for(20, quiet=True, text="(?i)done", pkg=".*packageinstaller.*")
        if done is not None:
            tap(done)
            time.sleep(2)

        # back in Lisio: offered as Open
        open_settings()
        if scroll_to(desc=f"Open, {name}") is None:
            fail(f"{name} is not shown as installed")
        print(f"{name} can be opened from Lisio")

    print("All the other apps were installed from Lisio")


if __name__ == "__main__":
    main()
