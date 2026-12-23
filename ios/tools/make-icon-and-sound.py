"""Makes the iPhone icon (from the Android launcher icon's shapes) and the timer's sound. Run from the repository root."""
import json, math, os, struct, wave, zlib

RES = 'ios/app/Resources/'
ICON = RES + 'Assets.xcassets/'
SIZE = 1024
UNIT = SIZE / 72  # the middle 72 of the Android icon's 108 units are what a launcher shows

def rounded(px, py, x, y, w, h, radius):
    """How much of the pixel lies inside the rounded rectangle, 0..1."""
    cx, cy = (x + w / 2 - 18) * UNIT, (y + h / 2 - 18) * UNIT
    r = radius * UNIT
    qx, qy = abs(px - cx) - w / 2 * UNIT + r, abs(py - cy) - h / 2 * UNIT + r
    d = math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - r
    return min(1, max(0, 0.5 - d))

DARK, LIGHT, GREEN = (10, 10, 10), (245, 245, 245), (63, 211, 122)
SHAPES = [
    (LIGHT, (40, 30, 28, 7, 3)),                            # lid
    (LIGHT, (33.25, 38.25, 41.5, 41.5, 11.75)),             # jar, outer edge of its 3.5 wide line
    (DARK, (36.75, 41.75, 34.5, 34.5, 8.25)),               # jar, inside
    (GREEN, (41, 57, 26, 15, 5)),                           # stock
]

rows = bytearray()
for j in range(SIZE):
    rows.append(0)
    for i in range(SIZE):
        c = DARK
        for colour, shape in SHAPES:
            a = rounded(i + .5, j + .5, *shape)
            if a > 0:
                c = tuple(round(o + (n - o) * a) for o, n in zip(c, colour))
        rows += bytes(c)

def chunk(kind, data):
    return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

os.makedirs(ICON + 'AppIcon.appiconset', exist_ok=True)
os.makedirs(ICON + 'LaunchBackground.colorset', exist_ok=True)
with open(ICON + 'AppIcon.appiconset/icon.png', 'wb') as f:
    f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 2, 0, 0, 0)) +
            chunk(b'IDAT', zlib.compress(bytes(rows), 9)) + chunk(b'IEND', b''))

INFO = {'info': {'author': 'xcode', 'version': 1}}
def save(path, data):
    with open(ICON + path, 'w', newline='\n') as f:
        json.dump({**data, **INFO}, f, indent=2)
save('Contents.json', {})
save('AppIcon.appiconset/Contents.json', {'images': [{'filename': 'icon.png', 'idiom': 'universal', 'platform': 'ios', 'size': '1024x1024'}]})
save('LaunchBackground.colorset/Contents.json', {'colors': [{'idiom': 'universal', 'color': {
    'color-space': 'srgb', 'components': {'red': '0x0A', 'green': '0x0A', 'blue': '0x0A', 'alpha': '1.000'}}}]})

# A kitchen timer's three short notes and a rest, for 28 s (iOS plays a notification's sound for 30 s at most).
RATE = 22050
sound = []
def tone(hz, seconds):
    n = int(RATE * seconds)
    for i in range(n):
        t = 2 * math.pi * hz * i / RATE
        s = math.sin(t) + .35 * math.sin(2 * t) + .12 * math.sin(3 * t)
        sound.append(int(max(-1, min(1, s * .62 * min(1, i / (RATE * .006)) * math.exp(-3.2 * i / n))) * 32000))
def rest(seconds):
    sound.extend([0] * int(RATE * seconds))
while len(sound) < RATE * 26.6:
    tone(988, .16); rest(.04); tone(988, .16); rest(.04); tone(1319, .34); rest(.66)
with wave.open(RES + 'timer.wav', 'wb') as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
    w.writeframes(struct.pack('<%dh' % len(sound), *sound))
print('icon', SIZE, 'sound', round(len(sound) / RATE, 1), 's')
