package br.luan.scancam;
import android.graphics.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.util.concurrent.*;
/** Miniaturas carregadas fora da tela principal. O nome do arquivo muda a cada versão, então a memória nunca fica velha. */
final class Mini {
  private Mini() {}
  private static final ExecutorService fila = Executors.newFixedThreadPool(2);
  private static final LruCache<String, Bitmap> memoria = new LruCache<String, Bitmap>(24 << 20) { protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
  static void mostrar(final ImageView v, final File f, final int lado) {
    final String k = f.getPath() + "@" + lado; v.setTag(k); Bitmap b = memoria.get(k);
    if (b != null) { v.setImageBitmap(b); return; }
    v.setImageDrawable(null);
    fila.execute(new Runnable() { public void run() {
      final Bitmap r = ler(f, lado); if (r == null) return; memoria.put(k, r);
      Motor.ui.post(new Runnable() { public void run() { if (k.equals(v.getTag())) v.setImageBitmap(r); } });
    } });
  }
  static Bitmap ler(File f, int lado) {
    try {
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); if (o.outWidth <= 0) return null;
      o.inJustDecodeBounds = false; o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= lado) o.inSampleSize *= 2;
      return BitmapFactory.decodeFile(f.getPath(), o);
    } catch (OutOfMemoryError e) { memoria.evictAll(); return null; }
  }
}
