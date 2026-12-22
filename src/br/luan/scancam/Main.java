package br.luan.scancam;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
/** Biblioteca: documentos agrupados por dia. */
public class Main extends Tela implements Motor.Ouvinte {
  private static boolean limpou;
  private LinearLayout lista, vazio; private String oculto;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s);
    if (!limpou) { limpou = true; Arquivo.limpar(this); for (File p : ouVazio(Provedor.pasta(this).listFiles())) { for (File f : ouVazio(p.listFiles())) f.delete(); p.delete(); } }
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(16), dp(24), dp(16));
    LinearLayout topo = linha(); topo.addView(medio("ScanCam", 24, cor(R.color.texto)), new LinearLayout.LayoutParams(0, -2, 1));
    topo.addView(acao("Importar", cor(R.color.acento), new Runnable() { public void run() { abrirGaleria(); } })); r.addView(topo);
    ScrollView rol = new ScrollView(this); rol.setVerticalScrollBarEnabled(false); rol.setFillViewport(true);
    FrameLayout q = new FrameLayout(this); lista = coluna(); q.addView(lista);
    vazio = coluna(); vazio.setGravity(Gravity.CENTER);
    TextView a = medio("Nenhum documento ainda", 15, cor(R.color.texto)), b = texto("Aponte a câmera para uma folha.\nO ScanCam acha as bordas e fotografa sozinho.", 13, cor(R.color.texto2)); a.setGravity(Gravity.CENTER); b.setGravity(Gravity.CENTER); b.setPadding(0, dp(8), 0, 0); vazio.addView(a); vazio.addView(b);
    q.addView(vazio, new FrameLayout.LayoutParams(-1, -1)); rol.addView(q); r.addView(rol, new LinearLayout.LayoutParams(-1, 0, 1));
    r.addView(barraDesfazer(), lp(-1, -2, 0, 0, 8, 0, 0));
    r.addView(primario("Digitalizar", new Runnable() { public void run() { startActivity(new Intent(Main.this, Captura.class)); } }), lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r);
  }
  private static File[] ouVazio(File[] f) { return f == null ? new File[0] : f; }
  @Override protected void onResume() { super.onResume(); Motor.ouvir(this); for (Arquivo.Doc d : Arquivo.lista(this)) Motor.pedirFaltantes(this, d.id); atualizar(); }
  @Override protected void onPause() { super.onPause(); fecharBarra(); Motor.parar(this); }
  public void mudou(String doc) { atualizar(); }

  private void atualizar() {
    lista.removeAllViews(); String dia = ""; int n = 0; SimpleDateFormat fd = new SimpleDateFormat("d 'de' MMMM 'de' yyyy", new Locale("pt", "BR")), fh = new SimpleDateFormat("HH:mm", Locale.US);
    String hoje = fd.format(new Date()), ontem = fd.format(new Date(System.currentTimeMillis() - 86400000L));
    for (final Arquivo.Doc d : Arquivo.lista(this)) {
      if (d.id.equals(oculto)) continue; List<Arquivo.Pagina> ps = Arquivo.paginas(this, d.id); if (ps.isEmpty()) continue;
      String k = fd.format(new Date(d.criado)); if (!k.equals(dia)) { dia = k; lista.addView(texto(k.equals(hoje) ? "Hoje" : k.equals(ontem) ? "Ontem" : k, 12, cor(R.color.texto2)), lp(-1, -2, 0, 0, n == 0 ? 16 : 32, 0, 4)); }
      else { View s = new View(this); s.setBackgroundColor(cor(R.color.linha)); lista.addView(s, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)))); }
      n++; LinearLayout l = linha(); l.setPadding(0, dp(12), 0, dp(12));
      ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.CENTER_CROP); im.setBackground(forma(cor(R.color.superficie2), 10, 0)); im.setClipToOutline(true);
      File f = Arquivo.pronta(this, d.id, ps.get(0)); if (f.exists()) Mini.mostrar(im, f, 200); l.addView(im, new LinearLayout.LayoutParams(dp(52), dp(52)));
      LinearLayout t = coluna(); TextView nome = texto(d.titulo, 15, cor(R.color.texto)); nome.setMaxLines(2); nome.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(nome);
      t.addView(texto((ps.size() == 1 ? "1 página" : ps.size() + " páginas") + ", " + fh.format(new Date(d.criado)), 12, cor(R.color.texto2)), lp(-2, -2, 0, 0, 4, 0, 0)); l.addView(t, lp(0, -2, 1, 16, 0, 0, 0));
      clique(l, new Runnable() { public void run() { startActivity(new Intent(Main.this, Documento.class).putExtra("doc", d.id)); } });
      l.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
        new android.app.AlertDialog.Builder(Main.this).setTitle(d.titulo).setItems(new String[]{"Excluir"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) { excluir(d.id); } }).show(); return true; } });
      lista.addView(l);
    }
    vazio.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
  }
  private void excluir(final String id) {
    fecharBarra(); oculto = id; atualizar();
    oferecerDesfazer("Documento excluído", new Runnable() { public void run() { oculto = null; atualizar(); } }, new Runnable() { public void run() { oculto = null; Arquivo.apagar(Main.this, id); } });
  }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d); if (q != GALERIA || r != RESULT_OK) return; List<Uri> us = escolhidas(d); if (us.isEmpty()) return;
    final String doc = Arquivo.criar(this).id;
    importar(us, doc, new Runnable() { public void run() { if (Arquivo.paginas(Main.this, doc).isEmpty()) Arquivo.apagar(Main.this, doc); else if (!isFinishing()) startActivity(new Intent(Main.this, Documento.class).putExtra("doc", doc)); } });
  }
}
