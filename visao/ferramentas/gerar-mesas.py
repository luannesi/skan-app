"""Gera fotos sintéticas de mesas com várias folhas e fotos, com gabarito, para testar o escaneamento múltiplo."""
import cv2, numpy as np, sys, os
out = sys.argv[1]; os.makedirs(out, exist_ok=True); rng = np.random.default_rng(11); W, H = 1536, 2048
def suave(h, w, k): return cv2.resize(rng.random((k, k, 3)).astype(np.float32), (w, h), interpolation=cv2.INTER_CUBIC)
def item():
    t = rng.choice(['foto', 'foto', 'foto_borda', 'texto', 'recibo', 'cartao']); 
    if t.startswith('foto'):
        w, h = (900, 600) if rng.random() < .6 else (600, 900); p = np.clip(suave(h, w, 5) * 210 * rng.uniform(.6, 1.1) + 15, 0, 255)
        for _ in range(9): cv2.circle(p, (int(rng.integers(w)), int(rng.integers(h))), int(rng.integers(30, 160)), [float(v) for v in rng.integers(10, 235, 3)], -1)
        cv2.rectangle(p, (int(w*.1), int(h*.55)), (int(w*.5), int(h*.95)), [float(v) for v in rng.integers(10, 235, 3)], -1)
        if t == 'foto_borda': p[:35] = p[-35:] = 244; p[:, :35] = p[:, -35:] = 244
    else:
        w, h = {'texto': (700, 990), 'recibo': (400, 900), 'cartao': (860, 540)}[t]; p = np.full((h, w, 3), 246, np.float32)
        if t == 'cartao': p[:] = [float(v) for v in rng.integers(150, 235, 3)]
        for y in range(60, h - 50, 36):
            x = 45
            while x < w - 60: n = int(rng.integers(20, 100)); cv2.rectangle(p, (x, y), (min(x + n, w - 45), y + 13), (35, 35, 35), -1); x += n + 14
    return p, t
def mesa(k):
    b = suave(H, W, 14).mean(2) - .5 if k != 'madeira' else cv2.resize(rng.normal(0, .22, (H // 8, W // 60)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC)
    base = {'madeira': (60, 95, 140), 'escura': (42, 42, 46), 'cinza': (125, 128, 132), 'clara': (200, 206, 212), 'azul': (120, 70, 40)}[k]
    return np.array(base, np.float32) + b[..., None] * {'madeira': 60, 'escura': 12, 'cinza': 20, 'clara': 10, 'azul': 14}[k]
gab = []; i = 0
for k in ['madeira', 'escura', 'cinza', 'clara', 'azul']:
    for modo in ['4', '6', '9', 'perto', 'sombra', '2']:
        im = mesa(k); oc = np.zeros((H, W), np.uint8); alvo = {'perto': 5, 'sombra': 5}.get(modo) or int(modo); quads = []; tent = 0; base = {2: 1.0, 4: .85, 5: .75, 6: .68, 9: .52}[alvo]
        yy, xx = np.mgrid[0:H, 0:W]; persp = rng.uniform(-60, 60, (4, 2)); PM = cv2.getPerspectiveTransform(np.float32([[0, 0], [W, 0], [W, H], [0, H]]), np.float32(np.array([[0, 0], [W, 0], [W, H], [0, H]]) + persp))
        while len(quads) < alvo and tent < 4000:
            tent += 1; p, t = item(); h, w = p.shape[:2]; e = base * rng.uniform(.85, 1.1); a = np.deg2rad(rng.uniform(-18, 18) if rng.random() < .8 else rng.uniform(-45, 45))
            c = np.array([[-w, -h], [w, -h], [w, h], [-w, h]]) / 2 * e; c = c @ np.array([[np.cos(a), np.sin(a)], [-np.sin(a), np.cos(a)]]) + [rng.uniform(150, W - 150), rng.uniform(150, H - 150)]
            c = cv2.perspectiveTransform(np.float32(c)[None], PM)[0]
            if c.min() < 15 or c[:, 0].max() > W - 15 or c[:, 1].max() > H - 15: continue
            m = np.zeros((H, W), np.uint8); cv2.fillConvexPoly(m, np.int32(c), 1); folga = 9 if modo == 'perto' else 36
            if (cv2.dilate(m, np.ones((folga, folga), np.uint8)) & oc).any(): continue
            oc |= m; M = cv2.getPerspectiveTransform(np.float32([[0, 0], [w, 0], [w, h], [0, h]]), np.float32(c)); al = cv2.GaussianBlur(cv2.warpPerspective(np.ones((h, w), np.float32), M, (W, H)), (5, 5), 0)[..., None]
            so = cv2.GaussianBlur(np.roll(al[..., 0], (9, 8), (0, 1)), (21, 21), 0)[..., None]; im = im * (1 - .3 * so * (1 - al)); im = im * (1 - al) + cv2.warpPerspective(p.astype(np.float32), M, (W, H), borderMode=cv2.BORDER_REPLICATE) * al; quads.append(c)
        an = rng.uniform(0, 6.28); luz = .85 + .3 * ((xx / W - .5) * np.cos(an) + (yy / H - .5) * np.sin(an))
        if modo == 'sombra': luz = luz * (1 - .35 / (1 + np.exp(-((xx - W / 2) * np.cos(an) + (yy - H / 2) * np.sin(an)) / 60)))
        im = np.clip(im * luz[..., None] + rng.normal(0, 5, im.shape), 0, 255).astype(np.uint8); n = f'{i:02d}-{k}-{modo}'; cv2.imwrite(f'{out}/{n}.jpg', im, [1, 92]); i += 1
        gab.append(n + ' ' + ' '.join(f'{v:.5f}' for c in quads for v in (c / [W, H]).ravel()))
open(out + '/gabarito-cantos.txt', 'w').write('\n'.join(gab))
