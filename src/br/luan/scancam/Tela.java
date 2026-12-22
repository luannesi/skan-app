package br.luan.scancam;
import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
/** Base das telas: cores, botões, barra de desfazer e importação da galeria. */
abstract class Tela extends Activity {
  static final int GALERIA = 7, VARIOS = 8, SALVAR = 9;
  int cor(int id) { return getResources().getColor(id, getTheme()); }
  int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
  GradientDrawable forma(int fundo, int raio, int borda) { GradientDrawable g = new GradientDrawable(); g.setColor(fundo); g.setCornerRadius(dp(raio)); if (borda != 0) g.setStroke(dp(1), borda); return g; }
  TextView texto(String t, int sp, int cor) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(cor); return v; }
  TextView medio(String t, int sp, int cor) { TextView v = texto(t, sp, cor); v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return v; }
  static void clique(View v, final Runnable r) { v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { r.run(); } }); }
  TextView acao(String t, int cor, Runnable r) { TextView v = texto(t, 15, cor); v.setGravity(Gravity.CENTER); v.setMinHeight(dp(44)); v.setMinWidth(dp(44)); v.setPadding(dp(8), 0, dp(8), 0); clique(v, r); return v; }
  TextView primario(String t, Runnable r) { TextView v = medio(t, 15, cor(R.color.sobre_acento)); v.setGravity(Gravity.CENTER); v.setMinHeight(dp(48)); v.setPadding(dp(24), 0, dp(24), 0); v.setBackground(forma(cor(R.color.acento), 10, 0)); clique(v, r); return v; }
  TextView secundario(String t, Runnable r) { TextView v = texto(t, 15, cor(R.color.texto)); v.setGravity(Gravity.CENTER); v.setMinHeight(dp(48)); v.setPadding(dp(16), 0, dp(16), 0); v.setBackground(forma(0, 10, cor(R.color.linha_forte))); clique(v, r); return v; }
  LinearLayout.LayoutParams lp(int w, int h, float peso, int esq, int topo, int dir, int baixo) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, peso); p.setMargins(dp(esq), dp(topo), dp(dir), dp(baixo)); return p; }
  LinearLayout linha() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
  LinearLayout coluna() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }

  LinearLayout preparar() {
    boolean noite = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    getWindow().setStatusBarColor(cor(R.color.fundo)); getWindow().setNavigationBarColor(cor(R.color.fundo));
    if (!noite) getWindow().getDecorView().setSystemUiVisibility(0x2000 | 0x10);
    LinearLayout r = coluna(); r.setBackgroundColor(cor(R.color.fundo)); return r;
  }

  // Desfazer: a exclusão definitiva só acontece quando a barra some.
  private LinearLayout barra; private TextView barraTxt; private Runnable desfazer, confirmar;
  private final Runnable some = new Runnable() { public void run() { fecharBarra(); } };
  View barraDesfazer() {
    barra = linha(); barra.setVisibility(View.GONE); barra.setPadding(dp(16), 0, dp(8), 0); barra.setBackground(forma(cor(R.color.superficie), 10, cor(R.color.linha_forte)));
    barraTxt = texto("", 15, cor(R.color.texto)); barra.addView(barraTxt, new LinearLayout.LayoutParams(0, -2, 1));
    barra.addView(acao("Desfazer", cor(R.color.acento), new Runnable() { public void run() { Runnable d = desfazer; desfazer = confirmar = null; Motor.ui.removeCallbacks(some); barra.setVisibility(View.GONE); if (d != null) d.run(); } }));
    return barra;
  }
  void oferecerDesfazer(String t, Runnable volta, Runnable fim) { fecharBarra(); barraTxt.setText(t); desfazer = volta; confirmar = fim; barra.setVisibility(View.VISIBLE); Motor.ui.postDelayed(some, 6000); }
  void fecharBarra() { Motor.ui.removeCallbacks(some); Runnable c = confirmar; desfazer = confirmar = null; if (barra != null) barra.setVisibility(View.GONE); if (c != null) c.run(); }

  void abrirGaleria() {
    try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), GALERIA); }
    catch (ActivityNotFoundException e) { aviso("Nenhum app de arquivos encontrado."); }
  }
  static List<Uri> escolhidas(Intent d) {
    List<Uri> l = new ArrayList<Uri>(); if (d == null) return l; ClipData c = d.getClipData();
    if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri()); else if (d.getData() != null) l.add(d.getData()); return l;
  }
  /** Copia as imagens para o documento, na ordem escolhida, e chama fim (na tela principal) com o número de falhas. */
  void importar(final List<Uri> us, final String doc, final Runnable fim) {
    final Context c = getApplicationContext();
    Motor.fila.execute(new Runnable() { public void run() {
      int falhas = 0;
      for (Uri u : us) {
        Arquivo.Pagina p = new Arquivo.Pagina(); File f = Arquivo.camera(c, doc, p.id);
        try { InputStream e = c.getContentResolver().openInputStream(u); if (e == null) throw new IOException(); try { copiar(e, f); } finally { e.close(); } Arquivo.incluir(c, doc, p, -1); Motor.pedir(c, doc, p.id); }
        catch (Exception e) { f.delete(); falhas++; }
      }
      final int n = falhas; Motor.ui.post(new Runnable() { public void run() { if (n > 0) Toast.makeText(c, n == 1 ? "Não consegui abrir uma das imagens." : "Não consegui abrir " + n + " imagens.", Toast.LENGTH_LONG).show(); fim.run(); } });
    } });
  }
  static void copiar(InputStream e, File f) throws IOException { FileOutputStream o = new FileOutputStream(f); try { byte[] b = new byte[65536]; int n; while ((n = e.read(b)) > 0) o.write(b, 0, n); } finally { o.close(); } }
  static File pastaVarios(Context c) { File p = new File(c.getCacheDir(), "varios"); p.mkdirs(); return p; }
  /** Copia as fotos escolhidas e abre a tela que separa os itens de cada uma. */
  void separarDaGaleria(final List<Uri> us, final String doc) {
    final Context c = getApplicationContext();
    Motor.fila.execute(new Runnable() { public void run() {
      final ArrayList<String> l = new ArrayList<String>();
      for (Uri u : us) { File f = new File(pastaVarios(c), UUID.randomUUID() + ".jpg"); try { InputStream e = c.getContentResolver().openInputStream(u); if (e == null) throw new IOException(); try { copiar(e, f); } finally { e.close(); } l.add(f.getPath()); } catch (Exception e) { f.delete(); } }
      Motor.ui.post(new Runnable() { public void run() { if (l.size() < us.size()) Toast.makeText(c, "Não consegui abrir todas as imagens.", Toast.LENGTH_LONG).show(); if (!l.isEmpty() && !isFinishing()) abrirVarios(l, doc); } });
    } });
  }
  void abrirVarios(ArrayList<String> fotos, String doc) { startActivityForResult(new Intent(this, Varios.class).putStringArrayListExtra("fotos", fotos).putExtra("doc", doc), VARIOS); }
  TextView chip(String t, boolean on, Runnable r) { TextView v = texto(t, 13, cor(on ? R.color.acento : R.color.texto2)); v.setGravity(Gravity.CENTER); v.setMinHeight(dp(44)); v.setPadding(dp(16), 0, dp(16), 0); v.setSingleLine(true); v.setBackground(forma(on ? cor(R.color.acento_leve) : 0, 22, cor(on ? R.color.acento : R.color.linha_forte))); v.setSelected(on); clique(v, r); return v; }
  EditText campo(String dica, String valor) { EditText e = new EditText(this); e.setHint(dica); e.setText(valor); e.setSingleLine(true); e.setTextSize(15); e.setTextColor(cor(R.color.texto)); e.setHintTextColor(cor(R.color.texto2)); e.setMinHeight(dp(44)); e.setPadding(dp(16), dp(8), dp(16), dp(8)); e.setBackground(forma(cor(R.color.superficie), 10, cor(R.color.linha_forte))); return e; }
  void aviso(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }
}
