"""Capture design-review screenshots on the dedicated test emulator (emulator-5554).

Seeds realistic Xiaomi Scale 2 weight + BIA impedance readings directly into the test emulator's
local SQLite database, captures light + dark screens across all 5 tabs, then clears app data.
Never point this at a personal device.
"""
import math
import pathlib
import re
import sqlite3
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta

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


def shot(name, settle=1.4):
    time.sleep(settle)
    (OUT / name).write_bytes(adb('exec-out', 'screencap', '-p'))
    print('saved', name, flush=True)


def swipe(up=True):
    adb('shell', 'input', 'swipe', '540', '1750' if up else '650', '540', '500' if up else '1750', '420')


def seed_emulator_db():
    with tempfile.NamedTemporaryFile(suffix='.db', delete=False) as tf:
        db_path = tf.name
    conn = sqlite3.connect(db_path)
    conn.execute("PRAGMA user_version = 2")
    conn.execute(
        "CREATE TABLE readings ("
        "id INTEGER PRIMARY KEY AUTOINCREMENT, "
        "timestamp INTEGER NOT NULL, "
        "kg REAL NOT NULL CHECK(kg >= 5 AND kg <= 300), "
        "source TEXT NOT NULL, "
        "impedance INTEGER DEFAULT NULL)"
    )
    conn.execute("CREATE INDEX readings_time ON readings(timestamp)")
    now = datetime.now().replace(hour=7, minute=45, second=0, microsecond=0)
    for days_ago in range(34, -1, -1):
        dt = now - timedelta(days=days_ago)
        kg = round(77.8 + days_ago * 0.08 + math.sin(days_ago * 1.1) * 0.14, 2)
        imp = int(round(485 + days_ago * 0.6 + math.cos(days_ago * 0.9) * 4))
        conn.execute(
            "INSERT INTO readings (timestamp, kg, source, impedance) VALUES (?, ?, ?, ?)",
            (int(dt.timestamp() * 1000), kg, "Xiaomi", imp),
        )
    conn.commit()
    conn.close()
    adb('push', db_path, '/data/local/tmp/grav_seed.db')
    adb('shell', 'run-as', 'com.grav.app', 'mkdir', '-p', 'databases')
    adb('shell', 'run-as', 'com.grav.app', 'cp', '/data/local/tmp/grav_seed.db', 'databases/grav.db')
    adb('shell', 'rm', '-f', '/data/local/tmp/grav_seed.db')
    pathlib.Path(db_path).unlink(missing_ok=True)


adb('shell', 'cmd', 'uimode', 'night', 'no')
adb('shell', 'pm', 'clear', 'com.grav.app')
for perm in ('BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT'):
    subprocess.call([ADB, '-s', SERIAL, 'shell', 'pm', 'grant', 'com.grav.app', 'android.permission.' + perm])

# Launch once to initialize app data dir, then seed profile + realistic Xiaomi Scale 2 DB
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)
adb('shell', 'am', 'force-stop', 'com.grav.app')
seed_emulator_db()
adb('shell', 'am', 'start', '-n', 'com.grav.app/.MainActivity')
time.sleep(1.5)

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


# Set body profile via UI
tap('Edit body profile')
time.sleep(.5)
tap('Male')
time.sleep(.2)
fill_field(0, 'Alex')
fill_field(1, '75')
fill_field(2, '178')
fill_field(3, '1996')
time.sleep(.3)
tap('Save profile')

shot('06-home.png')
swipe()
shot('07-home-scrolled.png')
swipe()
shot('07b-home-metrics.png')
tap('Scale'); shot('08-scale.png', 1.6)
tap('Progress'); shot('09-progress.png')
tap('History'); shot('10-history.png', 1.2)
tap('Settings'); shot('11-settings.png', 1.2)

adb('shell', 'cmd', 'uimode', 'night', 'yes')
time.sleep(2)
tap('Home')
shot('12-dark-home.png')
swipe()
shot('13-dark-home-scrolled.png')
tap('Scale'); shot('14-dark-scale.png', 1.6)
tap('Progress'); shot('15-dark-progress.png')
tap('History'); shot('16-dark-history.png', 1.2)
tap('Settings'); shot('17-dark-settings.png', 1.2)

adb('shell', 'cmd', 'uimode', 'night', 'no')
adb('shell', 'pm', 'clear', 'com.grav.app')
print('PASS: captured light and dark M3 Expressive + BIA screenshots and cleared test data')
