"""
The icon of the app: a dome and two minarets in a line of gold on emerald (icon A of the 2026 design).
Writes the vectors of the adaptive icon. The PNGs of older phones and the opening picture were drawn
from the same shapes with a browser, at 48, 72, 96, 144 and 192 px.

    python3 tools/make_icon.py app/src/main/res
"""
import sys, re, math
RES = sys.argv[1]
EM = '#0E5A52'; EM2 = '#093F3A'; GOLD = '#C9A45A'; GOLD2 = '#E6CD92'; GOLD3 = '#9C7A34'; IVORY = '#F7F4EC'

def star(cx, cy, R, rot=0.0, k=None, n=8):
    if k is None:
        k = math.cos(math.pi/4)/math.cos(math.pi/8) if n == 8 else 0.62
    return ' '.join(f"{cx+(R if i%2==0 else R*k)*math.sin(math.pi/n*i+rot):.2f},{cy-(R if i%2==0 else R*k)*math.cos(math.pi/n*i+rot):.2f}" for i in range(2*n))

def crescent(cx, cy, r, color):
    return f'<path d="M{cx+r*0.35:.1f} {cy-r:.1f}a{r} {r} 0 1 0 0 {2*r:.1f}a{r*1.25:.1f} {r*1.25:.1f} 0 0 1 0 {-2*r:.1f}z" fill="{color}"/>'

def khatam_pat(pid, color, T=24, sw=.6):
    st = ''.join(f'<polygon points="{star(x, y, T*0.34)}"/>' for x, y in [(T/2,T/2),(0,0),(T,0),(0,T),(T,T)])
    return f'<pattern id="{pid}" width="{T}" height="{T}" patternUnits="userSpaceOnUse"><g fill="none" stroke="{color}" stroke-width="{sw}">{st}</g></pattern>'

DEFS = f'''<linearGradient id="emg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#147063"/><stop offset="1" stop-color="{EM2}"/></linearGradient>
<linearGradient id="gold" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{GOLD2}"/><stop offset=".55" stop-color="{GOLD}"/><stop offset="1" stop-color="{GOLD3}"/></linearGradient>
<linearGradient id="sheen" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".35"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/></linearGradient>
<linearGradient id="ivg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFFFFF"/><stop offset="1" stop-color="#EAF1EE"/></linearGradient>
{khatam_pat("kp", "rgba(201,164,90,.28)")}{khatam_pat("kp2", "rgba(14,90,82,.12)")}'''

SQ = "M0 46C0 10 10 0 46 0h68c36 0 46 10 46 46v68c0 36-10 46-46 46H46C10 160 0 150 0 114z"  # 160 squircle


def minaret(fill='none', stroke='url(#gold)', sw=2.2, waves=True, wcol='url(#gold)', x0=80, sc=0.84, dy=6):
    def P(x, y): return f"{x0+(x-80)*sc:.1f},{80+(y-80)*sc+dy:.1f}"
    pts = [(63,148),(63,122),(69,116),(69,78),(60,71),(60,66),(100,66),(100,71),(91,78),(91,116),(97,122),(97,148)]
    body = ' '.join(P(x,y) for x,y in pts)
    upper = ' '.join(P(x,y) for x,y in [(72,66),(72,50),(67,46),(67,42),(93,42),(93,46),(88,50),(88,66)])
    cone = ' '.join(P(x,y) for x,y in [(71,42),(80,18),(89,42)])
    g = f'<g fill="{fill}" stroke="{stroke}" stroke-width="{sw}" stroke-linejoin="round"><polygon points="{body}"/><polygon points="{upper}"/><polygon points="{cone}"/></g>'
    det = f'<g stroke="{stroke}" stroke-width="{sw*0.55}" stroke-linecap="round" fill="none" opacity=".8"><path d="M{P(80,88)} L{P(80,100)}"/><path d="M{P(80,128)} L{P(80,140)}"/><path d="M{P(80,54)} L{P(80,60)}"/></g>' if fill == 'none' else f'<g stroke="#F3E2B6" stroke-width="{sw*0.6}" stroke-linecap="round" opacity=".7"><path d="M{P(80,88)} L{P(80,100)}"/><path d="M{P(80,128)} L{P(80,140)}"/></g>'
    fin = f'<path d="M{P(80,18)} L{P(80,11)}" stroke="url(#gold)" stroke-width="{sw*0.8}"/>' + crescent(x0-1.5*sc, 80+(4-80)*sc+dy, 6.5*sc, 'url(#gold)')
    w = ''
    if waves:
        cx, cy = x0, 80+(68-80)*sc+dy
        for r, op in ((30, .7), (40, .35)):
            r *= sc
            for side in (1, -1):
                a1, a2 = math.radians(-35), math.radians(35)
                xa, ya = cx + side*r*math.cos(a1), cy + r*math.sin(a1)
                xb, yb = cx + side*r*math.cos(a2), cy + r*math.sin(a2)
                sweep = 1 if side == 1 else 0
                w += f'<path d="M{xa:.1f} {ya:.1f}A{r:.1f} {r:.1f} 0 0 {sweep} {xb:.1f} {yb:.1f}" fill="none" stroke="{wcol}" stroke-width="{2*sc:.1f}" stroke-linecap="round" opacity="{op}"/>'
    return w + g + det + fin


def mosque(n=2, fill='none', stroke='url(#gold)', sw=2, door='#F3E2B6', sc=1.0, cx0=80, cy0=80):
    T = lambda x, y: (cx0+(x-80)*sc, cy0+(y-80)*sc)
    def path(cmds):
        out = ''
        for c in cmds:
            if isinstance(c, str): out += c
            else: x, y = T(*c); out += f'{x:.1f} {y:.1f} '
        return out
    dx = 0 if n == 2 else -12
    d = 80 + dx
    base = 130
    parts = []
    # drum + dome (ogee)
    parts.append(path(['M', (d-26, base), 'V', ]) if False else '')
    dome = path(['M', (d-24, base), 'L', (d-24, 106), 'L', (d-27, 106), 'L', (d-27, 102), 'L', (d-23, 102), 'C', (d-31, 86), (d-14, 72), (d, 60), 'C', (d+14, 72), (d+31, 86), (d+23, 102), 'L', (d+27, 102), 'L', (d+27, 106), 'L', (d+24, 106), 'L', (d+24, base), 'Z'])
    parts.append(dome)
    fins = [(d, 60, 49)]
    mins = [118 + 0] if n == 1 else [34, 126]
    for mx in mins:
        m = path(['M', (mx-5, base), 'L', (mx-5, 78), 'L', (mx-9, 73), 'L', (mx-9, 70), 'L', (mx+9, 70), 'L', (mx+9, 73), 'L', (mx+5, 78), 'L', (mx+5, base), 'Z'])
        up = path(['M', (mx-4, 70), 'L', (mx-4, 56), 'L', (mx, 36), 'L', (mx+4, 56), 'L', (mx+4, 70), 'Z'])
        parts += [m, up]
        fins.append((mx, 36, 28))
    g = ''.join(f'<path d="{q}"/>' for q in parts if q)
    out = f'<g fill="{fill}" stroke="{stroke}" stroke-width="{sw*sc:.2f}" stroke-linejoin="round">{g}</g>'
    # base line
    x1, y1 = T(20 if n == 2 else 40, base); x2, y2 = T(140 if n == 2 else 132, base)
    out += f'<path d="M{x1:.1f} {y1:.1f}H{x2:.1f}" stroke="#C9A45A" stroke-width="{1.6*sc:.2f}" stroke-linecap="round" opacity=".85"/>'
    # door + windows
    dx1, dy1 = T(d-7, base); _, dy2 = T(d, 114)
    out += f'<path d="M{dx1:.1f} {dy1:.1f}V{dy2:.1f}a{7*sc:.1f} {7*sc:.1f} 0 0 1 {14*sc:.1f} 0V{dy1:.1f}" fill="{door}" opacity=".9"/>'
    for (fx, fy, ty) in fins:
        a, b = T(fx, fy); _, c2 = T(fx, ty)
        out += f'<path d="M{a:.1f} {b:.1f}V{c2:.1f}" stroke="#C9A45A" stroke-width="{1.5*sc:.2f}" stroke-linecap="round"/>'
        out += crescent(a-0.6*sc, c2-3.2*sc, 3.4*sc if fy != 60 else 4.4*sc, '#D4B26A')
    return out

def icon(kind, size=160):
    c = 80
    if kind == 'q2line':
        inner = f'<path d="{SQ}" fill="url(#emg)"/><path d="{SQ}" fill="url(#kp)" opacity=".5"/>' + mosque(2, sw=2, door='none', cy0=82) + f'<path d="{SQ}" fill="url(#sheen)"/>'
    elif kind == 'q2white':
        inner = f'<path d="{SQ}" fill="url(#ivg)"/><path d="{SQ}" fill="url(#kp2)"/>' + mosque(2, fill='url(#emg)', stroke='url(#emg)', sw=1, cy0=82) + f'<path d="{SQ}" fill="url(#sheen)"/><path d="{SQ}" fill="none" stroke="rgba(14,90,82,.12)" stroke-width="1.5"/>'
    elif kind == 'q1gold':
        inner = f'<path d="{SQ}" fill="url(#emg)"/><path d="{SQ}" fill="url(#kp)" opacity=".4"/>' + mosque(1, fill='url(#gold)', stroke='url(#gold)', sw=1, door='#0B4A43', cy0=82) + f'<path d="{SQ}" fill="url(#sheen)"/>'
    elif kind == 'q1star':
        inner = f'<path d="{SQ}" fill="{IVORY}"/><path d="{SQ}" fill="url(#kp)" opacity=".5"/><polygon points="{star(c,c,68)}" fill="url(#emg)"/><polygon points="{star(c,c,60)}" fill="none" stroke="url(#gold)" stroke-width="1.4" stroke-linejoin="round"/>' + mosque(1, sw=2.2, door='none', sc=.62, cy0=84) + f'<path d="{SQ}" fill="url(#sheen)"/><path d="{SQ}" fill="none" stroke="rgba(156,122,52,.25)" stroke-width="1.5"/>'
    return f'<svg width="{size}" height="{size}" viewBox="0 0 160 160" aria-hidden="true"><defs>{DEFS}</defs>{inner}</svg>'


def paths(svg, color_stroke, color_fill_override=None):
    out = []
    # groups
    for gm in re.finditer(r'<g fill="([^"]*)" stroke="([^"]*)" stroke-width="([^"]*)"[^>]*>(.*?)</g>', svg, re.S):
        fill, stroke, sw, body = gm.groups()
        for pm in re.finditer(r'<path d="([^"]*)"/>', body):
            out.append(('stroke', pm.group(1).strip(), float(sw), 1.0))
    rest = re.sub(r'<g .*?</g>', '', svg, flags=re.S)
    for pm in re.finditer(r'<path ([^>]*)/>', rest):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', pm.group(1)))
        d = a['d'].strip()
        op = float(a.get('opacity', 1))
        if a.get('fill') and a['fill'] != 'none' and 'stroke' not in a:
            out.append(('fill', d, 0, op))
        elif 'stroke' in a:
            out.append(('stroke', d, float(a['stroke-width']), op))
    return out

svg = mosque(2, sw=2, door='none', cy0=82)
items = paths(svg, '#C9A45A')
def vector(color, scale, tx, ty, name):
    body = []
    for kind, d, sw, op in items:
        if kind == 'stroke':
            body.append(f'''        <path
            android:pathData="{d}"
            android:strokeColor="{color}"
            android:strokeWidth="{sw:.2f}"
            android:strokeAlpha="{op:.2f}"
            android:strokeLineCap="round"
            android:strokeLineJoin="round" />''')
        else:
            body.append(f'''        <path
            android:pathData="{d}"
            android:fillColor="{color}"
            android:fillAlpha="{op:.2f}" />''')
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The dome and two minarets in a line of gold: icon A of the design. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:scaleX="{scale}"
        android:scaleY="{scale}"
        android:translateX="{tx}"
        android:translateY="{ty}">
{chr(10).join(body)}
    </group>
</vector>
'''
open(f'{RES}/drawable/ic_launcher_front.xml','w').write(vector('#FFC9A45A', 0.45, 18, 16, 'front'))
open(f'{RES}/drawable/ic_launcher_mono.xml','w').write(vector('#FFFFFFFF', 0.45, 18, 16, 'mono'))

# background: emerald gradient with a faint khatam pattern
def star(cx, cy, R):
    k = math.cos(math.pi/4)/math.cos(math.pi/8)
    pts = [(cx+(R if i%2==0 else R*k)*math.sin(math.pi/8*i), cy-(R if i%2==0 else R*k)*math.cos(math.pi/8*i)) for i in range(16)]
    return 'M' + 'L'.join(f'{x:.2f} {y:.2f}' for x, y in pts) + 'Z'
T = 16
stars = ''.join(star(x*T + T/2, y*T + T/2, T*0.34) + star(x*T, y*T, T*0.34) for x in range(8) for y in range(8))
bg = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Emerald from one corner to the other, with a faint gold khatam. Only the adaptive icon uses it, from Android 8. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0 0H108V108H0Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="0"
                android:startY="0"
                android:endX="108"
                android:endY="108"
                android:startColor="#FF147063"
                android:endColor="#FF093F3A" />
        </aapt:attr>
    </path>
    <path
        android:pathData="{stars}"
        android:strokeColor="#FFC9A45A"
        android:strokeAlpha="0.14"
        android:strokeWidth="0.45" />
</vector>
'''
open(f'{RES}/drawable-v26/ic_launcher_back.xml','w').write(bg)
print(len(items), 'paths')
