"""Generates Plasma's logo: a plasma globe whose filaments branch like a search tree.

Run: python3 -I docs/logo/gen_logo.py   (writes the SVGs next to this script)
"""
import math
import os
import random

OUT = os.path.dirname(os.path.abspath(__file__))
C = 256.0       # centre of a 512 x 512 canvas
R_SHELL = 220.0
R_CORE = 38.0


def wobble_path(rng, a0, r0, a1, r1, amp, steps=6):
    """A wavy filament from polar (a0, r0) to (a1, r1), as a smooth path through jittered points."""
    # Take the short way round: keep the end angle within half a turn of the start.
    a1 = a0 + (a1 - a0 + math.pi) % (2 * math.pi) - math.pi
    pts = []
    for i in range(steps + 1):
        t = i / steps
        a = a0 + (a1 - a0) * t
        r = r0 + (r1 - r0) * t
        if 0 < i < steps:
            a += rng.uniform(-amp, amp) * math.sin(math.pi * t)
        pts.append((C + r * math.cos(a), C + r * math.sin(a)))
    # Catmull-Rom through the points, as cubic Beziers.
    d = f"M{pts[0][0]:.1f},{pts[0][1]:.1f}"
    for i in range(len(pts) - 1):
        p0 = pts[max(i - 1, 0)]
        p1, p2 = pts[i], pts[i + 1]
        p3 = pts[min(i + 2, len(pts) - 1)]
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        d += f" C{c1[0]:.1f},{c1[1]:.1f} {c2[0]:.1f},{c2[1]:.1f} {p2[0]:.1f},{p2[1]:.1f}"
    return d, pts


def filaments(seed, n, branch):
    """Main tendrils from the core to the shell; some fork once on the way (a search tree)."""
    rng = random.Random(seed)
    paths, tips = [], []
    base = rng.uniform(0, 2 * math.pi)
    for k in range(n):
        a = base + 2 * math.pi * k / n + rng.uniform(-0.18, 0.18)
        end = a + rng.uniform(-0.35, 0.35)
        d, pts = wobble_path(rng, a, R_CORE - 4, end, R_SHELL - 9, 0.22)
        paths.append((d, 1.0))
        tips.append(pts[-1])
        if branch and rng.random() < 0.75:
            j = rng.randint(2, 3)
            fx, fy = pts[j]
            fr = math.hypot(fx - C, fy - C)
            fa = math.atan2(fy - C, fx - C)
            side = rng.choice([-1, 1])
            d2, p2 = wobble_path(rng, fa, fr, end + side * rng.uniform(0.35, 0.6), R_SHELL - 9, 0.15, 4)
            paths.append((d2, 0.62))
            tips.append(p2[-1])
    return paths, tips


def svg(dark, n=7, seed=11, branch=True, size=512, detail=True):
    paths, tips = filaments(seed, n, branch)
    w_main = 7.5 if detail else 14
    bg = '<rect width="512" height="512" rx="112" fill="url(#bg)"/>' if dark else ""
    glass = '#160a2e' if dark else '#ffffff'
    glass_op = 0.9 if dark else 0.0
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 512 512">',
           '<title>Plasma</title>',
           '<defs>',
           '<radialGradient id="bg" cx="50%" cy="45%" r="70%"><stop offset="0" stop-color="#241046"/><stop offset="1" stop-color="#0b0618"/></radialGradient>',
           f'<radialGradient id="glass" cx="50%" cy="50%" r="50%"><stop offset="0.55" stop-color="{glass}" stop-opacity="0"/><stop offset="1" stop-color="#7a2cff" stop-opacity="{0.35 if dark else 0.10}"/></radialGradient>',
           '<radialGradient id="core" cx="42%" cy="38%" r="65%"><stop offset="0" stop-color="#ffe3f4"/><stop offset="0.35" stop-color="#ff4fb4"/><stop offset="1" stop-color="#a3127a"/></radialGradient>',
           '<linearGradient id="shell" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ff4fb4"/><stop offset="0.5" stop-color="#b44cff"/><stop offset="1" stop-color="#4f7bff"/></linearGradient>',
           '<radialGradient id="fil" gradientUnits="userSpaceOnUse" cx="256" cy="256" r="220"><stop offset="0.15" stop-color="#ff6ad0"/><stop offset="0.55" stop-color="#9b6bff"/><stop offset="1" stop-color="#6fa8ff"/></radialGradient>',
           '<filter id="glow" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="6" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>',
           '</defs>', bg]
    out.append(f'<circle cx="256" cy="256" r="{R_SHELL}" fill="url(#glass)"/>')
    g = ' filter="url(#glow)"' if (dark and detail) else ""
    out.append(f'<g fill="none" stroke="url(#fil)" stroke-linecap="round"{g}>')
    for d, wscale in paths:
        out.append(f'<path d="{d}" stroke-width="{w_main * wscale:.1f}"/>')
    out.append('</g>')
    tip_r = 9 if detail else 15
    out.append(f'<g fill="#ff4fb4"{g}>')
    for x, y in tips:
        out.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{tip_r}"/>')
    out.append('</g>')
    out.append(f'<circle cx="256" cy="256" r="{R_SHELL}" fill="none" stroke="url(#shell)" stroke-width="{14 if detail else 22}"/>')
    out.append(f'<circle cx="256" cy="256" r="{R_CORE if detail else 52}" fill="url(#core)"{g}/>')
    if detail:
        out.append('<ellipse cx="243" cy="242" rx="12" ry="8" fill="#ffffff" opacity="0.55" transform="rotate(-30 243 242)"/>')
    out.append('</svg>')
    return "\n".join(out)


if __name__ == "__main__":
    import sys
    seed = int(sys.argv[1]) if len(sys.argv) > 1 else 11
    open(os.path.join(OUT, "plasma.svg"), "w").write(svg(dark=False, seed=seed))
    open(os.path.join(OUT, "plasma-dark.svg"), "w").write(svg(dark=True, seed=seed))
    open(os.path.join(OUT, "plasma-icon.svg"), "w").write(svg(dark=True, seed=seed, n=5, branch=False, detail=False))
