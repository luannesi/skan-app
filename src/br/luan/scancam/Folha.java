package br.luan.scancam;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
/** Uma página: visualização com zoom, filtros, recorte, giro, ordem e exclusão. */
public class Folha extends Tela implements Motor.Ouvinte {
  private static final String[] FILTROS = {"Original", "Cor", "Cinza", "Preto e branco"};
  private String doc, pag, mostrado; private Zoom zoom; private TextView estado, nome; private LinearLayout chips;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); doc = getIntent().getStringExtra("doc"); pag = getIntent().getStringExtra("pag"); if (!Arquivo.existe(this, doc) || Arquivo.pagina(this, doc, pag) == null) { finish(); return; }
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16)); LinearLayout topo = linha();
    TextView v = acao("Voltar", cor(R.color.acento), new Runnable() { public void run() { finish(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v);
    nome = texto("", 15, cor(R.color.texto2)); nome.setGravity(Gravity.CENTER); topo.addView(nome, new LinearLayout.LayoutParams(0, -2, 1));
    topo.addView(acao("Excluir", cor(R.color.perigo), new Runnable() { public void run() { setResult(RESULT_OK, new Intent().putExtra("excluir", pag)); finish(); } })); r.addView(topo);
    FrameLayout q = new FrameLayout(this); q.setBackground(forma(cor(R.color.superficie2), 16, 0)); q.setClipToOutline(true); zoom = new Zoom(this); q.addView(zoom, new FrameLayout.LayoutParams(-1, -1));
    estado = texto("Preparando", 13, cor(R.color.texto2)); estado.setPadding(dp(12), dp(4), dp(12), dp(4)); estado.setBackground(forma(cor(R.color.superficie), 16, cor(R.color.linha))); FrameLayout.LayoutParams le = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); le.bottomMargin = dp(16); q.addView(estado, le);
    r.addView(q, lp(-1, 0, 1, 0, 8, 0, 16));
    HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); chips = linha(); hs.addView(chips); r.addView(hs);
    LinearLayout a = linha();
    a.addView(secundario("Recortar", new Runnable() { public void run() { if (Arquivo.original(Folha.this, doc, pag).exists()) startActivity(new Intent(Folha.this, Cantos.class).putExtra("doc", doc).putExtra("pag", pag)); else aviso("A página ainda está sendo preparada."); } }), new LinearLayout.LayoutParams(0, -2, 1));
    a.addView(secundario("Girar", new Runnable() { public void run() { Arquivo.Pagina p = Arquivo.pagina(Folha.this, doc, pag); if (p != null) mudar((p.giro + 90) % 360, p.filtro); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(a, lp(-1, -2, 0, 0, 16, 0, 0));
    LinearLayout o = linha(); o.addView(acao("Mover para antes", cor(R.color.acento), new Runnable() { public void run() { mover(-1); } }), new LinearLayout.LayoutParams(0, -2, 1)); o.addView(acao("Mover para depois", cor(R.color.acento), new Runnable() { public void run() { mover(1); } }), new LinearLayout.LayoutParams(0, -2, 1)); r.addView(o, lp(-1, -2, 0, 0, 8, 0, 0));
    setContentView(r);
  }
  @Override protected void onResume() { super.onResume(); if (isFinishing()) return; Motor.ouvir(this); Motor.pedir(this, doc, pag); atualizar(); }
  @Override protected void onPause() { super.onPause(); Motor.parar(this); }
  public void mudou(String d) { if (d.equals(doc)) atualizar(); }
  private int posicao() { List<Arquivo.Pagina> l = Arquivo.paginas(this, doc); for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(pag)) return i; return -1; }
  private void mover(int d) { int i = posicao(); Arquivo.mover(this, doc, i, i + d); atualizar(); }
  private void mudar(int giro, int filtro) { Arquivo.Pagina p = Arquivo.pagina(this, doc, pag); if (p == null || p.cantos == null) { aviso("A página ainda está sendo preparada."); return; } Arquivo.ajustar(this, doc, pag, p.cantos, giro, filtro); Motor.pedir(this, doc, pag); atualizar(); }
  private void atualizar() {
    final Arquivo.Pagina p = Arquivo.pagina(this, doc, pag); if (p == null) return; nome.setText("Página " + (posicao() + 1) + " de " + Arquivo.paginas(this, doc).size()); chips.removeAllViews();
    for (int i = 0; i < FILTROS.length; i++) { final int f = i; boolean on = i == p.filtro; TextView t = texto(FILTROS[i], 13, cor(on ? R.color.acento : R.color.texto2)); t.setGravity(Gravity.CENTER); t.setMinHeight(dp(44)); t.setPadding(dp(16), 0, dp(16), 0); t.setBackground(forma(on ? cor(R.color.acento_leve) : 0, 22, cor(on ? R.color.acento : R.color.linha_forte))); t.setSelected(on); clique(t, new Runnable() { public void run() { mudar(p.giro, f); } }); chips.addView(t, lp(-2, -2, 0, 0, 0, 8, 0)); }
    final File f = Arquivo.pronta(this, doc, p); boolean ok = f.exists(); estado.setVisibility(ok ? View.GONE : View.VISIBLE); estado.setText(p.erro ? "Não consegui ler esta foto" : "Preparando");
    if (ok && !f.getPath().equals(mostrado)) { mostrado = f.getPath(); new Thread() { public void run() { final Bitmap b = Mini.ler(f, 1700); if (b != null) Motor.ui.post(new Runnable() { public void run() { if (f.getPath().equals(mostrado)) zoom.mostrar(b); } }); } }.start(); }
  }

  /** Imagem ajustada à tela, com pinça para ampliar e toque duplo para alternar. */
  static final class Zoom extends View {
    private Bitmap b; private float e = 1, x, y; private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG); private final ScaleGestureDetector pinca; private final GestureDetector gesto;
    Zoom(Context c) {
      super(c);
      pinca = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() { public boolean onScale(ScaleGestureDetector d) { ampliar(d.getScaleFactor(), d.getFocusX(), d.getFocusY()); return true; } });
      gesto = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
        public boolean onDown(MotionEvent m) { return true; }
        public boolean onScroll(MotionEvent a, MotionEvent m, float dx, float dy) { x -= dx; y -= dy; prender(); return true; }
        public boolean onDoubleTap(MotionEvent m) { if (e > 1.05f) { e = 1; x = y = 0; prender(); } else ampliar(2.5f, m.getX(), m.getY()); return true; } });
    }
    void mostrar(Bitmap n) { boolean igual = b != null && Math.abs(b.getWidth() / (float) b.getHeight() - n.getWidth() / (float) n.getHeight()) < .01f; b = n; if (!igual) { e = 1; x = y = 0; } invalidate(); }
    private float base() { return b == null ? 1 : Math.min((getWidth() - 32) / (float) b.getWidth(), (getHeight() - 32) / (float) b.getHeight()); }
    private void ampliar(float f, float fx, float fy) { float n = Math.max(1, Math.min(6, e * f)); f = n / e; float cx = fx - getWidth() / 2f, cy = fy - getHeight() / 2f; x = cx - (cx - x) * f; y = cy - (cy - y) * f; e = n; prender(); }
    private void prender() { if (b == null) return; float s = base() * e, mx = Math.max(0, (b.getWidth() * s - getWidth()) / 2 + 16), my = Math.max(0, (b.getHeight() * s - getHeight()) / 2 + 16); if (e <= 1.001f) mx = my = 0; x = Math.max(-mx, Math.min(mx, x)); y = Math.max(-my, Math.min(my, y)); invalidate(); }
    @Override public boolean onTouchEvent(MotionEvent m) { pinca.onTouchEvent(m); if (!pinca.isInProgress()) gesto.onTouchEvent(m); return true; }
    @Override protected void onDraw(Canvas c) { if (b == null) return; float s = base() * e; Matrix m = new Matrix(); m.setScale(s, s); m.postTranslate(getWidth() / 2f + x - b.getWidth() * s / 2, getHeight() / 2f + y - b.getHeight() * s / 2); c.drawBitmap(b, m, p); }
  }
}
