package br.luan.scancam;
import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
/** Fila única de trabalho pesado: importa a foto, acha os cantos e gera a página pronta. */
final class Motor {
  private Motor() {}
  interface Ouvinte { void mudou(String doc); }
  static final int LADO = 3508; // A4 a 300 pontos por polegada
  static final ExecutorService fila = Executors.newSingleThreadExecutor();
  static final Handler ui = new Handler(Looper.getMainLooper());
  private static final Set<String> pendentes = new HashSet<String>();
  private static final Set<Ouvinte> ouvintes = new LinkedHashSet<Ouvinte>();
  static void ouvir(Ouvinte o) { ouvintes.add(o); }
  static void parar(Ouvinte o) { ouvintes.remove(o); }
  static void avisar(final String doc) { ui.post(new Runnable() { public void run() { for (Ouvinte o : new ArrayList<Ouvinte>(ouvintes)) o.mudou(doc); } }); }

  static void pedir(Context ctx, final String doc, final String pag) {
    final Context c = ctx.getApplicationContext(); final String k = doc + "/" + pag;
    synchronized (pendentes) { if (!pendentes.add(k)) return; }
    fila.execute(new Runnable() { public void run() {
      synchronized (pendentes) { pendentes.remove(k); }
      try { processar(c, doc, pag); }
      catch (Throwable e) { android.util.Log.e("ScanCam", "Falha na página " + k, e); Arquivo.importada(c, doc, pag, null, true); }
      avisar(doc);
    } });
  }
  static void pedirFaltantes(Context c, String doc) {
    for (Arquivo.Pagina p : Arquivo.paginas(c, doc)) if (!p.erro && !Arquivo.pronta(c, doc, p).exists()) pedir(c, doc, p.id);
  }

  private static void processar(Context c, String doc, String pag) throws IOException {
    Arquivo.Pagina p = Arquivo.pagina(c, doc, pag); if (p == null) return;
    File orig = Arquivo.original(c, doc, pag), cam = Arquivo.camera(c, doc, pag), alvo = Arquivo.pronta(c, doc, p); Bitmap b = null;
    if (!orig.exists()) {
      b = abrir(cam); gravar(b, orig, 93);
      float[] q = detectar(b); Arquivo.importada(c, doc, pag, q != null ? q : inteira(), false); p = Arquivo.pagina(c, doc, pag); if (p == null) return;
      cam.delete();
    }
    if (alvo.exists()) return;
    if (b == null) b = BitmapFactory.decodeFile(orig.getPath());
    if (b == null) throw new IOException("original ilegível");
    if (p.cantos == null) { float[] q = detectar(b); p.cantos = q != null ? q : inteira(); Arquivo.importada(c, doc, pag, p.cantos, false); }
    Bitmap r = corrigir(b, p.cantos, p.giro); b.recycle(); filtrar(r, p.filtro); gravar(r, alvo, 88); r.recycle();
    File[] fs = Arquivo.pasta(c, doc).listFiles();
    if (fs != null) for (File f : fs) { String n = f.getName(); if (n.startsWith(pag + "_") && !f.equals(alvo) && !n.endsWith("_o.jpg") && !n.endsWith("_c.jpg")) f.delete(); }
  }
  static float[] inteira() { return new float[]{0, 0, 1, 0, 1, 1, 0, 1}; }

  private static Bitmap abrir(File f) throws IOException {
    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
    int m = Math.max(o.outWidth, o.outHeight); if (m <= 0) throw new IOException("foto ilegível");
    o.inJustDecodeBounds = false; o.inSampleSize = 1; while (m / (o.inSampleSize * 2) >= LADO) o.inSampleSize *= 2;
    Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) throw new IOException("foto ilegível");
    int g = 0;
    try { if (!heif(f)) switch (new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { case 3: g = 180; break; case 6: g = 90; break; case 8: g = 270; break; } } catch (IOException e) { g = 0; }
    float e = Math.min(1, LADO / (float) Math.max(b.getWidth(), b.getHeight()));
    if (g == 0 && e == 1 && !b.hasAlpha()) return b;
    int w = Math.round(b.getWidth() * e), h = Math.round(b.getHeight() * e); boolean deita = g % 180 != 0;
    Bitmap r = Bitmap.createBitmap(deita ? h : w, deita ? w : h, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(r); k.drawColor(Color.WHITE);
    Matrix t = new Matrix(); t.postScale(e, e); t.postTranslate(-w / 2f, -h / 2f); t.postRotate(g); t.postTranslate(r.getWidth() / 2f, r.getHeight() / 2f);
    k.drawBitmap(b, t, new Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle(); return r;
  }
  /** Em HEIF/AVIF o Android já entrega a imagem girada; aplicar o EXIF giraria duas vezes. */
  private static boolean heif(File f) throws IOException { FileInputStream e = new FileInputStream(f); try { byte[] c = new byte[8]; return e.read(c) == 8 && c[4] == 'f' && c[5] == 't' && c[6] == 'y' && c[7] == 'p'; } finally { e.close(); } }
  static void gravar(Bitmap b, File f, int q) throws IOException {
    File t = new File(f.getPath() + ".tmp"); FileOutputStream o = new FileOutputStream(t); boolean ok;
    try { ok = b.compress(Bitmap.CompressFormat.JPEG, q, o); } finally { o.close(); }
    if (!ok || !t.renameTo(f)) { t.delete(); throw new IOException("sem espaço para gravar"); }
  }
  /** Reduz pela metade várias vezes, para não perder linhas finas. */
  static Bitmap reduzir(Bitmap b, int lado) {
    Bitmap a = b;
    while (Math.max(a.getWidth(), a.getHeight()) >= lado * 2) { Bitmap n = Bitmap.createScaledBitmap(a, Math.max(1, a.getWidth() / 2), Math.max(1, a.getHeight() / 2), true); if (a != b) a.recycle(); a = n; }
    float e = lado / (float) Math.max(a.getWidth(), a.getHeight()); if (e >= 1) return a;
    Bitmap n = Bitmap.createScaledBitmap(a, Math.max(1, Math.round(a.getWidth() * e)), Math.max(1, Math.round(a.getHeight() * e)), true); if (a != b && a != n) a.recycle(); return n;
  }
  static int[] pixels(Bitmap b) { int w = b.getWidth(), h = b.getHeight(); int[] p = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h); return p; }
  static float[] detectar(Bitmap b) {
    Bitmap g = reduzir(b, 640), p = reduzir(g, 320);
    float[] q = Visao.detectarFino(Visao.cinza(pixels(p)), p.getWidth(), p.getHeight(), Visao.cinza(pixels(g)), g.getWidth(), g.getHeight());
    if (p != g && p != b) p.recycle(); if (g != b) g.recycle(); return q;
  }
  private static Bitmap corrigir(Bitmap b, float[] q, int giro) {
    float[] s = new float[8]; for (int i = 0; i < 8; i += 2) { s[i] = q[i] * b.getWidth(); s[i + 1] = q[i + 1] * b.getHeight(); }
    int[] d = Visao.tamanho(s, LADO); int g = ((giro / 90) % 4 + 4) % 4, w = g % 2 == 0 ? d[0] : d[1], h = g % 2 == 0 ? d[1] : d[0];
    float[] c = {0, 0, w, 0, w, h, 0, h}, t = new float[8]; for (int i = 0; i < 4; i++) { t[2 * i] = c[2 * ((i + g) % 4)]; t[2 * i + 1] = c[2 * ((i + g) % 4) + 1]; }
    Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(r); k.drawColor(Color.WHITE); Matrix m = new Matrix();
    if (!m.setPolyToPoly(s, 0, t, 0, 4)) { m.reset(); m.setScale(w / (float) b.getWidth(), h / (float) b.getHeight()); }
    k.drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG)); return r;
  }
  private static void filtrar(Bitmap r, int filtro) {
    if (filtro == Visao.ORIGINAL) return;
    Bitmap p = reduzir(r, 800); Visao.Luz l = Visao.luz(pixels(p), p.getWidth(), p.getHeight()); if (p != r) p.recycle();
    int w = r.getWidth(), h = r.getHeight(), f = 64; int[] x = new int[w * f];
    for (int y = 0; y < h; y += f) { int n = Math.min(f, h - y); r.getPixels(x, 0, w, 0, y, w, n); Visao.filtrar(x, w, h, y, n, l, filtro); r.setPixels(x, 0, w, 0, y, w, n); }
  }
}
