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
    area = new Area(this, cor(R.color.acento), getResources().getDisplayMetrics().density); float[] q = s == null ? null : s.getFloatArray("q"); area.itens.add(q != null ? q : p.cantos != null ? p.cantos.clone() : Motor.inteira()); area.ativo = 0; r.addView(area, lp(-1, 0, 1, 0, 8, 0, 8));
    TextView d = texto("Arraste os cantos até as bordas da folha", 13, cor(R.color.texto2)); d.setGravity(Gravity.CENTER); r.addView(d, lp(-1, -2, 0, 0, 0, 0, 16));
    LinearLayout b = linha(); b.addView(secundario("Detectar", new Runnable() { public void run() { if (area.b == null) return; float[] n = Motor.detectar(area.b); if (n == null) aviso("Não achei as bordas. Ajuste os cantos com o dedo."); else { area.itens.set(0, n); area.invalidate(); } } }), new LinearLayout.LayoutParams(0, -2, 1));
    b.addView(secundario("Foto inteira", new Runnable() { public void run() { area.itens.set(0, Motor.inteira()); area.invalidate(); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(b);
    r.addView(primario("Aplicar", new Runnable() { public void run() { Arquivo.Pagina a = Arquivo.pagina(Cantos.this, doc, pag); if (a != null) { Arquivo.ajustar(Cantos.this, doc, pag, area.itens.get(0).clone(), a.giro, a.filtro); Motor.pedir(Cantos.this, doc, pag); } finish(); } }), lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r); final java.io.File f = Arquivo.original(this, doc, pag);
    new Thread() { public void run() { final Bitmap m = Mini.ler(f, 1500); Motor.ui.post(new Runnable() { public void run() { if (m == null) { aviso("Não consegui abrir a foto original."); finish(); } else { area.b = m; area.invalidate(); } } }); } }.start();
  }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); if (area != null) o.putFloatArray("q", area.itens.get(0)); }

  /** Evita que o gesto de voltar do Android roube o arraste perto da borda (API 29+, por reflexão porque a base de compilação é antiga). */
  static void semGesto(View v, int w, int h) { try { View.class.getMethod("setSystemGestureExclusionRects", java.util.List.class).invoke(v, java.util.Collections.singletonList(new Rect(0, 0, w, h))); } catch (Exception e) { android.util.Log.w("ScanCam", e.toString()); } }
}
