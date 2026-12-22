package br.luan.scancam;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
/** Um documento: páginas em grade, com reordenação por arrastar, e exportação. */
public class Documento extends Tela implements Motor.Ouvinte {
  private String doc; private TextView titulo, resumo; private LinearLayout grade; private boolean exportando;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); doc = getIntent().getStringExtra("doc"); if (!Arquivo.existe(this, doc)) { finish(); return; }
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16));
    LinearLayout topo = linha(); TextView v = acao("Voltar", cor(R.color.acento), new Runnable() { public void run() { finish(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v);
    topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); topo.addView(acao("Renomear", cor(R.color.acento), new Runnable() { public void run() { renomear(); } })); r.addView(topo);
    titulo = medio("", 22, cor(R.color.texto)); titulo.setMaxLines(2); titulo.setEllipsize(android.text.TextUtils.TruncateAt.END); r.addView(titulo, lp(-1, -2, 0, 0, 8, 0, 0));
    resumo = texto("", 13, cor(R.color.texto2)); r.addView(resumo, lp(-1, -2, 0, 0, 4, 0, 16));
    ScrollView rol = new ScrollView(this); rol.setVerticalScrollBarEnabled(false); grade = coluna(); rol.addView(grade); r.addView(rol, new LinearLayout.LayoutParams(-1, 0, 1));
    r.addView(barraDesfazer(), lp(-1, -2, 0, 0, 8, 0, 0));
    LinearLayout b = linha();
    b.addView(secundario("Adicionar", new Runnable() { public void run() {
      new AlertDialog.Builder(Documento.this).setItems(new String[]{"Fotografar", "Importar da galeria"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { if (i == 0) startActivity(new Intent(Documento.this, Captura.class).putExtra("doc", doc)); else abrirGaleria(); } }).show(); } }), new LinearLayout.LayoutParams(0, -2, 1));
    b.addView(primario("Compartilhar", new Runnable() { public void run() { compartilhar(); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(b, lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r);
  }
  @Override protected void onResume() { super.onResume(); if (isFinishing()) return; Motor.ouvir(this); Motor.pedirFaltantes(this, doc); atualizar(); }
  @Override protected void onPause() { super.onPause(); Motor.parar(this); }
  public void mudou(String d) { if (d.equals(doc)) atualizar(); }

  private void atualizar() {
    final List<Arquivo.Pagina> ps = Arquivo.paginas(this, doc); titulo.setText(Arquivo.titulo(this, doc)); int prontas = 0;
    for (Arquivo.Pagina p : ps) if (Arquivo.pronta(this, doc, p).exists() || p.erro) prontas++;
    String n = ps.size() == 1 ? "1 página" : ps.size() + " páginas";
    resumo.setText(ps.isEmpty() ? "Sem páginas. Toque em Adicionar." : prontas < ps.size() ? n + ", preparando " + (ps.size() - prontas) : ps.size() > 1 ? n + ". Segure e arraste para reordenar." : n);
    grade.removeAllViews(); LinearLayout l = null;
    for (int i = 0; i < ps.size(); i++) {
      if (i % 2 == 0) { l = linha(); l.setGravity(Gravity.TOP); grade.addView(l, lp(-1, -2, 0, 0, 0, 0, 16)); }
      l.addView(celula(ps.get(i), i), lp(0, -2, 1, i % 2 == 0 ? 0 : 8, 0, i % 2 == 0 ? 8 : 0, 0));
    }
    if (ps.size() % 2 == 1) l.addView(new View(this), lp(0, 1, 1, 8, 0, 0, 0));
  }
  private View celula(final Arquivo.Pagina p, final int i) {
    LinearLayout c = coluna(); FrameLayout q = new FrameLayout(this); q.setBackground(forma(cor(R.color.superficie), 10, cor(R.color.linha))); q.setClipToOutline(true); q.setPadding(dp(8), dp(8), dp(8), dp(8));
    ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.FIT_CENTER); File f = Arquivo.pronta(this, doc, p); q.addView(im, new FrameLayout.LayoutParams(-1, dp(196)));
    if (f.exists()) Mini.mostrar(im, f, 600);
    else { TextView t = texto(p.erro ? "Não consegui ler esta foto" : "Preparando", 13, cor(p.erro ? R.color.perigo : R.color.texto2)); t.setGravity(Gravity.CENTER); q.addView(t, new FrameLayout.LayoutParams(-1, dp(196))); }
    c.addView(q, new LinearLayout.LayoutParams(-1, -2)); TextView n = texto(String.valueOf(i + 1), 12, cor(R.color.texto2)); n.setGravity(Gravity.CENTER); c.addView(n, lp(-1, -2, 0, 0, 4, 0, 0));
    c.setContentDescription("Página " + (i + 1));
    clique(c, new Runnable() { public void run() { fecharBarra(); startActivityForResult(new Intent(Documento.this, Folha.class).putExtra("doc", doc).putExtra("pag", p.id), 1); } });
    c.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { return v.startDrag(ClipData.newPlainText("", ""), new View.DragShadowBuilder(v), Integer.valueOf(i), 0); } });
    c.setOnDragListener(new View.OnDragListener() { public boolean onDrag(View v, DragEvent e) {
      if (!(e.getLocalState() instanceof Integer)) return false; int de = (Integer) e.getLocalState();
      switch (e.getAction()) {
        case DragEvent.ACTION_DRAG_STARTED: if (de == i) v.setAlpha(.35f); break;
        case DragEvent.ACTION_DRAG_ENTERED: if (de != i) v.setBackground(forma(cor(R.color.acento_leve), 10, 0)); break;
        case DragEvent.ACTION_DRAG_EXITED: v.setBackground(null); break;
        case DragEvent.ACTION_DROP: if (de != i) { final int a = de; v.post(new Runnable() { public void run() { Arquivo.mover(Documento.this, doc, a, i); atualizar(); } }); } break;
        case DragEvent.ACTION_DRAG_ENDED: v.setAlpha(1); v.setBackground(null); break;
      }
      return true; } });
    return c;
  }
  private void renomear() {
    final EditText e = new EditText(this); e.setText(Arquivo.titulo(this, doc)); e.setSingleLine(true); e.selectAll(); FrameLayout q = new FrameLayout(this); q.setPadding(dp(24), dp(8), dp(24), 0); q.addView(e);
    AlertDialog d = new AlertDialog.Builder(this).setTitle("Nome do documento").setView(q).setNegativeButton("Cancelar", null).setPositiveButton("Salvar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) { Arquivo.renomear(Documento.this, doc, e.getText().toString()); atualizar(); } }).create();
    d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE); d.show(); e.requestFocus();
  }
  private void compartilhar() {
    if (exportando) return; List<Arquivo.Pagina> ps = Arquivo.paginas(this, doc); if (ps.isEmpty()) { aviso("Adicione uma página primeiro."); return; }
    for (Arquivo.Pagina p : ps) if (p.erro) { aviso("Uma das fotos não pôde ser lida. Exclua essa página para continuar."); return; }
    new AlertDialog.Builder(this).setTitle("Compartilhar como").setItems(new String[]{"PDF", ps.size() == 1 ? "Imagem JPG" : "Imagens JPG"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { exportar(i == 0); } }).show();
  }
  static String nomeArquivo(String t) { String s = t.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").trim(); if (s.length() > 80) s = s.substring(0, 80).trim(); return s.isEmpty() || s.startsWith(".") ? "Documento" : s; }

  /** Roda na mesma fila das páginas, então sempre espera as que ainda estão sendo preparadas. */
  private void exportar(final boolean pdf) {
    exportando = true; resumo.setText("Gerando arquivo"); final Context c = getApplicationContext(); Motor.pedirFaltantes(this, doc);
    Motor.fila.execute(new Runnable() { public void run() {
      final ArrayList<Uri> us = new ArrayList<Uri>(); String erro = null;
      try {
        File dir = new File(Provedor.pasta(c), Long.toString(System.currentTimeMillis())); dir.mkdirs(); String nome = nomeArquivo(Arquivo.titulo(c, doc)); List<Arquivo.Pagina> ps = Arquivo.paginas(c, doc); List<Pdf.Pagina> l = new ArrayList<Pdf.Pagina>(); int n = 0;
        for (Arquivo.Pagina p : ps) {
          File f = Arquivo.pronta(c, doc, p); if (!f.exists()) throw new IOException("página não preparada"); n++;
          if (pdf) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); l.add(new Pdf.Pagina(f, o.outWidth, o.outHeight)); }
          else { File s = new File(dir, ps.size() == 1 ? nome + ".jpg" : nome + " - " + String.format(Locale.US, "%02d", n) + ".jpg"); InputStream e = new FileInputStream(f); try { copiar(e, s); } finally { e.close(); } us.add(Provedor.uri(s)); }
        }
        if (pdf) { File s = new File(dir, nome + ".pdf"); FileOutputStream o = new FileOutputStream(s); try { Pdf.escrever(o, l, Arquivo.titulo(c, doc)); } finally { o.close(); } us.add(Provedor.uri(s)); }
      } catch (Exception e) { android.util.Log.e("ScanCam", "Exportação", e); erro = "Não consegui gerar o arquivo. Verifique o espaço livre e tente de novo."; }
      final String er = erro;
      Motor.ui.post(new Runnable() { public void run() {
        exportando = false; if (isFinishing() || isDestroyed()) return; atualizar(); if (er != null) { aviso(er); return; }
        Intent i = new Intent(us.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType(pdf ? "application/pdf" : "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData k = ClipData.newUri(getContentResolver(), "", us.get(0)); for (int n = 1; n < us.size(); n++) k.addItem(new ClipData.Item(us.get(n))); i.setClipData(k);
        if (us.size() == 1) i.putExtra(Intent.EXTRA_STREAM, us.get(0)); else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, us);
        startActivity(Intent.createChooser(i, null)); } });
    } });
  }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d); if (r != RESULT_OK || d == null) return;
    if (q == GALERIA) { importar(escolhidas(d), doc, new Runnable() { public void run() { Motor.avisar(doc); } }); return; }
    final String pag = d.getStringExtra("excluir"); if (pag == null) return; final Arquivo.Pagina p = Arquivo.pagina(this, doc, pag); if (p == null) return; final int em = Arquivo.retirar(this, doc, pag);
    oferecerDesfazer("Página excluída", new Runnable() { public void run() { Arquivo.incluir(Documento.this, doc, p, em); Motor.pedirFaltantes(Documento.this, doc); atualizar(); } }, new Runnable() { public void run() { Arquivo.apagarArquivos(Documento.this, doc, pag); } });
  }
  @Override protected void onDestroy() { super.onDestroy(); fecharBarra(); }
}
