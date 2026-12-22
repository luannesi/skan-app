package br.luan.scancam;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;
/** Foto com um ou mais quadriláteros ajustáveis. O item ativo mostra os cantos; arrastar um canto abre a lupa. */
final class Area extends View {
  Bitmap b; final List<float[]> itens = new ArrayList<float[]>(); int ativo = -1; boolean varios; Runnable mudou;
  private final float d; private int preso = -1; private boolean arrasto; private float ox, oy, esc, ix, iy, tx, ty;
  private final Paint linha = new Paint(1), ponto = new Paint(1), foto = new Paint(Paint.FILTER_BITMAP_FLAG), veu = new Paint(1), num = new Paint(1), leve = new Paint(1);
  Area(Context c, int cor, float dens) { super(c); d = dens; linha.setColor(cor); linha.setStyle(Paint.Style.STROKE); linha.setStrokeWidth(2 * d); linha.setStrokeJoin(Paint.Join.ROUND); ponto.setColor(Color.WHITE); veu.setColor(0x80000000); leve.setColor(cor); leve.setAlpha(60); num.setColor(Color.WHITE); num.setTextSize(15 * d); num.setTextAlign(Paint.Align.CENTER); }
  @Override protected void onSizeChanged(int w, int h, int a, int c) { Cantos.semGesto(this, w, h); }
  private void medir() { float m = 20 * d; esc = Math.min((getWidth() - 2 * m) / b.getWidth(), (getHeight() - 2 * m) / b.getHeight()); ix = (getWidth() - b.getWidth() * esc) / 2; iy = (getHeight() - b.getHeight() * esc) / 2; }
  private float px(float[] q, int i) { return ix + q[2 * i] * b.getWidth() * esc; } private float py(float[] q, int i) { return iy + q[2 * i + 1] * b.getHeight() * esc; }
  private Path caminho(float[] q) { Path p = new Path(); p.moveTo(px(q, 0), py(q, 0)); for (int i = 1; i < 4; i++) p.lineTo(px(q, i), py(q, i)); p.close(); return p; }
  @Override protected void onDraw(Canvas c) {
    if (b == null) return; medir(); Matrix m = new Matrix(); m.setScale(esc, esc); m.postTranslate(ix, iy); c.drawBitmap(b, m, foto);
    c.save(); for (float[] q : itens) c.clipPath(caminho(q), Region.Op.DIFFERENCE); c.drawRect(ix, iy, ix + b.getWidth() * esc, iy + b.getHeight() * esc, veu); c.restore();
    for (int k = 0; k < itens.size(); k++) { float[] q = itens.get(k); if (varios && k == ativo) c.drawPath(caminho(q), leve); c.drawPath(caminho(q), linha);
      if (varios) { float x = 0, y = 0; for (int i = 0; i < 4; i++) { x += px(q, i) / 4; y += py(q, i) / 4; } c.drawCircle(x, y, 14 * d, fundoNum()); c.drawText(String.valueOf(k + 1), x, y + 5.5f * d, num); } }
    if (ativo < 0 || ativo >= itens.size()) return; float[] q = itens.get(ativo); for (int i = 0; i < 4; i++) { c.drawCircle(px(q, i), py(q, i), 9 * d, ponto); c.drawCircle(px(q, i), py(q, i), 9 * d, linha); }
    if (preso < 0) return; float R = 52 * d, x = px(q, preso) < getWidth() / 2f ? getWidth() - R - 4 * d : R + 4 * d, y = R + 4 * d, z = Math.max(esc * 2.5f, 1); c.save(); Path k = new Path(); k.addCircle(x, y, R, Path.Direction.CW); c.clipPath(k); c.drawColor(Color.BLACK);
    m.setScale(z, z); m.postTranslate(x - q[2 * preso] * b.getWidth() * z, y - q[2 * preso + 1] * b.getHeight() * z); c.drawBitmap(b, m, foto);
    for (int s = -1; s <= 1; s += 2) { int o = (preso + s + 4) % 4; c.drawLine(x, y, x + (px(q, o) - px(q, preso)) / esc * z, y + (py(q, o) - py(q, preso)) / esc * z, linha); }
    c.restore(); c.drawCircle(x, y, R, linha);
  }
  private Paint fundoNum() { Paint p = new Paint(1); p.setColor(0xCC0B0B0B); return p; }
  @Override public boolean onTouchEvent(MotionEvent e) {
    if (b == null) return true; medir();
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: preso = -1; arrasto = false; tx = e.getX(); ty = e.getY();
        if (ativo >= 0 && ativo < itens.size()) { float[] q = itens.get(ativo); float m = (varios ? 32 : 56) * d; for (int i = 0; i < 4; i++) { float v = (float) Math.hypot(tx - px(q, i), ty - py(q, i)); if (v < m) { m = v; preso = i; } } if (preso >= 0) { ox = px(q, preso) - tx; oy = py(q, preso) - ty; } }
        break;
      case MotionEvent.ACTION_MOVE: if (Math.hypot(e.getX() - tx, e.getY() - ty) > 6 * d) arrasto = true;
        if (preso >= 0 && arrasto) { float[] n = itens.get(ativo).clone(); n[2 * preso] = lim((e.getX() + ox - ix) / (b.getWidth() * esc)); n[2 * preso + 1] = lim((e.getY() + oy - iy) / (b.getHeight() * esc)); if (Visao.convexo(n)) itens.set(ativo, n); }
        break;
      case MotionEvent.ACTION_UP:
        if (varios && !arrasto && preso < 0) { float x = (tx - ix) / (b.getWidth() * esc), y = (ty - iy) / (b.getHeight() * esc); int a = -1; for (int i = 0; i < itens.size(); i++) if (Visao.contem(itens.get(i), x, y)) a = i; ativo = a == ativo ? -1 : a; if (mudou != null) mudou.run(); }
        preso = -1; break;
      case MotionEvent.ACTION_CANCEL: preso = -1;
    }
    invalidate(); return true;
  }
  private static float lim(float v) { return Math.max(0, Math.min(1, v)); }
}
