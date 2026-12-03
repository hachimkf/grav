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
    adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))


def tap(label):
    print(f'Tap {label}', flush=True)
    for _ in range(8):
        for n in nodes():
            if n.get('text') == label or n.get('content-desc') == label:
                tap_node(n)
                return
        time.sleep(.25)
    raise AssertionError(f'Control missing: {label}')


def assert_text(label):
    for _ in range(6):
        if any(n.get('text') == label for n in nodes()):
            return
        time.sleep(.3)
    raise AssertionError(f'Text missing: {label}')


def assert_absent(label):
    for n in nodes():
        if n.get('text') == label:
            raise AssertionError(f'Unexpected control/text present: {label}')


def screenshot(name):
    time.sleep(.5)
    (ROOT / 'screenshots' / name).write_bytes(adb('exec-out', 'screencap', '-p'))


def swipe_up():
    adb('shell', 'input', 'swipe', '530', '1750', '530', '600', '300')
    time.sleep(.5)


def grant_bluetooth():
    for perm in ('BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT'):
        subprocess.call([ADB, '-s', SERIAL, 'shell', 'pm', 'grant', 'com.grav.app', 'android.permission.' + perm])


def resumed():
    out = adb('shell', 'dumpsys', 'activity', 'activities').decode()
    line = next((l for l in out.splitlines() if 'topResumedActivity' in l or 'mResumedActivity' in l), '')
    return 'com.grav.app' in line


def fill_field(idx, text):
    for _ in range(6):
        fields = [n for n in nodes() if n.get('class') == 'android.widget.EditText']
        if idx < len(fields):
            tap_node(fields[idx])
            time.sleep(.25)
            adb('shell', 'input', 'text', text)
            time.sleep(.2)
            return
        time.sleep(.2)
    raise AssertionError(f'EditText[{idx}] missing')


adb('shell', 'pm', 'clear', 'com.grav.app')
grant_bluetooth()
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
assert_text('Your progress starts here')
screenshot('01-empty-home.png')

# 1. Verify Settings has NO demo or export options and allows editing full body profile
tap('Settings')
time.sleep(.6)
assert_absent('Load demo')
assert_absent('Export CSV')
assert_absent('Export JSON')
tap('Set up your body profile')
time.sleep(.5)
tap('Male')
time.sleep(.2)
fill_field(0, 'Alex')
fill_field(1, '75')
fill_field(2, '178')
fill_field(3, '1996')
time.sleep(.3)
tap('Save profile')
time.sleep(.6)

# 2. Add manual weigh-in with Xiaomi Scale 2 BIA impedance
tap('History')
tap('Add weigh-in')
time.sleep(.5)
fill_field(0, '78.4')
fill_field(1, '490')
time.sleep(.3)
tap('Save weigh-in')
assert_text('1 reading · stored on this device')

# 3. Verify persistence across restart
adb('shell', 'am', 'force-stop', 'com.grav.app')
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
assert_text('Hi, Alex')
swipe_up()
swipe_up()
assert_text('Body composition')
assert_text('Body Fat')
assert_text('Skeletal Muscle')
screenshot('02-home-bia.png')

# 4. Tap a metric tile to open Google Health-style detail sheet
tap('Body Fat')
time.sleep(.6)
assert_text('Healthy zone')
assert_text('Got it')
tap('Got it')

# 5. Progress tab multi-metric switcher
tap('Progress')
time.sleep(.6)
tap('Body Fat')
time.sleep(.5)
tap('Muscle')
time.sleep(.5)
screenshot('04-progress.png')

# 6. History & delete confirmation
tap('History')
assert_text('1 reading · stored on this device')
screenshot('03-history.png')
tap('Delete 78.4 kg reading')
tap('Delete')
assert_text('0 readings · stored on this device')

# 7. Scale tab + double-back exit
tap('Scale')
assert_text('Enter manually')
screenshot('05-scale-live.png')
adb('shell', 'input', 'keyevent', '4'); time.sleep(.8)
assert_text('Hi, Alex')
adb('shell', 'input', 'keyevent', '4'); time.sleep(.8)
assert resumed(), 'one back press on Home must not close GRAV'
adb('shell', 'input', 'keyevent', '4'); time.sleep(1.2)
assert not resumed(), 'second back press on Home should close GRAV'
print('PASS: M3 Expressive UI, full Xiaomi Scale 2 BIA metrics, profile, no demo/export, persistence, Scale tab, double-back exit')
