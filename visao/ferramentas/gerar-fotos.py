"""Gera fotos sintéticas de documentos, com gabarito dos cantos, para testar a detecção."""
import cv2, numpy as np, sys, os
out = sys.argv[1]; os.makedirs(out, exist_ok=True); rng = np.random.default_rng(7)
def folha(tipo):
    w, h = (1000, 1414) if tipo != 'cartao' else (1000, 630)
    p = np.full((h, w, 3), (246, 248, 250), np.uint8)
    if tipo == 'cartao':
        p[:] = (205, 225, 200); cv2.rectangle(p, (60, 150), (330, 520), (90, 90, 90), -1)
        for i in range(5): cv2.putText(p, 'NOME DO TITULAR 000', (380, 200 + i * 75), 0, 1.3, (40, 40, 40), 3)
        return p
    if tipo == 'preta': p[:] = (60, 55, 50)
    cor = (30, 30, 30) if tipo != 'preta' else (220, 220, 220)
    cv2.putText(p, 'Contrato de prestacao', (90, 150), 0, 1.9, cor, 4)
    if tipo == 'tabela':
        for i in range(12): cv2.line(p, (90, 250 + 85 * i), (910, 250 + 85 * i), cor, 3)
        for i in range(5): cv2.line(p, (90 + 205 * i, 250), (90 + 205 * i, 1185), cor, 3)
    else:
        for y in range(240, 1300, 38):
            x = 90
            while x < 880:
                n = int(rng.integers(25, 120)); cv2.rectangle(p, (x, y), (min(x + n, 910), y + 14), cor, -1); x += n + 16
        if tipo == 'foto': cv2.rectangle(p, (150, 500), (820, 900), (120, 80, 60), -1); cv2.circle(p, (480, 700), 130, (60, 140, 220), -1)
    return p
def fundo(k, W, H):
    b = rng.normal(0, 1, (H // 8, W // 60 + 2, 3)).astype(np.float32) if k == 'madeira' else rng.normal(0, 1, (H // 20, W // 20, 3)).astype(np.float32)
    b = cv2.resize(b.mean(2), (W, H), interpolation=cv2.INTER_CUBIC)[..., None]
    base = {'madeira': (60, 95, 140), 'escuro': (45, 45, 48), 'claro': (205, 208, 212), 'cinza': (130, 132, 135)}[k]
    return np.clip(np.array(base, np.float32) + b * {'madeira': 14, 'escuro': 6, 'claro': 5, 'cinza': 9}[k], 0, 255)
W, H = 1536, 2048; gab = []
i = 0
for bg in ['madeira', 'escuro', 'claro', 'cinza']:
    for tipo in ['texto', 'tabela', 'foto', 'cartao', 'preta']:
        for rep in range(3):
            p = folha(tipo); ph, pw = p.shape[:2]; esc = rng.uniform(.95, 1.25) if tipo != 'cartao' else rng.uniform(.9, 1.3)
            ang = np.deg2rad(rng.uniform(-22, 22)); c = np.array([[-pw, -ph], [pw, -ph], [pw, ph], [-pw, ph]]) / 2 * esc
            c = c @ np.array([[np.cos(ang), np.sin(ang)], [-np.sin(ang), np.cos(ang)]]) + [W / 2, H / 2] + rng.uniform(-40, 40, 2)
            c = c + rng.uniform(-85, 85, (4, 2)); c[:, 0] = c[:, 0].clip(20, W - 20); c[:, 1] = c[:, 1].clip(20, H - 20)
            M = cv2.getPerspectiveTransform(np.float32([[0, 0], [pw, 0], [pw, ph], [0, ph]]), np.float32(c))
            m = cv2.GaussianBlur(cv2.warpPerspective(np.full((ph, pw), 1, np.float32), M, (W, H)), (5, 5), 0)[..., None]
            som = np.roll(m, (14, 12), (0, 1)); f = fundo(bg, W, H) * (1 - .35 * cv2.GaussianBlur(som, (31, 31), 0)[..., None] * (1 - m))
            im = f * (1 - m) + cv2.warpPerspective(p, M, (W, H)).astype(np.float32) * m
            yy, xx = np.mgrid[0:H, 0:W]; a = rng.uniform(0, 6.28)
            luz = .78 + .3 * ((xx / W - .5) * np.cos(a) + (yy / H - .5) * np.sin(a))
            if rep == 2:
                d = (xx - W * .5) * np.cos(a) + (yy - H * .5) * np.sin(a); luz = luz * (1 - .42 / (1 + np.exp(-d / 40)))
            im = np.clip(im * luz[..., None] * [.94, 1, 1.04] + rng.normal(0, 5, im.shape), 0, 255).astype(np.uint8)
            n = f'{i:02d}-{bg}-{tipo}-{rep}'; cv2.imwrite(f'{out}/{n}.jpg', im, [1, 92]); gab.append(n + ' ' + ' '.join(f'{v:.5f}' for v in (c / [W, H]).ravel())); i += 1
open(out + '/gabarito-cantos.txt', 'w').write('\n'.join(gab))
