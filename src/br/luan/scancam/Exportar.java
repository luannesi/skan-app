package br.luan.scancam;
import android.content.Context;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;
/** Gera PDF ou JPG a partir das páginas prontas. Sempre fora da tela principal. */
final class Exportar {
  private Exportar() {}
  static String nomeArquivo(String t) { String s = t.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").trim(); if (s.length() > 80) s = s.substring(0, 80).trim(); return s.isEmpty() || s.startsWith(".") ? "Documento" : s; }
  static File novaPasta(Context c) { File d = new File(Provedor.pasta(c), UUID.randomUUID().toString()); d.mkdirs(); return d; }
  static List<File> gerar(Context c, String doc, boolean pdf, File dir) throws IOException {
    String t = Arquivo.titulo(c, doc), nome = nomeArquivo(t); List<Arquivo.Pagina> ps = Arquivo.paginas(c, doc); List<Pdf.Pagina> l = new ArrayList<Pdf.Pagina>(); List<File> r = new ArrayList<File>(); int n = 0; if (ps.isEmpty()) throw new IOException("sem páginas");
    for (Arquivo.Pagina p : ps) {
      File f = Arquivo.pronta(c, doc, p); if (!f.exists()) throw new IOException("página não preparada"); n++;
      if (pdf) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); l.add(new Pdf.Pagina(f, o.outWidth, o.outHeight)); }
      else { File s = new File(dir, ps.size() == 1 ? nome + ".jpg" : nome + " - " + String.format(Locale.US, "%02d", n) + ".jpg"); InputStream e = new FileInputStream(f); try { Tela.copiar(e, s); } finally { e.close(); } r.add(s); }
    }
    if (pdf) { File s = new File(dir, nome + ".pdf"); FileOutputStream o = new FileOutputStream(s); try { Pdf.escrever(o, l, t); } finally { o.close(); } r.add(s); }
    return r;
  }
}
