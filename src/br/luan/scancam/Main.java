package br.luan.scancam;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.*;
import java.util.*;
/** Biblioteca: documentos agrupados por dia, com busca, pastas e favoritos. */
public class Main extends Tela implements Motor.Ouvinte {
  private static boolean limpou;
  private LinearLayout lista, vazio, chips; private TextView vazioT, vazioD; private EditText busca; private String filtro = "", termo = "";
  @Override public void onCreate(Bundle s) {
    super.onCreate(s);
    if (!limpou) { limpou = true; Arquivo.limpar(this); for (File p : ouVazio(Provedor.pasta(this).listFiles())) { for (File f : ouVazio(p.listFiles())) f.delete(); p.delete(); } for (File f : ouVazio(pastaVarios(this).listFiles())) f.delete(); }
    if (s != null) filtro = s.getString("filtro", "");
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(16), dp(24), dp(16)); r.setFocusableInTouchMode(true);
    LinearLayout topo = linha(); topo.addView(medio("ScanCam", 24, cor(R.color.texto)), new LinearLayout.LayoutParams(0, -2, 1));
    topo.addView(acao("Importar", cor(R.color.acento), new Runnable() { public void run() { importarMenu(); } })); topo.addView(acao("Mais", cor(R.color.acento), new Runnable() { public void run() {
      new AlertDialog.Builder(Main.this).setItems(new String[]{"Cópia no Google Drive", "Lixeira"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { startActivity(new Intent(Main.this, i == 0 ? Drive.class : Lixeira.class)); } }).show(); } })); r.addView(topo);
    busca = campo("Buscar por nome, pasta ou etiqueta", ""); busca.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence c, int a, int b, int d) {} public void onTextChanged(CharSequence c, int a, int b, int d) {} public void afterTextChanged(Editable e) { termo = e.toString(); atualizar(); } }); r.addView(busca, lp(-1, -2, 0, 0, 8, 0, 8));
    HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); chips = linha(); hs.addView(chips); r.addView(hs);
    ScrollView rol = new ScrollView(this); rol.setVerticalScrollBarEnabled(false); rol.setFillViewport(true); FrameLayout q = new FrameLayout(this); lista = coluna(); q.addView(lista);
    vazio = coluna(); vazio.setGravity(Gravity.CENTER); vazioT = medio("", 15, cor(R.color.texto)); vazioD = texto("", 13, cor(R.color.texto2)); vazioT.setGravity(Gravity.CENTER); vazioD.setGravity(Gravity.CENTER); vazioD.setPadding(0, dp(8), 0, 0); vazio.addView(vazioT); vazio.addView(vazioD);
    q.addView(vazio, new FrameLayout.LayoutParams(-1, -1)); rol.addView(q); r.addView(rol, new LinearLayout.LayoutParams(-1, 0, 1)); r.addView(barraDesfazer(), lp(-1, -2, 0, 0, 8, 0, 0));
    LinearLayout b = linha(); b.addView(secundario("Vários itens", new Runnable() { public void run() { camera(true); } }), new LinearLayout.LayoutParams(0, -2, 1)); b.addView(primario("Digitalizar", new Runnable() { public void run() { camera(false); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(b, lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r);
  }
  private void camera(boolean varios) { startActivity(new Intent(this, Captura.class).putExtra("varios", varios)); }
  private static File[] ouVazio(File[] f) { return f == null ? new File[0] : f; }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putString("filtro", filtro); }
  @Override protected void onResume() { super.onResume(); Motor.ouvir(this); for (Arquivo.Doc d : Arquivo.lista(this)) Motor.pedirFaltantes(this, d.id); if (Nuvem.ligada(this) && Nuvem.pendentes(this) > 0) Nuvem.agendar(this); atualizar(); }
  @Override protected void onPause() { super.onPause(); fecharBarra(); Motor.parar(this); }
  public void mudou(String doc) { if (!doc.equals("nuvem")) atualizar(); }

  static String simples(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT); }
  private boolean combina(Arquivo.Doc d) {
    if (filtro.equals("*") ? !d.favorito : !filtro.isEmpty() && !d.grupo.equalsIgnoreCase(filtro)) return false; String t = simples(d.titulo + " " + d.grupo + " " + d.etiquetas); for (String p : simples(termo).trim().split("\\s+")) if (!t.contains(p)) return false; return true;
  }
  private void filtrar(String f) { filtro = f; atualizar(); }
  private void atualizar() {
    List<String> gs = Arquivo.grupos(this); boolean fav = false; List<Arquivo.Doc> todos = Arquivo.lista(this); for (Arquivo.Doc d : todos) fav |= d.favorito; if (filtro.equals("*") ? !fav : !filtro.isEmpty() && !gs.contains(filtro)) filtro = "";
    chips.removeAllViews(); chips.setVisibility(gs.isEmpty() && !fav ? View.GONE : View.VISIBLE); chips.addView(chip("Todos", filtro.isEmpty(), new Runnable() { public void run() { filtrar(""); } }), lp(-2, -2, 0, 0, 0, 8, 0)); if (fav) chips.addView(chip("Favoritos", filtro.equals("*"), new Runnable() { public void run() { filtrar("*"); } }), lp(-2, -2, 0, 0, 0, 8, 0));
    for (final String g : gs) chips.addView(chip(g, filtro.equals(g), new Runnable() { public void run() { filtrar(g); } }), lp(-2, -2, 0, 0, 0, 8, 0));
    lista.removeAllViews(); String dia = ""; int n = 0; SimpleDateFormat fd = new SimpleDateFormat("d 'de' MMMM 'de' yyyy", new Locale("pt", "BR")), fh = new SimpleDateFormat("HH:mm", Locale.US); String hoje = fd.format(new Date()), ontem = fd.format(new Date(System.currentTimeMillis() - 86400000L));
    for (final Arquivo.Doc d : todos) {
      if (!combina(d)) continue; List<Arquivo.Pagina> ps = Arquivo.paginas(this, d.id); if (ps.isEmpty()) continue;
      String k = fd.format(new Date(d.criado)); if (!k.equals(dia)) { dia = k; lista.addView(texto(k.equals(hoje) ? "Hoje" : k.equals(ontem) ? "Ontem" : k, 12, cor(R.color.texto2)), lp(-1, -2, 0, 0, n == 0 ? 16 : 32, 0, 4)); }
      else { View s = new View(this); s.setBackgroundColor(cor(R.color.linha)); lista.addView(s, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)))); }
      n++; LinearLayout l = linha(); l.setPadding(0, dp(12), 0, dp(12)); ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.CENTER_CROP); im.setBackground(forma(cor(R.color.superficie2), 10, 0)); im.setClipToOutline(true);
      File f = Arquivo.pronta(this, d.id, ps.get(0)); if (f.exists()) Mini.mostrar(im, f, 200); l.addView(im, new LinearLayout.LayoutParams(dp(52), dp(52)));
      LinearLayout t = coluna(); TextView nome = texto(d.titulo, 15, cor(R.color.texto)); nome.setMaxLines(2); nome.setEllipsize(TextUtils.TruncateAt.END); t.addView(nome);
      TextView meta = texto((ps.size() == 1 ? "1 página" : ps.size() + " páginas") + ", " + fh.format(new Date(d.criado)) + (d.favorito ? ", favorito" : "") + (d.grupo.isEmpty() ? "" : ", " + d.grupo), 12, cor(R.color.texto2)); meta.setSingleLine(true); meta.setEllipsize(TextUtils.TruncateAt.END); t.addView(meta, lp(-2, -2, 0, 0, 4, 0, 0)); l.addView(t, lp(0, -2, 1, 16, 0, 0, 0));
      clique(l, new Runnable() { public void run() { startActivity(new Intent(Main.this, Documento.class).putExtra("doc", d.id)); } });
      l.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { new AlertDialog.Builder(Main.this).setTitle(d.titulo).setItems(new String[]{d.favorito ? "Tirar dos favoritos" : "Favoritar", "Excluir"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) { if (i == 0) { Arquivo.organizar(Main.this, d.id, d.grupo, d.etiquetas, !d.favorito); atualizar(); } else excluir(d.id); } }).show(); return true; } }); lista.addView(l);
    }
    boolean nada = todos.isEmpty(); vazioT.setText(nada ? "Nenhum documento ainda" : "Nada encontrado"); vazioD.setText(nada ? "Digitalize uma folha ou fotografe\nvários itens de uma vez sobre a mesa." : "Tente outro nome, pasta ou etiqueta."); vazio.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
  }
  private void excluir(final String id) { Arquivo.lixeira(this, id, true); atualizar(); oferecerDesfazer("Movido para a lixeira", new Runnable() { public void run() { Arquivo.lixeira(Main.this, id, false); atualizar(); } }, null); }
  private void importarMenu() { new AlertDialog.Builder(this).setTitle("Importar da galeria").setItems(new String[]{"Cada imagem é uma página", "Separar vários itens de cada imagem"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { getSharedPreferences("cfg", 0).edit().putBoolean("importaVarios", i == 1).apply(); abrirGaleria(); } }).show(); }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d); if (q != GALERIA || r != RESULT_OK) return; List<Uri> us = escolhidas(d); if (us.isEmpty()) return; if (getSharedPreferences("cfg", 0).getBoolean("importaVarios", false)) { separarDaGaleria(us, null); return; }
    final String doc = Arquivo.criar(this).id; importar(us, doc, new Runnable() { public void run() { if (Arquivo.paginas(Main.this, doc).isEmpty()) Arquivo.apagar(Main.this, doc); else if (!isFinishing()) startActivity(new Intent(Main.this, Documento.class).putExtra("doc", doc)); } });
  }
}
