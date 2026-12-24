"""Gera mesas com fotos arrumadas em fileiras, como as pessoas costumam pôr: de 2 a 12 itens, encostados ou com vãos."""
import os, sys
import cv2, numpy as np
aqui = os.path.dirname(os.path.abspath(__file__)); fonte = open(os.path.join(aqui, 'gerar-mesas.py')).read().split('gab = []')[0]
exec(fonte)
rng = np.random.default_rng(int(sys.argv[2]) if len(sys.argv) > 2 else 5)
ARRANJOS = {2: (1, 2), 4: (2, 2), 6: (2, 3), 8: (2, 4), 12: (3, 4)}
VAOS = {'encostado': (0, 5), 'junto': (8, 20), 'solto': (35, 70)}
gab = []; i = 0
for k in ['madeira', 'escura', 'cinza', 'clara', 'azul']:
    for total, (nc, nl) in ARRANJOS.items():
        for modo, faixa in VAOS.items():
            im = mesa(k); quads = []; cw, ch = (W - 160) / nc, (H - 160) / nl
            misto = rng.random() < .3; deitada = cw > ch
            for l in range(nl):
                for c in range(nc):
                    while True:
                        p, t = item()
                        if misto or (t.startswith('foto') and (p.shape[1] > p.shape[0]) == deitada): break
                    h, w = p.shape[:2]
                    # Todas com o tamanho da casa menos o vão, como fotos do mesmo formato lado a lado.
                    if misto: e = min((cw - faixa[1]) / w, (ch - faixa[1]) / h); lw, lh = w * e, h * e
                    else: lw, lh = cw - rng.uniform(*faixa), ch - rng.uniform(*faixa)
                    a = np.deg2rad(rng.uniform(-.5, .5) if modo == 'encostado' else rng.uniform(-2, 2) * (1 if modo == 'junto' else 1.5))
                    q = np.array([[-lw, -lh], [lw, -lh], [lw, lh], [-lw, lh]]) / 2 @ np.array([[np.cos(a), np.sin(a)], [-np.sin(a), np.cos(a)]])
                    q = q + [80 + cw * (c + .5), 80 + ch * (l + .5)]
                    M = cv2.getPerspectiveTransform(np.float32([[0, 0], [w, 0], [w, h], [0, h]]), np.float32(q))
                    al = cv2.GaussianBlur(cv2.warpPerspective(np.ones((h, w), np.float32), M, (W, H)), (5, 5), 0)[..., None]
                    so = cv2.GaussianBlur(np.roll(al[..., 0], (6, 5), (0, 1)), (15, 15), 0)[..., None]
                    im = im * (1 - .3 * so * (1 - al)); im = im * (1 - al) + cv2.warpPerspective(p.astype(np.float32), M, (W, H), borderMode=cv2.BORDER_REPLICATE) * al; quads.append(q)
            persp = rng.uniform(-50, 50, (4, 2)); base = np.float32([[0, 0], [W, 0], [W, H], [0, H]]); PM = cv2.getPerspectiveTransform(base, np.float32(base + persp))
            im = cv2.warpPerspective(np.clip(im, 0, 255).astype(np.float32), PM, (W, H), borderMode=cv2.BORDER_REPLICATE)
            quads = [cv2.perspectiveTransform(np.float32(q)[None], PM)[0] for q in quads]
            yy, xx = np.mgrid[0:H, 0:W]; an = rng.uniform(0, 6.28); luz = .85 + .3 * ((xx / W - .5) * np.cos(an) + (yy / H - .5) * np.sin(an))
            im = np.clip(im * luz[..., None] + rng.normal(0, 5, im.shape), 0, 255).astype(np.uint8)
            n = f'{i:02d}-{k}-{total:02d}-{modo}'; cv2.imwrite(f'{out}/{n}.jpg', im, [1, 90]); i += 1
            gab.append(n + ' ' + ' '.join(f'{v:.5f}' for q in quads for v in (q / [W, H]).ravel()))
open(out + '/gabarito-cantos.txt', 'w').write('\n'.join(gab))
