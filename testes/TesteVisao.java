import br.luan.scancam.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.*; import java.nio.file.*; import java.util.*; import java.util.List; import javax.imageio.ImageIO;
/** Uso: java TesteVisao pasta_de_fotos pasta_de_saida */
public class TesteVisao {
  static int[] px(BufferedImage b) { return b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()); }
  static BufferedImage red(BufferedImage b, int lado) {
    while (Math.max(b.getWidth(), b.getHeight()) >= 2 * lado) b = esc(b, b.getWidth() / 2, b.getHeight() / 2);
    double e = lado / (double) Math.max(b.getWidth(), b.getHeight()); return esc(b, (int) (b.getWidth() * e), (int) (b.getHeight() * e));
  }
  static BufferedImage esc(BufferedImage b, int w, int h) {
    BufferedImage r = new BufferedImage(w, h, 1); Graphics2D g = r.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(b, 0, 0, w, h, null); return r;
  }
  static double[] homografia(double w, double h, float[] q) {
    double x0=q[0],y0=q[1],x1=q[2],y1=q[3],x2=q[4],y2=q[5],x3=q[6],y3=q[7],dx1=x1-x2,dx2=x3-x2,sx=x0-x1+x2-x3,dy1=y1-y2,dy2=y3-y2,sy=y0-y1+y2-y3,d=dx1*dy2-dx2*dy1,g=(sx*dy2-dx2*sy)/d,k=(dx1*sy-sx*dy1)/d;
    return new double[]{(x1-x0+g*x1)/w,(x3-x0+k*x3)/h,x0,(y1-y0+g*y1)/w,(y3-y0+k*y3)/h,y0,g/w,k/h};
  }
  public static void main(String[] a) throws Exception {
    new File(a[1]).mkdirs(); int ok = 0, tot = 0, sem = 0; double somaErro = 0; long t = 0; List<Pdf.Pagina> pags = new ArrayList<Pdf.Pagina>();
    for (String l : Files.readAllLines(Paths.get(a[0], "gabarito.txt"))) {
      String[] c = l.split(" "); BufferedImage f = ImageIO.read(new File(a[0], c[0] + ".jpg")); int W = f.getWidth(), H = f.getHeight(); StringBuilder s = new StringBuilder();
      for (int lado : new int[]{320, 640}) {
        BufferedImage r = red(f, lado); int[] g = Visao.cinza(px(r)); long t0 = System.nanoTime(); float[] q; if (lado == 320) q = Visao.detectar(g, r.getWidth(), r.getHeight()); else { BufferedImage r3 = red(f, 320); q = Visao.detectarFino(Visao.cinza(px(r3)), r3.getWidth(), r3.getHeight(), g, r.getWidth(), r.getHeight()); } t += System.nanoTime() - t0; tot++;
        double e = -1;
        if (q == null) sem++;
        else { e = 9; for (int rot = 0; rot < 4; rot++) { double m = 0; for (int i = 0; i < 4; i++) { int j = (i + rot) % 4; m = Math.max(m, Math.hypot((q[2*i] - Double.parseDouble(c[1+2*j])) * W, (q[2*i+1] - Double.parseDouble(c[2+2*j])) * H) / Math.hypot(W, H)); } e = Math.min(e, m); } if (e < .01) { ok++; somaErro += e; } }
        s.append(String.format(" %d:%s", lado, e < 0 ? "nada" : String.format("%.2f%%%s", e * 100, e < .01 ? "" : " <<<")));
        if (lado == 640 && e >= 0 && e < .01 && c[0].endsWith("_2")) {
          float[] p = q.clone(); for (int i = 0; i < 8; i += 2) { p[i] *= W; p[i+1] *= H; }
          int[] d = Visao.tamanho(p, 3508); double[] m = homografia(d[0], d[1], p); BufferedImage w = new BufferedImage(d[0], d[1], 1);
          for (int y = 0; y < d[1]; y++) for (int x = 0; x < d[0]; x++) { double z = m[6]*x + m[7]*y + 1; w.setRGB(x, y, f.getRGB(Math.max(0, Math.min(W-1, (int) ((m[0]*x+m[1]*y+m[2])/z))), Math.max(0, Math.min(H-1, (int) ((m[3]*x+m[4]*y+m[5])/z))))); }
          BufferedImage peq = red(w, 800); Visao.Luz luz = Visao.luz(px(peq), peq.getWidth(), peq.getHeight()); BufferedImage tudo = new BufferedImage(d[0] * 4, d[1], 1);
          for (int k = 0; k < 4; k++) { int[] v = px(w); Visao.filtrar(v, d[0], d[1], 0, d[1], luz, k); tudo.setRGB(k * d[0], 0, d[0], d[1], v, 0, d[0]); if (k == 1) { BufferedImage pg = new BufferedImage(d[0], d[1], 1); pg.setRGB(0, 0, d[0], d[1], v, 0, d[0]); File j = new File(a[1], c[0] + "_p.jpg"); ImageIO.write(pg, "jpg", j); pags.add(new Pdf.Pagina(j, d[0], d[1])); } }
          ImageIO.write(red(tudo, 1800), "jpg", new File(a[1], c[0] + "_filtros.jpg"));
        }
      }
      System.out.println(c[0] + s);
    }
    FileOutputStream o = new FileOutputStream(new File(a[1], "teste.pdf")); Pdf.escrever(o, pags, "Ação de teste"); o.close();
    System.out.printf("CERTAS %d de %d (sem resposta %d), erro médio %.2f%%, %.0f ms por imagem%n", ok, tot, sem, 100 * somaErro / Math.max(1, ok), t / 1e6 / tot);
  }
}
