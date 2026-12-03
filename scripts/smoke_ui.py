"""End-to-end smoke test on the dedicated emulator. Clears GRAV test data."""
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ADB = str(pathlib.Path.home() / 'Library/Android/sdk/platform-tools/adb')
ROOT = pathlib.Path(__file__).resolve().parents[1]
SERIAL = 'emulator-5554'

def adb(*args):
    return subprocess.check_output([ADB, '-s', SERIAL, *args])

def nodes():
    for _ in range(5):
        result = adb('shell', 'uiautomator', 'dump', '/sdcard/grav-smoke.xml')
        if b'dumped to' in result:
            return list(ET.fromstring(adb('shell', 'cat', '/sdcard/grav-smoke.xml')).iter('node'))
        time.sleep(.5)
    raise AssertionError('UI tree unavailable')

def tap_node(node):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.attrib['bounds']))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))

def tap(label):
    print(f'Tap {label}', flush=True)
    for _ in range(8):
        for n in nodes():
            if n.get('text') == label or n.get('content-desc') == label:
                tap_node(n)
                return
        time.sleep(.2)
    raise AssertionError(f'Control missing: {label}')

def assert_text(label):
    for _ in range(5):
        if any(n.get('text') == label for n in nodes()):
            return
        time.sleep(.3)
    raise AssertionError(f'Text missing: {label}')

def screenshot(name):
    time.sleep(.5)
    (ROOT/'screenshots'/name).write_bytes(adb('exec-out', 'screencap', '-p'))

def swipe_up():
    adb('shell', 'input', 'swipe', '530', '1750', '530', '600', '300')
    time.sleep(.5)

def scroll_to(label):
    for _ in range(5):
        if any(n.get('text') == label for n in nodes()):
            return
        swipe_up()
    raise AssertionError(f'Could not scroll to {label}')

def grant_bluetooth():
    for perm in ('BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT'):
        subprocess.call([ADB, '-s', SERIAL, 'shell', 'pm', 'grant', 'com.grav.app', 'android.permission.' + perm])

def resumed():
    out = adb('shell', 'dumpsys', 'activity', 'activities').decode()
    line = next((l for l in out.splitlines() if 'topResumedActivity' in l or 'mResumedActivity' in l), '')
    return 'com.grav.app' in line

adb('shell', 'pm', 'clear', 'com.grav.app')
grant_bluetooth()
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
assert_text('Your progress starts here')
screenshot('01-empty-home.png')
tap('History')
tap('Add weigh-in')
for node in nodes():
    if node.get('class') == 'android.widget.EditText':
        tap_node(node)
        break
adb('shell', 'input', 'text', '78.4')
tap('Save weigh-in')
assert_text('1 reading · stored on this device')
adb('shell', 'am', 'force-stop', 'com.grav.app')
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
tap('History')
assert_text('1 reading · stored on this device')
screenshot('03-history.png')
tap('Settings')
scroll_to('Load demo')
tap('Load demo')
tap('Home')
assert_text('DEMO DATA · REMOVE IN SETTINGS')
screenshot('02-home-demo.png')
tap('Progress')
scroll_to('This week so far')
screenshot('04-progress-demo.png')
tap('Settings')
tap('Export JSON')
time.sleep(1.5)
adb('shell', 'input', 'keyevent', '4')
time.sleep(.5)
export = adb('shell', 'run-as', 'com.grav.app', 'cat', 'cache/exports/grav-readings.json')
import json
assert len(json.loads(export)) == 36
scroll_to('Remove demo')
tap('Remove demo')
tap('History')
assert_text('1 reading · stored on this device')
tap('Delete 78.4 kg reading')
tap('Delete')
assert_text('0 readings · stored on this device')
tap('Scale')
assert_text('Enter manually')
screenshot('05-scale-live.png')
# Back: a tab returns to Home, then Home needs two presses to leave.
adb('shell', 'input', 'keyevent', '4'); time.sleep(.8)
assert_text('Your progress starts here')
adb('shell', 'input', 'keyevent', '4'); time.sleep(.8)
assert resumed(), 'one back press on Home must not close GRAV'
adb('shell', 'input', 'keyevent', '4'); time.sleep(1.2)
assert not resumed(), 'second back press on Home should close GRAV'
print('PASS: empty state, manual save, restart persistence, navigation, demo isolation, JSON export, delete confirmation, live scale tab, double-back exit')
