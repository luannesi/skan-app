import br.luan.scancam.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.*; import java.nio.file.*; import java.util.*; import java.util.List; import javax.imageio.ImageIO;
/** Uso: java TesteVarios pasta_de_mesas pasta_de_saida */
public class TesteVarios {
  public static void main(String[] a) throws Exception {
    new File(a[1]).mkdirs(); int achou = 0, tot = 0, extra = 0; double err = 0; long t = 0; int im = 0;
    for (String l : Files.readAllLines(Paths.get(a[0], "gabarito.txt"))) {
      String[] c = l.split(" "); BufferedImage f = ImageIO.read(new File(a[0], c[0] + ".jpg")); int W = f.getWidth(), H = f.getHeight(); im++;
      BufferedImage p = TesteVisao.red(f, 480), g = TesteVisao.red(f, 1400); long t0 = System.nanoTime(); List<float[]> r = Visao.detectarVarios(TesteVisao.px(p), p.getWidth(), p.getHeight()); t += System.nanoTime() - t0; Visao.refinarVarios(r, TesteVisao.px(g), g.getWidth(), g.getHeight());
      int n = (c.length - 1) / 8, ok = 0; boolean[] uso = new boolean[r.size()]; tot += n;
      for (int k = 0; k < n; k++) { double me = 9; int mi = -1; for (int j = 0; j < r.size(); j++) { float[] q = r.get(j); for (int s = 0; s < 4; s++) { double m = 0; for (int i = 0; i < 4; i++) { int o = 1 + k * 8 + 2 * ((i + s) % 4); m = Math.max(m, Math.hypot((q[2*i] - Double.parseDouble(c[o])) * W, (q[2*i+1] - Double.parseDouble(c[o+1])) * H) / Math.hypot(W, H)); } if (m < me) { me = m; mi = j; } } } if (me < .012) { ok++; uso[mi] = true; err += me; } }
      int ex = 0; for (boolean u : uso) if (!u) ex++; achou += ok; extra += ex; System.out.println(c[0] + ": " + ok + "/" + n + (ex > 0 ? " extras " + ex : ""));
      Graphics2D d = f.createGraphics(); d.setStroke(new BasicStroke(8)); int num = 1; for (float[] q : r) { d.setColor(Color.GREEN); for (int i = 0; i < 4; i++) { int j = (i + 1) % 4; d.drawLine((int) (q[2*i]*W), (int) (q[2*i+1]*H), (int) (q[2*j]*W), (int) (q[2*j+1]*H)); } d.setFont(new Font("SansSerif", 1, 90)); d.setColor(Color.RED); d.drawString("" + num++, (q[0]+q[4])/2*W, (q[1]+q[5])/2*H); } ImageIO.write(TesteVisao.red(f, 500), "jpg", new File(a[1], c[0] + ".jpg"));
    }
    System.out.printf("ITENS %d de %d, extras %d, erro medio %.2f%%, %.0f ms por foto%n", achou, tot, extra, 100 * err / Math.max(1, achou), t / 1e6 / im);
  }
}
