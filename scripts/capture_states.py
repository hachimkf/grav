"""Capture design-review screenshots on the dedicated test emulator (emulator-5554).

Run after scripts/smoke_ui.py. Clears GRAV data on that emulator, loads labelled demo data,
sets a test goal, captures light + dark screens, then removes the demo data again.
Never point this at a personal device.
"""
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ADB = str(pathlib.Path.home() / 'Library/Android/sdk/platform-tools/adb')
OUT = pathlib.Path(__file__).resolve().parents[1] / 'screenshots'
SERIAL = 'emulator-5554'


def adb(*args):
    return subprocess.check_output([ADB, '-s', SERIAL, *args])


def nodes():
    for _ in range(5):
        if b'dumped to' in adb('shell', 'uiautomator', 'dump', '/sdcard/grav-cap.xml'):
            return list(ET.fromstring(adb('shell', 'cat', '/sdcard/grav-cap.xml')).iter('node'))
        time.sleep(.5)
    raise AssertionError('UI tree unavailable')


def tap_node(node):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.attrib['bounds']))
    adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))


def tap(label):
    for _ in range(8):
        for n in nodes():
            if n.get('text') == label or n.get('content-desc') == label:
                tap_node(n)
                time.sleep(.4)
                return
        time.sleep(.3)
    raise AssertionError(f'Control missing: {label}')


def scroll_to(label):
    for _ in range(6):
        if any(n.get('text') == label for n in nodes()):
            return
        adb('shell', 'input', 'swipe', '540', '1700', '540', '700', '400')
        time.sleep(.6)
    raise AssertionError(f'Could not scroll to {label}')


def shot(name, settle=1.6):
    time.sleep(settle)  # let springs finish
    (OUT / name).write_bytes(adb('exec-out', 'screencap', '-p'))
    print('saved', name, flush=True)


def swipe(up=True):
    adb('shell', 'input', 'swipe', '540', '1700' if up else '700', '540', '700' if up else '1700', '400')


adb('shell', 'cmd', 'uimode', 'night', 'no')
adb('shell', 'pm', 'clear', 'com.grav.app')
for perm in ('BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT'):
    subprocess.call([ADB, '-s', SERIAL, 'shell', 'pm', 'grant', 'com.grav.app', 'android.permission.' + perm])
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
tap('Settings')
scroll_to('Load demo')
tap('Load demo')
tap('Home')
tap('Edit profile and goal')
fields = [n for n in nodes() if n.get('class') == 'android.widget.EditText']
tap_node(fields[1])
adb('shell', 'input', 'text', '76')
tap('Save profile')
shot('06-home.png')
swipe()
shot('07-home-scrolled.png')
tap('Scale'); shot('08-scale.png', 2)
tap('Progress'); shot('09-progress.png')
tap('History'); shot('10-history.png', 1)
tap('Settings'); shot('11-settings.png', 1)

adb('shell', 'cmd', 'uimode', 'night', 'yes')
time.sleep(2)
tap('Home')
shot('12-dark-home.png')
swipe()
shot('13-dark-home-scrolled.png')
tap('Scale'); shot('14-dark-scale.png', 2)
tap('Progress'); shot('15-dark-progress.png')
tap('History'); shot('16-dark-history.png', 1)
tap('Settings'); shot('17-dark-settings.png', 1)
adb('shell', 'cmd', 'uimode', 'night', 'no')
time.sleep(2)
tap('Settings')
scroll_to('Remove demo')
tap('Remove demo')
print('PASS: captured light/dark demo states and removed demo data')
