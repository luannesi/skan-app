package br.luan.scancam;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
/** Entrega a outros apps somente os arquivos exportados (cache/saida), e somente leitura. */
public class Provedor extends ContentProvider {
  static final String AUTORIDADE = "br.luan.scancam.arquivos";
  static File pasta(Context c) { File p = new File(c.getCacheDir(), "saida"); p.mkdirs(); return p; }
  static Uri uri(File f) { return new Uri.Builder().scheme("content").authority(AUTORIDADE).appendPath(f.getParentFile().getName()).appendPath(f.getName()).build(); }
  private File arquivo(Uri u) throws FileNotFoundException {
    java.util.List<String> s = u.getPathSegments(); if (s.size() != 2) throw new FileNotFoundException();
    try {
      File base = pasta(getContext()).getCanonicalFile(), f = new File(new File(base, s.get(0)), s.get(1)).getCanonicalFile();
      if (!f.getPath().startsWith(base.getPath() + File.separator) || !f.isFile()) throw new FileNotFoundException(); return f;
    } catch (FileNotFoundException e) { throw e; } catch (IOException e) { throw new FileNotFoundException(); }
  }
  public boolean onCreate() { return true; }
  public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException { if (!"r".equals(modo)) throw new FileNotFoundException(); return ParcelFileDescriptor.open(arquivo(u), ParcelFileDescriptor.MODE_READ_ONLY); }
  public String getType(Uri u) { String n = u.getLastPathSegment(); return n != null && n.endsWith(".pdf") ? "application/pdf" : "image/jpeg"; }
  public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    try {
      File f = arquivo(u); if (p == null) p = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
      Object[] v = new Object[p.length]; for (int i = 0; i < p.length; i++) v[i] = OpenableColumns.DISPLAY_NAME.equals(p[i]) ? f.getName() : OpenableColumns.SIZE.equals(p[i]) ? (Object) f.length() : null;
      MatrixCursor c = new MatrixCursor(p, 1); c.addRow(v); return c;
    } catch (FileNotFoundException e) { return null; }
  }
  public Uri insert(Uri u, ContentValues v) { return null; }
  public int delete(Uri u, String s, String[] a) { return 0; }
  public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
