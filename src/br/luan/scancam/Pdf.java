package br.luan.scancam;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Gera um PDF com uma imagem JPEG por página, sem recomprimir (arquivos pequenos). Java puro. */
public final class Pdf {
  private Pdf() {}
  public static final class Pagina { final File jpg; final int w, h; public Pagina(File jpg, int w, int h) { this.jpg = jpg; this.w = w; this.h = h; } }

  private static final class Conta extends FilterOutputStream {
    long n; Conta(OutputStream o) { super(o); }
    public void write(int b) throws IOException { out.write(b); n++; }
    public void write(byte[] b, int a, int c) throws IOException { out.write(b, a, c); n += c; }
    void txt(String s) throws IOException { byte[] b = s.getBytes(StandardCharsets.ISO_8859_1); write(b, 0, b.length); }
  }

  /** Tamanho da página em pontos: A4 quando a proporção é de A4; senão, o lado maior fica com 842 pontos. */
  static float[] pontos(int w, int h) {
    float r = Math.max(w, h) / (float) Math.min(w, h), menor = Math.abs(r / 1.41421f - 1) < .02f ? 595.28f : 841.89f / r;
    return w > h ? new float[]{841.89f, menor} : new float[]{menor, 841.89f};
  }

  public static void escrever(OutputStream saida, List<Pagina> pags, String titulo) throws IOException {
    Conta o = new Conta(new BufferedOutputStream(saida, 65536)); int n = pags.size(); long[] pos = new long[4 + 3 * n];
    o.txt("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
    pos[1] = o.n; o.txt("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
    StringBuilder filhos = new StringBuilder(); for (int i = 0; i < n; i++) filhos.append(4 + 3 * i).append(" 0 R ");
    pos[2] = o.n; o.txt("2 0 obj\n<< /Type /Pages /Count " + n + " /Kids [ " + filhos + "] >>\nendobj\n");
    StringBuilder t = new StringBuilder("FEFF"); for (char c : titulo.toCharArray()) t.append(String.format(Locale.US, "%04X", (int) c));
    pos[3] = o.n; o.txt("3 0 obj\n<< /Title <" + t + "> /Producer (ScanCam) >>\nendobj\n");
    byte[] buf = new byte[65536];
    for (int i = 0; i < n; i++) {
      Pagina p = pags.get(i); float[] d = pontos(p.w, p.h); int k = 4 + 3 * i;
      String W = String.format(Locale.US, "%.2f", d[0]), H = String.format(Locale.US, "%.2f", d[1]);
      pos[k] = o.n; o.txt(k + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + W + " " + H + "] /Resources << /XObject << /I " + (k + 2) + " 0 R >> >> /Contents " + (k + 1) + " 0 R >>\nendobj\n");
      String c = "q " + W + " 0 0 " + H + " 0 0 cm /I Do Q";
      pos[k + 1] = o.n; o.txt((k + 1) + " 0 obj\n<< /Length " + c.length() + " >>\nstream\n" + c + "\nendstream\nendobj\n");
      pos[k + 2] = o.n; o.txt((k + 2) + " 0 obj\n<< /Type /XObject /Subtype /Image /Width " + p.w + " /Height " + p.h + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + p.jpg.length() + " >>\nstream\n");
      InputStream e = new FileInputStream(p.jpg);
      try { int q; while ((q = e.read(buf)) > 0) o.write(buf, 0, q); } finally { e.close(); }
      o.txt("\nendstream\nendobj\n");
    }
    long xref = o.n; o.txt("xref\n0 " + pos.length + "\n0000000000 65535 f \n");
    for (int i = 1; i < pos.length; i++) o.txt(String.format(Locale.US, "%010d 00000 n \n", pos[i]));
    o.txt("trailer\n<< /Size " + pos.length + " /Root 1 0 R /Info 3 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
    o.flush();
  }
}
