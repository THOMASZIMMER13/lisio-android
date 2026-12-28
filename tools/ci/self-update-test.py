#!/usr/bin/env python3
"""Lisio really updating itself on the running emulator, from Settings > About, as a user does it.

Usage: self-update-test.py <APK of a lower version> <published version> accept|refuse
  accept: the APK is signed with Lisio's key: the published version must end up installed.
  refuse: it is signed with another key: Lisio must refuse the published version by itself,
          before Android's installer is even shown.
"""

import importlib.util
import pathlib
import sys
import time

spec = importlib.util.spec_from_file_location("device", pathlib.Path(__file__).with_name("other-apps-test.py"))
device = importlib.util.module_from_spec(spec)
spec.loader.exec_module(device)

INSTALLER = ".*packageinstaller.*"


def main():
    apk, expected, mode = sys.argv[1:4]
    device.prepare(apk)
    before = device.installed(device.LISIO)
    if before in (None, expected):
        device.fail(f"Wrong starting version: {before}")

    device.open_settings()
    check = device.scroll_to(text="Check for an update")
    if check is None:
        device.fail("No button to check for an update")
    device.tap(check)
    download = device.wait_for(60, text="Download and install")
    if download is None:
        device.fail("The published version is not offered")
    print("Offered:", [t for t in device.texts(device.screen()) if "available" in t])
    device.tap(download)

    if mode == "refuse":
        # the download starts, then Lisio comes back to its offer; the installer never shows
        end = time.time() + 180
        started = False
        while time.time() < end:
            root = device.screen()
            if device.find(root, pkg=INSTALLER) is not None:
                device.fail("The installer was shown for a file signed with another key")
            offered = device.find(root, text="Download and install") is not None
            started = started or not offered
            if started and offered:
                break
            time.sleep(1)
        else:
            device.fail(f"Neither refused nor installed: {device.texts(device.screen())}")
        time.sleep(5)
        if device.find(device.screen(), pkg=INSTALLER) is not None:
            device.fail("The installer was shown for a file signed with another key")
        if device.installed(device.LISIO) != before:
            device.fail("Lisio was replaced")
        print(f"REFUSED as expected: signed with another key, still {before}")
        return

    question = device.wait_for(240, text="(?i)install|update", pkg=INSTALLER)
    if question is None:
        device.fail("Android did not ask: the update was refused")
    print("Android asks:", device.texts(device.screen()))
    device.tap(question)
    end = time.time() + 120
    while device.installed(device.LISIO) != expected and time.time() < end:
        time.sleep(3)
    after = device.installed(device.LISIO)
    if after != expected:
        device.fail(f"Not updated: {after}")
    print(f"ACCEPTED: updated from {before} to {after}")


main()
