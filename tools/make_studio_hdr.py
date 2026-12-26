"""
Paints the studio the bench is lit by as a Radiance .hdr equirect for Filament's IBL: a dark
room with a few hard-edged light panels in it. Polished metal has no colour of its own to show,
so what it reflects is the whole picture. The dark is what makes it read as metal: a panel's
edge crossing a black room is a highlight, and the same panel in a white tent is a grey.

    python3 tools/make_studio_hdr.py [out.hdr]

Writes app/src/main/assets/environments/studio.hdr (flat RGBE, -Y +X, 1024 x 512).
"""

import math
import os
import struct
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    ROOT, "app", "src", "main", "assets", "environments", "studio.hdr")
W, H = 1024, 512


def smooth(edge0, edge1, x):
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3 - 2 * t)


def panel(az, el, az_c, el_c, half_w, half_h, feather, falloff=0.35):
    """A rectangular softbox in (azimuth, elevation) degrees with feathered edges and a
    subtle centre-weighted falloff like a baffled studio softbox, 0..1."""
    d_az = abs((az - az_c + 180) % 360 - 180)
    d_el = abs(el - el_c)
    mask = (1 - smooth(half_w - feather, half_w + feather, d_az)) * \
           (1 - smooth(half_h - feather, half_h + feather, d_el))
    if mask <= 0.0:
        return 0.0
    u = min(1.0, d_az / max(half_w, 1e-3))
    v = min(1.0, d_el / max(half_h, 1e-3))
    core = 1.0 - falloff * (0.55 * u * u + 0.45 * v * v)
    return mask * max(0.0, core)


# (azimuth centre, elevation centre, half width, half height, feather, rgb radiance)
# Azimuth 0 is +Z (the keyway face), 90 is +X (the cutaway side).
#
# Where a panel has to be follows from the cameras. The ISO camera stands at azimuth 57, 25 up:
# level faces show it azimuth 237, 25 up; the cut faces (+X) azimuth 123, 25 DOWN; the keyway
# face (+Z) azimuth -57, 25 down. So the cards that light the upright faces run below the horizon.
LIGHTS = [
    # Key: a big warm softbox, front right and high. The long highlight down shackle and plug.
    (40, 48, 24, 15, 2.0, (26.0, 21.5, 16.0)),
    # The window the level faces look into: three tall panes, so a flat top shows bars, not grey.
    (212, 30, 7, 17, 1.4, (3.0, 3.5, 4.3)),
    (232, 30, 7, 17, 1.4, (3.8, 4.4, 5.4)),
    (252, 30, 7, 17, 1.4, (2.5, 3.0, 3.8)),
    # Cool edge strips, floor to ceiling either side: the rims that cut the lock out of the dark.
    (-84, 10, 4.5, 50, 1.6, (11.0, 14.5, 21.0)),
    (150, 12, 4.0, 46, 1.6, (10.0, 13.0, 18.5)),
    # Low cards for the upright faces: warm on the cut side, neutral on the keyway side.
    (128, -20, 17, 15, 10.0, (0.95, 0.80, 0.62)),
    (-62, -22, 15, 14, 10.0, (0.42, 0.46, 0.56)),
    # What the SHEAR and KEYWAY cameras see square on: broad, dim and soft.
    (90, 6, 15, 12, 8.0, (1.0, 0.92, 0.82)),
    (2, 4, 14, 12, 8.0, (0.75, 0.72, 0.68)),
    # Overhead boom, a thin line that runs the length of every rounded edge.
    (20, 82, 180, 3.2, 1.0, (15.0, 15.0, 15.6)),
]


def radiance(az, el):
    """The dark room itself, a shade lighter overhead and warm underfoot where the bench bounces
    light back up, and the panels in it."""
    if el < 0:
        up = smooth(-90, 0, el)
        r, g, b = 0.115 - 0.06 * up, 0.082 - 0.032 * up, 0.060 - 0.002 * up
    else:
        up = smooth(0, 80, el)
        r, g, b = 0.055 + 0.10 * up, 0.060 + 0.11 * up, 0.075 + 0.13 * up
    for az_c, el_c, half_w, half_h, feather, (lr, lg, lb) in LIGHTS:
        k = panel(az, el, az_c, el_c, half_w, half_h, feather)
        if k > 0:
            r += lr * k
            g += lg * k
            b += lb * k
    return r, g, b


def rgbe(r, g, b):
    m = max(r, g, b)
    if m < 1e-32:
        return b"\0\0\0\0"
    f, e = math.frexp(m)
    s = f * 256.0 / m
    return struct.pack("BBBB", min(255, int(r * s)), min(255, int(g * s)), min(255, int(b * s)), e + 128)


os.makedirs(os.path.dirname(OUT), exist_ok=True)
rows = bytearray()
for y in range(H):
    el = 90 - (y + 0.5) / H * 180
    for x in range(W):
        # As it reaches the bench, the image centre is +Z and +X is to the left of it: checked on
        # screen with a map of one colour per quarter.
        az = 180 - (x + 0.5) / W * 360
        rows += rgbe(*radiance(az, el))
with open(OUT, "wb") as f:
    f.write(b"#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n")
    f.write(f"-Y {H} +X {W}\n".encode())
    f.write(rows)
print(f"WROTE {OUT} ({os.path.getsize(OUT) / 1024:.0f} KiB)")
