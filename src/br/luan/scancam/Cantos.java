package br.luan.scancam;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
/** Ajuste manual dos quatro cantos, com lupa. */
public class Cantos extends Tela {
  private Area area; private String doc, pag;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); doc = getIntent().getStringExtra("doc"); pag = getIntent().getStringExtra("pag"); final Arquivo.Pagina p = Arquivo.existe(this, doc) ? Arquivo.pagina(this, doc, pag) : null; if (p == null) { finish(); return; }
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16)); LinearLayout topo = linha();
    TextView v = acao("Cancelar", cor(R.color.acento), new Runnable() { public void run() { finish(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v); topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); r.addView(topo);
    area = new Area(this, cor(R.color.acento), getResources().getDisplayMetrics().density); float[] q = s == null ? null : s.getFloatArray("q"); area.q = q != null ? q : p.cantos != null ? p.cantos.clone() : Motor.inteira(); r.addView(area, lp(-1, 0, 1, 0, 8, 0, 8));
    TextView d = texto("Arraste os cantos até as bordas da folha", 13, cor(R.color.texto2)); d.setGravity(Gravity.CENTER); r.addView(d, lp(-1, -2, 0, 0, 0, 0, 16));
    LinearLayout b = linha(); b.addView(secundario("Detectar", new Runnable() { public void run() { if (area.b == null) return; float[] n = Motor.detectar(area.b); if (n == null) aviso("Não achei as bordas. Ajuste os cantos com o dedo."); else { area.q = n; area.invalidate(); } } }), new LinearLayout.LayoutParams(0, -2, 1));
    b.addView(secundario("Foto inteira", new Runnable() { public void run() { area.q = Motor.inteira(); area.invalidate(); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(b);
    r.addView(primario("Aplicar", new Runnable() { public void run() { Arquivo.Pagina a = Arquivo.pagina(Cantos.this, doc, pag); if (a != null) { Arquivo.ajustar(Cantos.this, doc, pag, area.q.clone(), a.giro, a.filtro); Motor.pedir(Cantos.this, doc, pag); } finish(); } }), lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r); final java.io.File f = Arquivo.original(this, doc, pag);
    new Thread() { public void run() { final Bitmap m = Mini.ler(f, 1500); Motor.ui.post(new Runnable() { public void run() { if (m == null) { aviso("Não consegui abrir a foto original."); finish(); } else { area.b = m; area.invalidate(); } } }); } }.start();
  }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); if (area != null) o.putFloatArray("q", area.q); }

  static final class Area extends View {
    Bitmap b; float[] q; private final float d; private int preso = -1; private float ox, oy, esc, ix, iy; private final Paint linha = new Paint(1), ponto = new Paint(1), foto = new Paint(Paint.FILTER_BITMAP_FLAG), veu = new Paint(1);
    Area(Context c, int cor, float dens) { super(c); d = dens; linha.setColor(cor); linha.setStyle(Paint.Style.STROKE); linha.setStrokeWidth(2 * d); linha.setStrokeJoin(Paint.Join.ROUND); ponto.setColor(Color.WHITE); veu.setColor(0x80000000); }
    @Override protected void onSizeChanged(int w, int h, int a, int c) { if (android.os.Build.VERSION.SDK_INT >= 29) Cantos.semGesto(this, w, h); }
    private void medir() { float m = 20 * d; esc = Math.min((getWidth() - 2 * m) / b.getWidth(), (getHeight() - 2 * m) / b.getHeight()); ix = (getWidth() - b.getWidth() * esc) / 2; iy = (getHeight() - b.getHeight() * esc) / 2; }
    private float px(int i) { return ix + q[2 * i] * b.getWidth() * esc; } private float py(int i) { return iy + q[2 * i + 1] * b.getHeight() * esc; }
    @Override protected void onDraw(Canvas c) {
      if (b == null) return; medir(); Matrix m = new Matrix(); m.setScale(esc, esc); m.postTranslate(ix, iy); c.drawBitmap(b, m, foto);
      Path p = new Path(); p.moveTo(px(0), py(0)); for (int i = 1; i < 4; i++) p.lineTo(px(i), py(i)); p.close(); Path f = new Path(); f.setFillType(Path.FillType.EVEN_ODD); f.addRect(ix, iy, ix + b.getWidth() * esc, iy + b.getHeight() * esc, Path.Direction.CW); f.addPath(p); c.drawPath(f, veu); c.drawPath(p, linha);
      for (int i = 0; i < 4; i++) { c.drawCircle(px(i), py(i), 9 * d, ponto); c.drawCircle(px(i), py(i), 9 * d, linha); }
      if (preso < 0) return; float R = 52 * d, x = px(preso) < getWidth() / 2f ? getWidth() - R - 4 * d : R + 4 * d, y = R + 4 * d, z = Math.max(esc * 2.5f, 1); c.save(); Path k = new Path(); k.addCircle(x, y, R, Path.Direction.CW); c.clipPath(k); c.drawColor(Color.BLACK);
      m.setScale(z, z); m.postTranslate(x - q[2 * preso] * b.getWidth() * z, y - q[2 * preso + 1] * b.getHeight() * z); c.drawBitmap(b, m, foto);
      for (int s = -1; s <= 1; s += 2) { int o = (preso + s + 4) % 4; c.drawLine(x, y, x + (px(o) - px(preso)) / esc * z, y + (py(o) - py(preso)) / esc * z, linha); }
      c.restore(); c.drawCircle(x, y, R, linha);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (b == null) return true; medir();
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN: float m = 56 * d; preso = -1; for (int i = 0; i < 4; i++) { float v = (float) Math.hypot(e.getX() - px(i), e.getY() - py(i)); if (v < m) { m = v; preso = i; } } if (preso >= 0) { ox = px(preso) - e.getX(); oy = py(preso) - e.getY(); } break;
        case MotionEvent.ACTION_MOVE: if (preso >= 0) { float[] n = q.clone(); n[2 * preso] = lim((e.getX() + ox - ix) / (b.getWidth() * esc)); n[2 * preso + 1] = lim((e.getY() + oy - iy) / (b.getHeight() * esc)); if (Visao.convexo(n)) q = n; } break;
        case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: preso = -1;
      }
      invalidate(); return true;
    }
    private static float lim(float v) { return Math.max(0, Math.min(1, v)); }
  }
  /** Evita que o gesto de voltar do Android roube o arraste perto da borda (API 29+, por reflexão porque a base de compilação é antiga). */
  static void semGesto(View v, int w, int h) { try { View.class.getMethod("setSystemGestureExclusionRects", java.util.List.class).invoke(v, java.util.Collections.singletonList(new Rect(0, 0, w, h))); } catch (Exception e) { android.util.Log.w("ScanCam", e.toString()); } }
}
