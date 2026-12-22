package br.luan.scancam;
import java.util.Arrays;
/** Processamento de imagem em Java puro (sem Android), para poder ser testado no computador. */
public final class Visao {
  private Visao() {}

  // ---------- Detecção do documento ----------

  /** Acha o quadrilátero do documento. Devolve 8 valores de 0 a 1 (x,y: sup. esq., sup. dir., inf. dir., inf. esq.) ou null. */
  public static float[] detectar(int[] cinza, int w, int h) {
    int[] g = borrar(borrar(cinza, w, h, 2), w, h, 1);
    float[] gx = new float[w * h], gy = new float[w * h], mag = new float[w * h];
    double soma = 0;
    for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
      int i = y * w + x;
      float a = (g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]) / 4f;
      float b = (g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]) / 4f;
      gx[i] = a; gy[i] = b; mag[i] = (float) Math.sqrt(a * a + b * b); soma += mag[i];
    }
    float lim = (float) Math.max(3.5, Math.min(8, soma / (w * h) * 1.1));
    int nt = 180, diag = (int) Math.ceil(Math.hypot(w, h)) + 2, nr = 2 * diag;
    float[] ac = new float[nt * nr];
    float[] cs = new float[nt], sn = new float[nt];
    for (int t = 0; t < nt; t++) { cs[t] = (float) Math.cos(Math.toRadians(t)); sn[t] = (float) Math.sin(Math.toRadians(t)); }
    for (int y = 2; y < h - 2; y++) for (int x = 2; x < w - 2; x++) {
      int i = y * w + x; float m = mag[i];
      if (m < lim) continue;
      int p = Math.abs(gx[i]) > Math.abs(gy[i]) ? 1 : w;
      if (m < mag[i - p] || m < mag[i + p]) continue;
      int t0 = (int) Math.round(Math.toDegrees(Math.atan2(gy[i], gx[i])));
      float peso = Math.min(m, 16f) / 32f + .5f;
      for (int d = -3; d <= 3; d++) {
        int t = ((t0 + d) % 180 + 180) % 180;
        ac[t * nr + Math.round(x * cs[t] + y * sn[t]) + diag] += peso;
      }
    }
    int maxL = 28, n = 0; int[] lt = new int[maxL], lr = new int[maxL]; float primeiro = 0;
    while (n < maxL) {
      int im = 0; for (int i = 1; i < ac.length; i++) if (ac[i] > ac[im]) im = i;
      if (n == 0) primeiro = ac[im];
      if (ac[im] < Math.max(Math.min(w, h) * .08f, primeiro * .12f)) break;
      int t = im / nr, r = im % nr;
      lt[n] = t; lr[n] = r - diag; n++;
      for (int d = -5; d <= 5; d++) for (int k = -5; k <= 5; k++) {
        int tt = t + d, rr = r + k;
        if (tt < 0 || tt >= nt) { tt = (tt + nt) % nt; rr = nr - r + k; }
        if (rr >= 0 && rr < nr) ac[tt * nr + rr] = 0;
      }
    }
    float melhor = 0; float[] q = null, p = new float[8];
    float mx = w * .02f, my = h * .02f;
    for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) {
      if (difAng(lt[a], lt[b]) > 35) continue;
      for (int c = 0; c < n; c++) {
        if (c == a || c == b || difAng(lt[a], lt[c]) < 50) continue;
        for (int d = c + 1; d < n; d++) {
          if (d == a || d == b || difAng(lt[c], lt[d]) > 35 || difAng(lt[b], lt[d]) < 50) continue;
          if (!cruzar(lt[a], lr[a], lt[c], lr[c], cs, sn, p, 0) || !cruzar(lt[a], lr[a], lt[d], lr[d], cs, sn, p, 2)
            || !cruzar(lt[b], lr[b], lt[d], lr[d], cs, sn, p, 4) || !cruzar(lt[b], lr[b], lt[c], lr[c], cs, sn, p, 6)) continue;
          boolean dentro = true;
          for (int k = 0; k < 8; k += 2) if (p[k] < -mx || p[k] > w + mx || p[k + 1] < -my || p[k + 1] > h + my) dentro = false;
          if (!dentro || !convexo(p)) continue;
          float area = area(p) / (w * (float) h);
          if (area < .10f || !proporcional(p)) continue;
          float nota = nota(p, gx, gy, mag, w, h, lim) * (.7f + .3f * (float) Math.sqrt(Math.min(1, area)));
          if (nota > melhor) { melhor = nota; q = p.clone(); }
        }
      }
    }
    if (q == null || melhor < .42f) return null;
    q = refinar(q, gx, gy, mag, w, h);
    ordenar(q);
    for (int k = 0; k < 8; k += 2) { q[k] = lim01((q[k] + .5f) / w); q[k + 1] = lim01((q[k + 1] + .5f) / h); }
    return q;
  }

  /** Para a foto final: acha a página na versão pequena (mais estável) e ajusta os lados na versão maior (mais precisa). */
  public static float[] detectarFino(int[] peq, int w, int h, int[] gde, int W, int H) {
    float[] q = detectar(peq, w, h); 
    if (q == null) return detectar(gde, W, H);
    int[] g = borrar(gde, W, H, 1); float[] gx = new float[W * H], gy = new float[W * H];
    for (int y = 1; y < H - 1; y++) for (int x = 1; x < W - 1; x++) {
      int i = y * W + x;
      gx[i] = (g[i - W + 1] + 2 * g[i + 1] + g[i + W + 1] - g[i - W - 1] - 2 * g[i - 1] - g[i + W - 1]) / 4f;
      gy[i] = (g[i + W - 1] + 2 * g[i + W] + g[i + W + 1] - g[i - W - 1] - 2 * g[i - W] - g[i - W + 1]) / 4f;
    }
    float[] p = new float[8];
    for (int k = 0; k < 8; k += 2) { p[k] = q[k] * W - .5f; p[k + 1] = q[k + 1] * H - .5f; }
    p = refinar(p, gx, gy, null, W, H); ordenar(p);
    for (int k = 0; k < 8; k += 2) { p[k] = lim01((p[k] + .5f) / W); p[k + 1] = lim01((p[k + 1] + .5f) / H); }
    return p;
  }

  private static float lim01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
  private static int difAng(int a, int b) { int d = Math.abs(a - b) % 180; return d > 90 ? 180 - d : d; }

  private static boolean cruzar(int t1, int r1, int t2, int r2, float[] cs, float[] sn, float[] p, int k) {
    float det = cs[t1] * sn[t2] - cs[t2] * sn[t1];
    if (Math.abs(det) < .3f) return false;
    p[k] = (r1 * sn[t2] - r2 * sn[t1]) / det; p[k + 1] = (cs[t1] * r2 - cs[t2] * r1) / det; return true;
  }

  static float area(float[] p) {
    float s = 0;
    for (int i = 0; i < 4; i++) { int j = (i + 1) % 4; s += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1]; }
    return Math.abs(s) / 2;
  }

  /** Verdadeiro se os 4 pontos, nessa ordem, formam um quadrilátero convexo. */
  public static boolean convexo(float[] p) {
    int sinal = 0;
    for (int i = 0; i < 4; i++) {
      int j = (i + 1) % 4, k = (i + 2) % 4;
      float c = (p[2 * j] - p[2 * i]) * (p[2 * k + 1] - p[2 * j + 1]) - (p[2 * j + 1] - p[2 * i + 1]) * (p[2 * k] - p[2 * j]);
      int s = c > 0 ? 1 : c < 0 ? -1 : 0;
      if (s == 0 || (sinal != 0 && s != sinal)) return false;
      sinal = s;
    }
    return true;
  }

  private static float lado(float[] p, int i, int j) { return (float) Math.hypot(p[2 * i] - p[2 * j], p[2 * i + 1] - p[2 * j + 1]); }

  private static boolean proporcional(float[] p) {
    float a = lado(p, 0, 1), b = lado(p, 1, 2), c = lado(p, 2, 3), d = lado(p, 3, 0);
    if (Math.min(a, c) < .4f * Math.max(a, c) || Math.min(b, d) < .4f * Math.max(b, d)) return false;
    if (Math.min(a + c, b + d) < .18f * Math.max(a + c, b + d)) return false;
    for (int i = 0; i < 4; i++) {
      int e = (i + 3) % 4, f = (i + 1) % 4;
      float ux = p[2 * e] - p[2 * i], uy = p[2 * e + 1] - p[2 * i + 1], vx = p[2 * f] - p[2 * i], vy = p[2 * f + 1] - p[2 * i + 1];
      if (Math.abs(ux * vx + uy * vy) > .65f * Math.hypot(ux, uy) * Math.hypot(vx, vy)) return false;
    }
    return true;
  }

  /** Quanto dos quatro lados é sustentado por bordas reais, com o mesmo sentido de contraste. */
  private static float nota(float[] p, float[] gx, float[] gy, float[] mag, int w, int h, float lim) {
    float cx = (p[0] + p[2] + p[4] + p[6]) / 4, cy = (p[1] + p[3] + p[5] + p[7]) / 4, min = 1, tot = 0, ext = 0; float pol = 0;
    float[] r = new float[2];
    for (int i = 0; i < 4; i++) {
      int j = (i + 1) % 4; float ax = p[2 * i], ay = p[2 * i + 1], bx = p[2 * j], by = p[2 * j + 1];
      apoio(ax, ay, bx, by, .04f, .96f, 36, cx, cy, gx, gy, mag, w, h, lim, r);
      if (r[0] < .4f) return 0;
      min = Math.min(min, r[0]); tot += r[0] / 4; pol += r[1] / 4;
      apoio(ax, ay, bx, by, -.14f, -.04f, 6, cx, cy, gx, gy, mag, w, h, lim, r); ext += r[0] / 8;
      apoio(ax, ay, bx, by, 1.04f, 1.14f, 6, cx, cy, gx, gy, mag, w, h, lim, r); ext += r[0] / 8;
    }
    return (.45f * min + .55f * tot) * (.6f + .4f * Math.abs(pol)) * (1 - .3f * ext);
  }

  private static void apoio(float ax, float ay, float bx, float by, float t0, float t1, int n, float cx, float cy,
      float[] gx, float[] gy, float[] mag, int w, int h, float lim, float[] r) {
    float dx = bx - ax, dy = by - ay, c = (float) Math.hypot(dx, dy), nx = -dy / c, ny = dx / c;
    if ((cx - ax) * nx + (cy - ay) * ny < 0) { nx = -nx; ny = -ny; }
    int ok = 0, val = 0; float pol = 0;
    for (int k = 0; k < n; k++) {
      float t = t0 + (t1 - t0) * (k + .5f) / n, x = ax + dx * t, y = ay + dy * t, m = 0, s = 0;
      boolean fora = true;
      for (int o = -2; o <= 2; o++) {
        int xi = Math.round(x + nx * o), yi = Math.round(y + ny * o);
        if (xi < 1 || yi < 1 || xi >= w - 1 || yi >= h - 1) continue;
        fora = false;
        int i = yi * w + xi; float pr = gx[i] * nx + gy[i] * ny;
        if (mag[i] >= lim && Math.abs(pr) > .85f * mag[i] && mag[i] > m) { m = mag[i]; s = pr > 0 ? 1 : -1; }
      }
      if (fora) continue;
      val++;
      if (m > 0) { ok++; pol += s; }
    }
    r[0] = ok / (float) n; r[1] = val == 0 ? 0 : pol / n;
  }

  /** Ajusta cada lado aos máximos do gradiente (mínimos quadrados com descarte) e recalcula os cantos. */
  private static float[] refinar(float[] p, float[] gx, float[] gy, float[] mag, int w, int h) {
    double[][] l = new double[4][3];
    for (int i = 0; i < 4; i++) {
      int j = (i + 1) % 4; float ax = p[2 * i], ay = p[2 * i + 1], dx = p[2 * j] - ax, dy = p[2 * j + 1] - ay;
      float c = (float) Math.hypot(dx, dy), ux = dx / c, uy = dy / c, nx = -uy, ny = ux;
      int n = 0, N = 60; float[] s = new float[N], o = new float[N];
      for (int k = 0; k < N; k++) {
        float t = (.05f + .9f * (k + .5f) / N) * c, x = ax + ux * t, y = ay + uy * t, m = 0; int im = 9;
        for (int e = -4; e <= 4; e++) { float v = proj(x + nx * e, y + ny * e, nx, ny, gx, gy, w, h); if (v > m) { m = v; im = e; } }
        if (im == 9 || Math.abs(im) == 4 || m < 4) continue;
        float a = proj(x + nx * (im - 1), y + ny * (im - 1), nx, ny, gx, gy, w, h), b = proj(x + nx * (im + 1), y + ny * (im + 1), nx, ny, gx, gy, w, h);
        float den = a - 2 * m + b; s[n] = t; o[n] = im + (den < -1e-3f ? .5f * (a - b) / den : 0); n++;
      }
      double A = 0, B = 0; boolean[] fora = new boolean[N];
      if (n >= 12) for (int volta = 0; volta < 4; volta++) {
        double q = 0, sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (int k = 0; k < n; k++) if (!fora[k]) { q++; sx += s[k]; sy += o[k]; sxx += s[k] * s[k]; sxy += s[k] * o[k]; }
        double det = q * sxx - sx * sx; if (q < 10 || Math.abs(det) < 1e-6) break;
        B = (q * sxy - sx * sy) / det; A = (sy - B * sx) / q;
        double lm = volta == 0 ? 2 : volta == 1 ? 1.2 : .8;
        for (int k = 0; k < n; k++) fora[k] = Math.abs(o[k] - A - B * s[k]) > lm;
      }
      double x1 = ax + nx * A, y1 = ay + ny * A, x2 = ax + ux * c + nx * (A + B * c), y2 = ay + uy * c + ny * (A + B * c);
      l[i][0] = y1 - y2; l[i][1] = x2 - x1; l[i][2] = x1 * y2 - x2 * y1;
    }
    float[] q = new float[8];
    for (int i = 0; i < 4; i++) {
      double[] a = l[(i + 3) % 4], b = l[i]; double det = a[0] * b[1] - b[0] * a[1];
      if (Math.abs(det) < 1e-6) return p;
      q[2 * i] = (float) ((a[1] * b[2] - b[1] * a[2]) / det); q[2 * i + 1] = (float) ((b[0] * a[2] - a[0] * b[2]) / det);
      if (Math.hypot(q[2 * i] - p[2 * i], q[2 * i + 1] - p[2 * i + 1]) > Math.max(w, h) * .04) return p;
    }
    return convexo(q) ? q : p;
  }

  private static float proj(float x, float y, float nx, float ny, float[] gx, float[] gy, int w, int h) {
    int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
    if (x0 < 0 || y0 < 0 || x0 >= w - 1 || y0 >= h - 1) return 0;
    float fx = x - x0, fy = y - y0; int i = y0 * w + x0;
    float a = (gx[i] * (1 - fx) + gx[i + 1] * fx) * (1 - fy) + (gx[i + w] * (1 - fx) + gx[i + w + 1] * fx) * fy;
    float b = (gy[i] * (1 - fx) + gy[i + 1] * fx) * (1 - fy) + (gy[i + w] * (1 - fx) + gy[i + w + 1] * fx) * fy;
    return Math.abs(a * nx + b * ny);
  }

  /** Põe os cantos em ordem: superior esquerdo, superior direito, inferior direito, inferior esquerdo. */
  public static void ordenar(float[] p) {
    final float cx = (p[0] + p[2] + p[4] + p[6]) / 4, cy = (p[1] + p[3] + p[5] + p[7]) / 4;
    Float[][] v = new Float[4][];
    for (int i = 0; i < 4; i++) v[i] = new Float[]{p[2 * i], p[2 * i + 1], (float) Math.atan2(p[2 * i + 1] - cy, p[2 * i] - cx)};
    Arrays.sort(v, new java.util.Comparator<Float[]>() { public int compare(Float[] a, Float[] b) { return a[2].compareTo(b[2]); } });
    int ini = 0; for (int i = 1; i < 4; i++) if (v[i][0] + v[i][1] < v[ini][0] + v[ini][1]) ini = i;
    for (int i = 0; i < 4; i++) { p[2 * i] = v[(ini + i) % 4][0]; p[2 * i + 1] = v[(ini + i) % 4][1]; }
  }

  static int[] borrar(int[] a, int w, int h, int r) {
    int[] t = new int[a.length], s = new int[a.length]; int d = 2 * r + 1;
    for (int y = 0; y < h; y++) {
      int q = 0, b = y * w;
      for (int k = -r; k <= r; k++) q += a[b + lim(k, w)];
      for (int x = 0; x < w; x++) { t[b + x] = q; q += a[b + lim(x + r + 1, w)] - a[b + lim(x - r, w)]; }
    }
    for (int x = 0; x < w; x++) {
      int q = 0;
      for (int k = -r; k <= r; k++) q += t[lim(k, h) * w + x];
      for (int y = 0; y < h; y++) { s[y * w + x] = (q + d * d / 2) / (d * d); q += t[lim(y + r + 1, h) * w + x] - t[lim(y - r, h) * w + x]; }
    }
    return s;
  }
  private static int lim(int v, int n) { return v < 0 ? 0 : v >= n ? n - 1 : v; }

  public static int[] cinza(int[] px) {
    int[] g = new int[px.length];
    for (int i = 0; i < px.length; i++) { int c = px[i]; g[i] = (77 * (c >> 16 & 255) + 150 * (c >> 8 & 255) + 29 * (c & 255)) >> 8; }
    return g;
  }

  /** Tamanho da página corrigida a partir dos cantos em pixels. Perto de A4, usa a proporção exata de A4. */
  public static int[] tamanho(float[] p, int maximo) {
    float a = Math.max(lado(p, 0, 1), lado(p, 3, 2)), b = Math.max(lado(p, 0, 3), lado(p, 1, 2));
    float r = Math.max(a, b) / Math.max(1, Math.min(a, b)), a4 = 1.41421f;
    if (Math.abs(r / a4 - 1) < .06f) { if (a > b) b = a / a4; else a = b / a4; }
    float e = Math.min(1, maximo / Math.max(a, b));
    return new int[]{Math.max(16, Math.round(a * e)), Math.max(16, Math.round(b * e))};
  }

  // ---------- Vários itens na mesma foto ----------

  /** Gradiente do canal de cor com mais contraste em cada ponto: {gx, gy, módulo}. */
  private static float[][] gradiente(int[] px, int w, int h, int r) {
    float[][] s = new float[3][w * h]; int[] c = new int[w * h];
    for (int k = 0; k < 3; k++) {
      for (int i = 0; i < c.length; i++) c[i] = px[i] >> (16 - 8 * k) & 255;
      int[] g = borrar(borrar(c, w, h, r), w, h, 1);
      for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
        int i = y * w + x;
        float a = (g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]) / 4f;
        float b = (g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]) / 4f, m = (float) Math.sqrt(a * a + b * b);
        if (m > s[2][i]) { s[0][i] = a; s[1][i] = b; s[2][i] = m; }
      }
    }
    return s;
  }

  /**
   * Acha todas as folhas e fotos sobre a mesa. px: imagem colorida com lado maior perto de 480.
   * Modela a cor da mesa (com variação suave de luz), separa o que difere dela e ajusta um quadrilátero a cada item.
   */
  public static java.util.List<float[]> detectarVarios(int[] px, int w, int h) {
    java.util.List<float[]> saida = new java.util.ArrayList<float[]>(); float[][] g = gradiente(px, w, h, 1); int n = w * h;
    float[] dist = distanciaDaMesa(px, w, h);
    // Bordas só contam se forem bem mais fortes que a textura da própria mesa (veios da madeira, tecido).
    double tex = 0; int nt = 0; for (int i = 0; i < n; i++) if (dist[i] < .7f) { tex += g[2][i]; nt++; }
    float forte = (float) Math.max(12, 4.5 * tex / Math.max(1, nt));
    boolean[] m = new boolean[n]; for (int i = 0; i < n; i++) m[i] = dist[i] > 1 || g[2][i] > forte;
    manchas(px, morf(morf(m, w, h, 2, true), w, h, 2, false), 3, g, w, h, saida);
    for (int i = 0; i < n; i++) m[i] = dist[i] > 1.15f; // segunda leitura, sem emendar vãos: separa itens próximos
    manchas(px, m, 3, g, w, h, saida); manchas(px, m, 5, g, w, h, saida);
    java.util.List<float[]> r = escolherItens(saida);
    // Ordem de leitura: linhas de cima para baixo, da esquerda para a direita.
    final float faixa = h * .12f;
    java.util.Collections.sort(r, new java.util.Comparator<float[]>() { public int compare(float[] a, float[] b) { return Float.compare(a[1] + a[3] + a[5] + a[7], b[1] + b[3] + b[5] + b[7]); } });
    java.util.List<float[]> ord = new java.util.ArrayList<float[]>();
    while (!r.isEmpty()) {
      float y0 = (r.get(0)[1] + r.get(0)[3] + r.get(0)[5] + r.get(0)[7]) / 4; java.util.List<float[]> l = new java.util.ArrayList<float[]>();
      for (float[] q : r) if ((q[1] + q[3] + q[5] + q[7]) / 4 - y0 < faixa) l.add(q);
      r.removeAll(l); java.util.Collections.sort(l, new java.util.Comparator<float[]>() { public int compare(float[] a, float[] b) { return Float.compare(a[0] + a[2] + a[4] + a[6], b[0] + b[2] + b[4] + b[6]); } }); ord.addAll(l);
    }
    for (float[] q : ord) { ordenar(q); for (int k = 0; k < 8; k += 2) { q[k] = lim01((q[k] + .5f) / w); q[k + 1] = lim01((q[k + 1] + .5f) / h); } }
    return ord;
  }

  private static void manchas(int[] px, boolean[] m, int abre, float[][] g, int w, int h, java.util.List<float[]> saida) {
    int n = w * h; m = m.clone(); preencher(m, w, h); m = morf(morf(m, w, h, abre, false), w, h, abre, true);
    int[] rot = new int[n], fila = new int[n]; int id = 0;
    for (int s = 0; s < n; s++) {
      if (!m[s] || rot[s] != 0) continue;
      id++; int a = 0, b = 0; fila[b++] = s; rot[s] = id;
      while (a < b) { int i = fila[a++], x = i % w; if (x > 0 && m[i - 1] && rot[i - 1] == 0) { rot[i - 1] = id; fila[b++] = i - 1; } if (x < w - 1 && m[i + 1] && rot[i + 1] == 0) { rot[i + 1] = id; fila[b++] = i + 1; }
        if (i >= w && m[i - w] && rot[i - w] == 0) { rot[i - w] = id; fila[b++] = i - w; } if (i < n - w && m[i + w] && rot[i + w] == 0) { rot[i + w] = id; fila[b++] = i + w; } }
      if (b < n * .008f) continue;
      float[] q = quadrilatero(fila, b, w);
      if (q != null && b > .88f * area(q)) { q = aceitar(q, g, w, h); if (q != null) { saida.add(q); continue; } }
      separar(px, m, rot, id, fila, b, g, w, h, saida);
    }
  }

  /** Junta as leituras: descarta repetidos, itens dentro de outros e blocos que na verdade são vários itens. */
  private static java.util.List<float[]> escolherItens(java.util.List<float[]> l) {
    java.util.List<float[]> u = new java.util.ArrayList<float[]>();
    for (float[] q : l) { boolean novo = true; for (float[] o : u) if (sobreposto(q, o) > .8f && sobreposto(o, q) > .8f) novo = false; if (novo) u.add(q); }
    java.util.List<float[]> v = new java.util.ArrayList<float[]>();
    for (float[] q : u) { float soma = 0; int k = 0; java.util.List<float[]> d = new java.util.ArrayList<float[]>();
      for (float[] o : u) if (o != q && area(o) < .8f * area(q) && sobreposto(o, q) > .85f) { boolean livre = true; for (float[] x : d) if (sobreposto(o, x) > .15f || sobreposto(x, o) > .15f) livre = false; if (livre) { d.add(o); soma += area(o); k++; } }
      if (k < 2 || soma < .7f * area(q)) v.add(q); }
    java.util.Collections.sort(v, new java.util.Comparator<float[]>() { public int compare(float[] a, float[] b) { return Float.compare(area(b), area(a)); } });
    java.util.List<float[]> r = new java.util.ArrayList<float[]>();
    for (float[] q : v) { boolean ok = true; for (float[] o : r) if (sobreposto(q, o) > .4f) ok = false; if (ok) r.add(q); }
    return r;
  }

  /** Reajusta os cantos numa versão maior da mesma foto. */
  public static void refinarVarios(java.util.List<float[]> l, int[] px, int w, int h) {
    float[][] g = gradiente(px, w, h, 1);
    for (float[] q : l) {
      float[] p = new float[8]; for (int k = 0; k < 8; k += 2) { p[k] = q[k] * w - .5f; p[k + 1] = q[k + 1] * h - .5f; }
      p = refinar(p, g[0], g[1], g[2], w, h); ordenar(p); for (int k = 0; k < 8; k += 2) { q[k] = lim01((p[k] + .5f) / w); q[k + 1] = lim01((p[k + 1] + .5f) / h); }
    }
  }

  private static float[] aceitar(float[] q, float[][] g, int w, int h) {
    for (int v = 0; v < 2; v++) q = refinar(q, g[0], g[1], g[2], w, h);
    if (!convexo(q) || !proporcional(q)) return null;
    return nota(q, g[0], g[1], g[2], w, h, 5) > .42f ? q : null;
  }

  /** Itens encostados formam uma mancha só: procura um quadrilátero de cada vez dentro dela. */
  private static void separar(int[] px, boolean[] m, int[] rot, int id, int[] pts, int np, float[][] g, int w, int h, java.util.List<float[]> saida) {
    int x0 = w, y0 = h, x1 = 0, y1 = 0; for (int k = 0; k < np; k++) { int x = pts[k] % w, y = pts[k] / w; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
    x0 = Math.max(0, x0 - 8); y0 = Math.max(0, y0 - 8); x1 = Math.min(w - 1, x1 + 8); y1 = Math.min(h - 1, y1 + 8); int W = x1 - x0 + 1, H = y1 - y0 + 1; if (W < 24 || H < 24) return;
    int[] c = new int[W * H]; boolean[] livre = new boolean[W * H]; int resta = np;
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { int i = (y + y0) * w + x + x0; c[y * W + x] = px[i]; livre[y * W + x] = rot[i] == id; }
    c = cinza(c);
    for (int volta = 0; volta < 6 && resta > np * .12f; volta++) {
      float[] q = detectar(c, W, H); if (q == null) return;
      float[] t = new float[8]; for (int k = 0; k < 8; k += 2) { t[k] = q[k] * W - .5f; t[k + 1] = q[k + 1] * H - .5f; }
      int dentro = 0, bons = 0; long soma = 0; int fora = 0;
      for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if (contem(t, x, y, 0)) { dentro++; if (livre[y * W + x]) bons++; } else if (!livre[y * W + x]) { soma += c[y * W + x]; fora++; }
      if (dentro < w * h * .008f || bons < dentro * .7f) return;
      float[] r = t.clone(); for (int k = 0; k < 8; k += 2) { r[k] += x0; r[k + 1] += y0; }
      r = aceitar(r, g, w, h); if (r != null) saida.add(r);
      int mesa = fora == 0 ? 128 : (int) (soma / fora);
      for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if (contem(t, x, y, 3)) { int i = y * W + x; c[i] = mesa; if (livre[i]) { livre[i] = false; resta--; } }
    }
  }

  static boolean contem(float[] q, float x, float y, float folga) {
    float cx = (q[0] + q[2] + q[4] + q[6]) / 4, cy = (q[1] + q[3] + q[5] + q[7]) / 4;
    for (int i = 0; i < 4; i++) {
      int j = (i + 1) % 4; float dx = q[2 * j] - q[2 * i], dy = q[2 * j + 1] - q[2 * i + 1], c = (float) Math.hypot(dx, dy), v = ((x - q[2 * i]) * dy - (y - q[2 * i + 1]) * dx) / c, o = (cx - q[2 * i]) * dy - (cy - q[2 * i + 1]) * dx;
      if ((o > 0 ? v : -v) < -folga) return false;
    }
    return true;
  }
  /** Verdadeiro se o ponto (0 a 1) está dentro do quadrilátero. */
  public static boolean contem(float[] q, float x, float y) { return contem(q, x, y, 0); }

  private static float sobreposto(float[] a, float[] b) {
    int t = 0, d = 0; for (int i = 0; i < 12; i++) for (int j = 0; j < 12; j++) { float u = (i + .5f) / 12, v = (j + .5f) / 12, x = (a[0] * (1 - u) + a[2] * u) * (1 - v) + (a[6] * (1 - u) + a[4] * u) * v, y = (a[1] * (1 - u) + a[3] * u) * (1 - v) + (a[7] * (1 - u) + a[5] * u) * v; t++; if (contem(b, x, y, 0)) d++; }
    return d / (float) t;
  }

  /** Distância de cada ponto à cor esperada da mesa, em múltiplos do limiar (acima de 1 = provável item). */
  private static float[] distanciaDaMesa(int[] px, int w, int h) {
    int n = w * h; float[] peso = new float[n], d = new float[n]; int b = Math.max(3, Math.min(w, h) / 40);
    int[][] c = new int[3][n]; for (int k = 0; k < 3; k++) { for (int i = 0; i < n; i++) c[k][i] = px[i] >> (16 - 8 * k) & 255; c[k] = borrar(c[k], w, h, 1); }
    // Começa pela borda da foto; a cor mais comum nela é a da mesa.
    int[] hist = new int[4096]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (x < b || y < b || x >= w - b || y >= h - b) { int i = y * w + x; hist[(c[0][i] >> 4) << 8 | (c[1][i] >> 4) << 4 | c[2][i] >> 4]++; }
    int top = 0; for (int i = 1; i < 4096; i++) { if (viz(hist, i) > viz(hist, top)) top = i; } float[] cor = {(top >> 8) * 16 + 8, (top >> 4 & 15) * 16 + 8, (top & 15) * 16 + 8};
    float corte = 45; for (int i = 0; i < n; i++) { float e = 0; for (int k = 0; k < 3; k++) e = Math.max(e, Math.abs(c[k][i] - cor[k])); int x = i % w, y = i / w; boolean borda = x < b * 2 || y < b * 2 || x >= w - b * 2 || y >= h - b * 2; peso[i] = e < corte ? borda ? 1 : .35f : 0; }
    double[][] co = new double[3][]; float lim = 0;
    for (int volta = 0; volta < 6; volta++) {
      double[][] A = new double[6][6], B = new double[3][6];
      for (int y = 1; y < h; y += 3) for (int x = 1; x < w; x += 3) { int i = y * w + x; if (peso[i] == 0) continue; double u = x / (double) w - .5, v = y / (double) h - .5; double[] f = {1, u, v, u * u, u * v, v * v}; for (int r = 0; r < 6; r++) { for (int s = 0; s < 6; s++) A[r][s] += peso[i] * f[r] * f[s]; for (int k = 0; k < 3; k++) B[k][r] += peso[i] * f[r] * c[k][i]; } }
      for (int r = 0; r < 6; r++) A[r][r] += r == 0 ? 1e-3 : 3; // amortece extrapolações
      for (int k = 0; k < 3; k++) co[k] = resolver(A, B[k]);
      double soma = 0, np = 0; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int i = y * w + x; double u = x / (double) w - .5, v = y / (double) h - .5; float e = 0; for (int k = 0; k < 3; k++) { double[] q = co[k]; e = Math.max(e, (float) Math.abs(c[k][i] - (q[0] + q[1] * u + q[2] * v + q[3] * u * u + q[4] * u * v + q[5] * v * v))); } d[i] = e; if (peso[i] > 0) { soma += Math.min(e, 30); np++; } }
      lim = (float) Math.max(13, Math.min(34, 3.2 * soma / Math.max(1, np))); for (int i = 0; i < n; i++) peso[i] = d[i] < lim ? 1 : 0;
    }
    for (int i = 0; i < n; i++) d[i] /= lim; return d;
  }
  private static int viz(int[] h, int i) { int a = i >> 8, b = i >> 4 & 15, c = i & 15, s = 0; for (int x = Math.max(0, a - 1); x <= Math.min(15, a + 1); x++) for (int y = Math.max(0, b - 1); y <= Math.min(15, b + 1); y++) for (int z = Math.max(0, c - 1); z <= Math.min(15, c + 1); z++) s += h[x << 8 | y << 4 | z]; return s; }
  private static double[] resolver(double[][] A0, double[] b0) {
    int n = b0.length; double[][] a = new double[n][]; for (int i = 0; i < n; i++) { a[i] = Arrays.copyOf(A0[i], n + 1); a[i][n] = b0[i]; }
    for (int i = 0; i < n; i++) { int p = i; for (int j = i + 1; j < n; j++) if (Math.abs(a[j][i]) > Math.abs(a[p][i])) p = j; double[] t = a[i]; a[i] = a[p]; a[p] = t; if (Math.abs(a[i][i]) < 1e-12) continue; for (int j = 0; j < n; j++) if (j != i) { double f = a[j][i] / a[i][i]; for (int k = i; k <= n; k++) a[j][k] -= f * a[i][k]; } }
    double[] x = new double[n]; for (int i = 0; i < n; i++) x[i] = Math.abs(a[i][i]) < 1e-12 ? 0 : a[i][n] / a[i][i]; return x;
  }

  private static boolean[] morf(boolean[] m, int w, int h, int r, boolean dilata) {
    boolean[] t = new boolean[m.length], s = new boolean[m.length];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { boolean v = !dilata; for (int k = Math.max(0, x - r); k <= Math.min(w - 1, x + r); k++) if (m[y * w + k] == dilata) { v = dilata; break; } t[y * w + x] = v; }
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { boolean v = !dilata; for (int k = Math.max(0, y - r); k <= Math.min(h - 1, y + r); k++) if (t[k * w + x] == dilata) { v = dilata; break; } s[y * w + x] = v; }
    return s;
  }
  private static void preencher(boolean[] m, int w, int h) {
    int n = w * h, b = 0; boolean[] f = new boolean[n]; int[] q = new int[n];
    for (int i = 0; i < n; i++) { int x = i % w; if ((x == 0 || x == w - 1 || i < w || i >= n - w) && !m[i]) { f[i] = true; q[b++] = i; } }
    for (int a = 0; a < b; a++) { int i = q[a], x = i % w; if (x > 0 && !m[i - 1] && !f[i - 1]) { f[i - 1] = true; q[b++] = i - 1; } if (x < w - 1 && !m[i + 1] && !f[i + 1]) { f[i + 1] = true; q[b++] = i + 1; } if (i >= w && !m[i - w] && !f[i - w]) { f[i - w] = true; q[b++] = i - w; } if (i < n - w && !m[i + w] && !f[i + w]) { f[i + w] = true; q[b++] = i + w; } }
    for (int i = 0; i < n; i++) if (!f[i]) m[i] = true;
  }

  /** Envoltória convexa da mancha, reduzida a 4 lados com o menor acréscimo de área. */
  private static float[] quadrilatero(int[] pts, int n, int w) {
    java.util.TreeMap<Integer, int[]> lin = new java.util.TreeMap<Integer, int[]>();
    for (int k = 0; k < n; k++) { int x = pts[k] % w, y = pts[k] / w; int[] e = lin.get(y); if (e == null) lin.put(y, new int[]{x, x}); else { if (x < e[0]) e[0] = x; if (x > e[1]) e[1] = x; } }
    java.util.List<double[]> v = new java.util.ArrayList<double[]>(); for (java.util.Map.Entry<Integer, int[]> e : lin.entrySet()) { v.add(new double[]{e.getValue()[0], e.getKey()}); if (e.getValue()[1] != e.getValue()[0]) v.add(new double[]{e.getValue()[1], e.getKey()}); }
    java.util.Collections.sort(v, new java.util.Comparator<double[]>() { public int compare(double[] a, double[] b) { return a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]); } });
    int m = v.size(); if (m < 4) return null; double[][] hu = new double[2 * m][]; int k = 0;
    for (int i = 0; i < m; i++) { while (k >= 2 && vet(hu[k - 2], hu[k - 1], v.get(i)) <= 0) k--; hu[k++] = v.get(i); }
    for (int i = m - 2, t = k + 1; i >= 0; i--) { while (k >= t && vet(hu[k - 2], hu[k - 1], v.get(i)) <= 0) k--; hu[k++] = v.get(i); }
    java.util.List<double[]> p = new java.util.ArrayList<double[]>(Arrays.asList(hu).subList(0, k - 1));
    while (p.size() > 4) {
      int s = p.size(), bi = -1; double ba = 1e18; double[] bp = null;
      for (int i = 0; i < s; i++) { // remove o lado i -> i+1
        double[] a = p.get((i + s - 1) % s), b = p.get(i), c = p.get((i + 1) % s), d = p.get((i + 2) % s); double ux = b[0] - a[0], uy = b[1] - a[1], vx = c[0] - d[0], vy = c[1] - d[1], det = ux * vy - uy * vx; if (det >= -1e-9) continue;
        double t = ((c[0] - b[0]) * vy - (c[1] - b[1]) * vx) / det; if (t < 0) continue; double[] q = {b[0] + ux * t, b[1] + uy * t}; double ar = Math.abs(vet(b, q, c)) / 2; if (ar < ba) { ba = ar; bi = i; bp = q; }
      }
      if (bi < 0) return null; int j = (bi + 1) % s; p.set(bi, bp); p.remove(j);
    }
    if (p.size() != 4) return null; float[] q = new float[8]; for (int i = 0; i < 4; i++) { q[2 * i] = (float) p.get(i)[0]; q[2 * i + 1] = (float) p.get(i)[1]; } return convexo(q) ? q : null;
  }
  private static double vet(double[] a, double[] b, double[] c) { return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]); }

  /** Verdadeiro se a imagem parece fotografia (e não papel com texto): pouca área clara e sem cor. */
  public static boolean pareceFoto(int[] px) {
    int[] hist = new int[256]; for (int c : px) hist[Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255))]++; int s = 0, claro = 255; while (claro > 0 && (s += hist[claro]) < px.length / 10) claro--;
    int papel = 0; for (int c : px) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, a = Math.max(r, Math.max(g, b)), i = Math.min(r, Math.min(g, b)); if (a > claro * .62f && a - i < a * .28f) papel++; }
    return papel < px.length * .5f;
  }

  // ---------- Filtros ----------
  public static final int ORIGINAL = 0, COR = 1, CINZA = 2, PB = 3;

  /** Mapa da iluminação do papel: por blocos, o tom claro local de cada canal. */
  public static final class Luz { int gw, gh; float[][] c; }

  /** Estima a luz a partir de uma versão reduzida da página (lado maior perto de 800 px). */
  public static Luz luz(int[] px, int w, int h) {
    int bl = 10; Luz l = new Luz(); l.gw = Math.max(2, (w + bl - 1) / bl); l.gh = Math.max(2, (h + bl - 1) / bl); l.c = new float[3][];
    for (int k = 0; k < 3; k++) {
      int sh = 16 - 8 * k; float[] m = new float[l.gw * l.gh]; int[] hist = new int[256];
      for (int gy = 0; gy < l.gh; gy++) for (int gx = 0; gx < l.gw; gx++) {
        Arrays.fill(hist, 0); int q = 0;
        for (int y = Math.min(gy * bl, h - 1); y < Math.min(h, gy * bl + bl); y++) for (int x = Math.min(gx * bl, w - 1); x < Math.min(w, gx * bl + bl); x++) { hist[px[y * w + x] >> sh & 255]++; q++; }
        int alvo = Math.max(1, q * 15 / 100), s = 0, v = 255;
        while (v > 0 && (s += hist[v]) < alvo) v--;
        m[gy * l.gw + gx] = v;
      }
      m = extremo(m, l.gw, l.gh, 2, true); m = extremo(m, l.gw, l.gh, 2, false);
      l.c[k] = m;
    }
    // Só o papel informa a luz: blocos bem mais escuros que a vizinhança (fotos, tarjas) são ignorados e preenchidos pelos vizinhos.
    int n = l.gw * l.gh, papel = 0; float[] y = new float[n]; boolean[] ok = new boolean[n];
    for (int i = 0; i < n; i++) y[i] = .3f * l.c[0][i] + .59f * l.c[1][i] + .11f * l.c[2][i];
    float[] viz = extremo(y, l.gw, l.gh, 10, true), ord = y.clone(); Arrays.sort(ord); float claro = ord[n * 9 / 10];
    for (int i = 0; i < n; i++) { ok[i] = y[i] > .56f * viz[i] && y[i] > .3f * claro; if (ok[i]) papel++; }
    // Também ignora blocos de cor diferente da cor do papel (figuras, áreas coloridas).
    float[] rr = new float[papel], bb = new float[papel]; int e = 0;
    for (int i = 0; i < n; i++) if (ok[i]) { rr[e] = l.c[0][i] / Math.max(1, y[i]); bb[e++] = l.c[2][i] / Math.max(1, y[i]); }
    Arrays.sort(rr); Arrays.sort(bb);
    if (papel > 0) { float mr = rr[papel / 2], mb = bb[papel / 2];
      for (int i = 0; i < n; i++) if (ok[i] && Math.abs(l.c[0][i] / Math.max(1, y[i]) - mr) + Math.abs(l.c[2][i] / Math.max(1, y[i]) - mb) > .35f) { ok[i] = false; papel--; } }
    boolean[] borda = ok.clone();
    for (int gy = 0; gy < l.gh; gy++) for (int gx = 0; gx < l.gw; gx++) if (!ok[gy * l.gw + gx])
      for (int j = Math.max(0, gy - 1); j <= Math.min(l.gh - 1, gy + 1); j++) for (int i = Math.max(0, gx - 1); i <= Math.min(l.gw - 1, gx + 1); i++) borda[j * l.gw + i] = false;
    int resta = 0; for (boolean v : borda) if (v) resta++;
    if (resta > n / 10) ok = borda;
    if (papel < n / 10) for (int k = 0; k < 3; k++) Arrays.fill(l.c[k], claro);
    else for (boolean falta = true; falta; ) {
      falta = false; boolean[] prox = ok.clone();
      for (int gy = 0; gy < l.gh; gy++) for (int gx = 0; gx < l.gw; gx++) {
        int o = gy * l.gw + gx; if (ok[o]) continue;
        float[] q = new float[3]; int c = 0;
        for (int j = Math.max(0, gy - 1); j <= Math.min(l.gh - 1, gy + 1); j++) for (int i = Math.max(0, gx - 1); i <= Math.min(l.gw - 1, gx + 1); i++) {
          int v = j * l.gw + i; if (ok[v]) { c++; for (int k = 0; k < 3; k++) q[k] += l.c[k][v]; } }
        if (c == 0) falta = true; else { prox[o] = true; for (int k = 0; k < 3; k++) l.c[k][o] = q[k] / c; }
      }
      ok = prox;
    }
    for (int k = 0; k < 3; k++) {
      l.c[k] = media(media(l.c[k], l.gw, l.gh, 2), l.gw, l.gh, 2);
      for (int i = 0; i < n; i++) l.c[k][i] = Math.max(l.c[k][i], 30);
    }
    return l;
  }

  private static float[] extremo(float[] a, int w, int h, int r, boolean max) {
    float[] t = new float[a.length], s = new float[a.length];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      float v = a[y * w + x];
      for (int k = Math.max(0, x - r); k <= Math.min(w - 1, x + r); k++) v = max ? Math.max(v, a[y * w + k]) : Math.min(v, a[y * w + k]);
      t[y * w + x] = v;
    }
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      float v = t[y * w + x];
      for (int k = Math.max(0, y - r); k <= Math.min(h - 1, y + r); k++) v = max ? Math.max(v, t[k * w + x]) : Math.min(v, t[k * w + x]);
      s[y * w + x] = v;
    }
    return s;
  }
  private static float[] media(float[] a, int w, int h, int r) {
    float[] s = new float[a.length];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      float q = 0; int n = 0;
      for (int j = Math.max(0, y - r); j <= Math.min(h - 1, y + r); j++) for (int i = Math.max(0, x - r); i <= Math.min(w - 1, x + r); i++) { q += a[j * w + i]; n++; }
      s[y * w + x] = q / n;
    }
    return s;
  }

  private static final int[] CURVA_COR = curva(.12f, .92f), CURVA_CINZA = curva(.15f, .90f), CURVA_PB = curva(.56f, .76f);
  /** Curva suave de 0 a 1023 (normalizado) para 0 a 255. */
  private static int[] curva(float a, float b) {
    int[] t = new int[1024];
    for (int i = 0; i < 1024; i++) {
      float v = Math.max(0, Math.min(1, (i / 1023f - a) / (b - a)));
      if (b - a < .5f) v = v * v * (3 - 2 * v);
      t[i] = Math.round(255 * v);
    }
    return t;
  }

  /** Aplica o filtro a uma faixa de linhas (y0 em diante) de uma página w x h. Altera px no lugar. */
  public static void filtrar(int[] px, int w, int h, int y0, int linhas, Luz l, int filtro) {
    if (filtro == ORIGINAL) return;
    float[][] lin = new float[3][w];
    for (int y = 0; y < linhas; y++) {
      float gy = Math.max(0, Math.min(l.gh - 1.001f, (y0 + y + .5f) * l.gh / h - .5f)); int j = (int) gy; float fy = gy - j;
      for (int k = 0; k < 3; k++) for (int x = 0; x < w; x++) {
        float gx = Math.max(0, Math.min(l.gw - 1.001f, (x + .5f) * l.gw / w - .5f)); int i = (int) gx; float fx = gx - i; float[] c = l.c[k]; int b = j * l.gw + i;
        lin[k][x] = 1000f / ((c[b] * (1 - fx) + c[b + 1] * fx) * (1 - fy) + (c[b + l.gw] * (1 - fx) + c[b + l.gw + 1] * fx) * fy);
      }
      for (int x = 0, o = y * w; x < w; x++, o++) {
        int c = px[o];
        int r = Math.min(1023, (int) ((c >> 16 & 255) * lin[0][x])), g = Math.min(1023, (int) ((c >> 8 & 255) * lin[1][x])), b = Math.min(1023, (int) ((c & 255) * lin[2][x]));
        if (filtro == COR) px[o] = 0xff000000 | CURVA_COR[r] << 16 | CURVA_COR[g] << 8 | CURVA_COR[b];
        else { int v = (filtro == PB ? CURVA_PB : CURVA_CINZA)[(77 * r + 150 * g + 29 * b) >> 8]; px[o] = 0xff000000 | v << 16 | v << 8 | v; }
      }
    }
  }
}
