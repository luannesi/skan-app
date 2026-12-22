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
    topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); topo.addView(acao("Opções", cor(R.color.acento), new Runnable() { public void run() { opcoes(); } })); r.addView(topo);
    titulo = medio("", 22, cor(R.color.texto)); titulo.setMaxLines(2); titulo.setEllipsize(android.text.TextUtils.TruncateAt.END); r.addView(titulo, lp(-1, -2, 0, 0, 8, 0, 0));
    resumo = texto("", 13, cor(R.color.texto2)); r.addView(resumo, lp(-1, -2, 0, 0, 4, 0, 16));
    ScrollView rol = new ScrollView(this); rol.setVerticalScrollBarEnabled(false); grade = coluna(); rol.addView(grade); r.addView(rol, new LinearLayout.LayoutParams(-1, 0, 1));
    r.addView(barraDesfazer(), lp(-1, -2, 0, 0, 8, 0, 0));
    LinearLayout b = linha();
    b.addView(secundario("Adicionar", new Runnable() { public void run() {
      new AlertDialog.Builder(Documento.this).setItems(new String[]{"Fotografar", "Fotografar vários itens", "Importar da galeria"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { if (i < 2) startActivity(new Intent(Documento.this, Captura.class).putExtra("doc", doc).putExtra("varios", i == 1)); else abrirGaleria(); } }).show(); } }), new LinearLayout.LayoutParams(0, -2, 1));
    b.addView(primario("Compartilhar", new Runnable() { public void run() { compartilhar(); } }), lp(0, -2, 1, 16, 0, 0, 0)); r.addView(b, lp(-1, -2, 0, 0, 16, 0, 0));
    setContentView(r);
  }
  @Override protected void onResume() { super.onResume(); if (isFinishing()) return; Motor.ouvir(this); Motor.pedirFaltantes(this, doc); atualizar(); }
  @Override protected void onPause() { super.onPause(); Motor.parar(this); Nuvem.agendar(this); }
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
  private void opcoes() {
    final Arquivo.Doc d = Arquivo.doc(this, doc); if (d == null) return;
    new AlertDialog.Builder(this).setItems(new String[]{"Renomear", "Pasta e etiquetas", d.favorito ? "Tirar dos favoritos" : "Favoritar", "Mover para a lixeira"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) {
      if (i == 0) renomear(); else if (i == 1) organizar(); else if (i == 2) { Arquivo.organizar(Documento.this, doc, d.grupo, d.etiquetas, !d.favorito); aviso(d.favorito ? "Adicionado aos favoritos" : "Tirado dos favoritos"); } else { Arquivo.lixeira(Documento.this, doc, true); aviso("Movido para a lixeira"); finish(); } } }).show();
  }
  private void organizar() {
    final Arquivo.Doc d = Arquivo.doc(this, doc); LinearLayout l = coluna(); l.setPadding(dp(24), dp(16), dp(24), 0); final EditText g = campo("Ex.: Casa, Trabalho", d.grupo), e = campo("Separe por vírgulas", d.etiquetas);
    l.addView(texto("Pasta", 13, cor(R.color.texto2)), lp(-1, -2, 0, 0, 0, 0, 4)); l.addView(g); List<String> gs = Arquivo.grupos(this); if (!gs.isEmpty()) { HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); LinearLayout c = linha(); for (final String n : gs) c.addView(chip(n, false, new Runnable() { public void run() { g.setText(n); } }), lp(-2, -2, 0, 0, 0, 8, 0)); hs.addView(c); l.addView(hs, lp(-1, -2, 0, 0, 8, 0, 0)); }
    l.addView(texto("Etiquetas", 13, cor(R.color.texto2)), lp(-1, -2, 0, 0, 16, 0, 4)); l.addView(e);
    new AlertDialog.Builder(this).setView(l).setNegativeButton("Cancelar", null).setPositiveButton("Salvar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) { Arquivo.organizar(Documento.this, doc, g.getText().toString(), e.getText().toString(), d.favorito); } }).show();
  }
  private void compartilhar() {
    if (exportando) return; List<Arquivo.Pagina> ps = Arquivo.paginas(this, doc); if (ps.isEmpty()) { aviso("Adicione uma página primeiro."); return; }
    for (Arquivo.Pagina p : ps) if (p.erro) { aviso("Uma das fotos não pôde ser lida. Exclua essa página para continuar."); return; }
    new AlertDialog.Builder(this).setItems(new String[]{"Compartilhar PDF", ps.size() == 1 ? "Compartilhar JPG" : "Compartilhar imagens JPG", "Salvar PDF no celular", "Imprimir"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) {
      if (i == 2) { try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE, Exportar.nomeArquivo(Arquivo.titulo(Documento.this, doc)) + ".pdf"), SALVAR); } catch (ActivityNotFoundException e) { aviso("Nenhum app de arquivos encontrado."); } } else exportar(i, null); } }).show();
  }
  /** Roda na mesma fila das páginas, então sempre espera as que ainda estão sendo preparadas. modo: 0 PDF, 1 JPG, 2 salvar em destino, 3 imprimir. */
  private void exportar(final int modo, final Uri destino) {
    exportando = true; resumo.setText("Gerando arquivo"); final Context c = getApplicationContext(); Motor.pedirFaltantes(this, doc);
    Motor.fila.execute(new Runnable() { public void run() {
      List<File> l = null; try { l = Exportar.gerar(c, doc, modo != 1, Exportar.novaPasta(c)); if (modo == 2) { OutputStream o = c.getContentResolver().openOutputStream(destino, "w"); if (o == null) throw new IOException("destino"); InputStream e = new FileInputStream(l.get(0)); try { byte[] b = new byte[65536]; int n; while ((n = e.read(b)) > 0) o.write(b, 0, n); } finally { e.close(); o.close(); } } } catch (Exception e) { android.util.Log.e("ScanCam", "Exportação", e); l = null; }
      final List<File> fs = l;
      Motor.ui.post(new Runnable() { public void run() {
        exportando = false; if (fs != null && modo == 2) Toast.makeText(c, "PDF salvo", Toast.LENGTH_SHORT).show(); if (isFinishing() || isDestroyed()) return; atualizar(); if (fs == null) { aviso("Não consegui gerar o arquivo. Verifique o espaço livre e tente de novo."); return; }
        if (modo == 2) return; if (modo == 3) { imprimir(fs.get(0)); return; } ArrayList<Uri> us = new ArrayList<Uri>(); for (File f : fs) us.add(Provedor.uri(f));
        Intent i = new Intent(us.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType(modo == 0 ? "application/pdf" : "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); ClipData k = ClipData.newUri(getContentResolver(), "", us.get(0)); for (int n = 1; n < us.size(); n++) k.addItem(new ClipData.Item(us.get(n))); i.setClipData(k);
        if (us.size() == 1) i.putExtra(Intent.EXTRA_STREAM, us.get(0)); else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, us); startActivity(Intent.createChooser(i, null)); } });
    } });
  }
  private void imprimir(final File f) {
    final int n = Arquivo.paginas(this, doc).size();
    ((android.print.PrintManager) getSystemService(PRINT_SERVICE)).print(f.getName(), new android.print.PrintDocumentAdapter() {
      public void onLayout(android.print.PrintAttributes a, android.print.PrintAttributes b, CancellationSignal s, LayoutResultCallback r, Bundle x) { if (s.isCanceled()) { r.onLayoutCancelled(); return; } r.onLayoutFinished(new android.print.PrintDocumentInfo.Builder(f.getName()).setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(n).build(), false); }
      public void onWrite(android.print.PageRange[] p, ParcelFileDescriptor d, CancellationSignal s, WriteResultCallback r) { try { InputStream e = new FileInputStream(f); OutputStream o = new FileOutputStream(d.getFileDescriptor()); try { byte[] b = new byte[65536]; int k; while ((k = e.read(b)) > 0) o.write(b, 0, k); } finally { e.close(); o.close(); } r.onWriteFinished(new android.print.PageRange[]{android.print.PageRange.ALL_PAGES}); } catch (IOException e) { r.onWriteFailed("Não consegui preparar a impressão"); } }
    }, null);
  }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d); if (r != RESULT_OK || d == null) return;
    if (q == SALVAR) { if (d.getData() != null) exportar(2, d.getData()); return; }
    if (q == GALERIA) { importar(escolhidas(d), doc, new Runnable() { public void run() { Motor.avisar(doc); } }); return; }
    final String pag = d.getStringExtra("excluir"); if (pag == null) return; final Arquivo.Pagina p = Arquivo.pagina(this, doc, pag); if (p == null) return; final int em = Arquivo.retirar(this, doc, pag);
    oferecerDesfazer("Página excluída", new Runnable() { public void run() { Arquivo.incluir(Documento.this, doc, p, em); Motor.pedirFaltantes(Documento.this, doc); atualizar(); } }, new Runnable() { public void run() { Arquivo.apagarArquivos(Documento.this, doc, pag); } });
  }
  @Override protected void onDestroy() { super.onDestroy(); fecharBarra(); }
}
