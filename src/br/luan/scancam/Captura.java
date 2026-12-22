package br.luan.scancam;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
/** Câmera: mostra as bordas achadas ao vivo e fotografa sozinha quando a folha está parada. */
public class Captura extends Tela {
  private static final int CLARO = 0xFFEDEDED, APOIO = 0xFF9A9A96, ACENTO = 0xFF6C9BFF;
  private volatile String doc; private boolean novo, concluirDepois; private volatile boolean varios; private TextView modo; private int salvas;
  private TextureView tv; private Moldura moldura; private Bordas bordas; private TextView dica, luz, auto, concluir, permitir; private View disparo;
  private HandlerThread fio, fioVisao; private Handler mao, maoVisao; private CameraDevice cam; private CameraCaptureSession sessao; private CaptureRequest.Builder previa; private ImageReader leitor; private Size tamPrevia; private int orientacao; private boolean temLuz;
  private boolean ativa, abrindo, luzLigada, automatico, fotografando, armado = true; private volatile boolean focado = true; private Bitmap quadro; private boolean analisando;
  private float[] ultimo, suave, capturado; private int firmes, perdidos; private long aviso;

  @Override public void onCreate(Bundle s) {
    super.onCreate(s); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); getWindow().setStatusBarColor(Color.BLACK); getWindow().setNavigationBarColor(Color.BLACK);
    doc = s != null ? s.getString("doc") : getIntent().getStringExtra("doc"); novo = s != null ? s.getBoolean("novo") : doc == null; salvas = s != null ? s.getInt("salvas") : 0; automatico = getSharedPreferences("cfg", 0).getBoolean("automatico", true); varios = getIntent().hasExtra("varios") ? getIntent().getBooleanExtra("varios", false) : getSharedPreferences("cfg", 0).getBoolean("varios", false);
    LinearLayout r = coluna(); r.setBackgroundColor(Color.BLACK); LinearLayout topo = linha(); topo.setPadding(dp(16), dp(8), dp(16), dp(8));
    topo.addView(acao("Fechar", CLARO, new Runnable() { public void run() { sair(); } })); topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
    modo = acao("", CLARO, new Runnable() { public void run() { if (fotografando) return; varios = !varios; getSharedPreferences("cfg", 0).edit().putBoolean("varios", varios).apply(); ultimo = suave = null; firmes = 0; armado = true; quadro = null; bordas.mostrar(null, 0); rotulos(); } }); topo.addView(modo); luz = acao("", CLARO, new Runnable() { public void run() { luzLigada = !luzLigada; rotulos(); repetir(); } }); topo.addView(luz); auto = acao("", CLARO, new Runnable() { public void run() { automatico = !automatico; firmes = 0; armado = true; getSharedPreferences("cfg", 0).edit().putBoolean("automatico", automatico).apply(); rotulos(); } }); topo.addView(auto); r.addView(topo);
    FrameLayout meio = new FrameLayout(this); moldura = new Moldura(this); tv = new TextureView(this); moldura.addView(tv, new FrameLayout.LayoutParams(-1, -1)); bordas = new Bordas(this, dp(3)); moldura.addView(bordas, new FrameLayout.LayoutParams(-1, -1)); meio.addView(moldura, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    permitir = primario("Permitir câmera", new Runnable() { public void run() { pedirCamera(); } }); permitir.setBackground(forma(ACENTO, 10, 0)); permitir.setTextColor(0xFF0B0B0B); permitir.setVisibility(View.GONE); meio.addView(permitir, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); r.addView(meio, new LinearLayout.LayoutParams(-1, 0, 1));
    dica = texto("", 15, CLARO); dica.setGravity(Gravity.CENTER); dica.setMinHeight(dp(44)); r.addView(dica, lp(-1, -2, 0, 16, 0, 16, 0));
    LinearLayout b = linha(); b.setPadding(dp(16), dp(8), dp(16), dp(24)); b.addView(acao("Galeria", CLARO, new Runnable() { public void run() { abrirGaleria(); } }), new LinearLayout.LayoutParams(0, -2, 1));
    disparo = new Disparo(this); disparo.setContentDescription("Fotografar"); clique(disparo, new Runnable() { public void run() { fotografar(); } }); b.addView(disparo, new LinearLayout.LayoutParams(dp(72), dp(72)));
    concluir = acao("", ACENTO, new Runnable() { public void run() { concluir(); } }); b.addView(concluir, new LinearLayout.LayoutParams(0, -2, 1)); r.addView(b); setContentView(r); rotulos();
    tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
      public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) { abrir(); } public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) {} public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { return true; } public void onSurfaceTextureUpdated(SurfaceTexture t) {} });
    if (s == null && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) pedirCamera();
  }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putString("doc", doc); o.putBoolean("novo", novo); o.putInt("salvas", salvas); }
  private void rotulos() { modo.setText(varios ? "Vários itens" : "Uma folha"); modo.setTextColor(varios ? ACENTO : CLARO); auto.setVisibility(varios ? View.GONE : View.VISIBLE); luz.setText(luzLigada ? "Luz ligada" : "Luz"); luz.setTextColor(luzLigada ? ACENTO : CLARO); auto.setText(automatico ? "Automático" : "Manual"); auto.setTextColor(automatico ? ACENTO : CLARO); concluir.setText(salvas == 0 ? "" : "Concluir (" + salvas + ")"); concluir.setEnabled(salvas > 0); }
  private void dizer(String t) { if (!t.contentEquals(dica.getText())) dica.setText(t); }

  // ---------- Permissão e ciclo de vida ----------
  private void pedirCamera() {
    boolean ja = getSharedPreferences("cfg", 0).getBoolean("pediu", false);
    if (ja && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); return; }
    requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
  }
  @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { if (r.length > 0) getSharedPreferences("cfg", 0).edit().putBoolean("pediu", true).apply(); if (ativa) abrir(); }
  @Override protected void onResume() {
    super.onResume(); ativa = true; fio = new HandlerThread("camera"); fio.start(); mao = new Handler(fio.getLooper()); fioVisao = new HandlerThread("visao"); fioVisao.start(); maoVisao = new Handler(fioVisao.getLooper()); analisando = fotografando = false; firmes = 0; ultimo = suave = null; abrir(); Motor.ui.postDelayed(olhar, 400);
  }
  @Override protected void onPause() { super.onPause(); ativa = false; Motor.ui.removeCallbacks(olhar); Motor.ui.removeCallbacks(destravar); fechar(); fio.quitSafely(); fioVisao.quitSafely(); }
  private void fechar() {
    try { if (sessao != null) sessao.close(); } catch (RuntimeException e) { android.util.Log.w("ScanCam", e); }
    if (cam != null) cam.close(); if (leitor != null) leitor.close(); sessao = null; cam = null; leitor = null; previa = null; abrindo = false;
  }
  private void falha(String t) { fechar(); dizer(t); }

  // ---------- Câmera ----------
  private void abrir() {
    if (!ativa || cam != null || abrindo || !tv.isAvailable()) return;
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { permitir.setVisibility(View.VISIBLE); dizer("O ScanCam precisa da câmera para digitalizar"); return; }
    permitir.setVisibility(View.GONE);
    try {
      CameraManager m = (CameraManager) getSystemService(CAMERA_SERVICE); String id = null; CameraCharacteristics c = null;
      for (String i : m.getCameraIdList()) { CameraCharacteristics x = m.getCameraCharacteristics(i); Integer f = x.get(CameraCharacteristics.LENS_FACING); if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = i; c = x; break; } }
      if (id == null) { dizer("Não encontrei a câmera traseira"); return; }
      StreamConfigurationMap k = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP); Integer o = c.get(CameraCharacteristics.SENSOR_ORIENTATION); orientacao = o == null ? 90 : o; Boolean fl = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE); temLuz = fl != null && fl; luz.setVisibility(temLuz ? View.VISIBLE : View.GONE);
      Size foto = escolher(k.getOutputSizes(ImageFormat.JPEG), 4700); tamPrevia = escolher(k.getOutputSizes(SurfaceTexture.class), 1440); moldura.razao(foto.getWidth() / (float) foto.getHeight());
      leitor = ImageReader.newInstance(foto.getWidth(), foto.getHeight(), ImageFormat.JPEG, 2); leitor.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() { public void onImageAvailable(ImageReader r) { receber(r); } }, mao); abrindo = true;
      m.openCamera(id, new CameraDevice.StateCallback() {
        public void onOpened(CameraDevice d) { abrindo = false; if (!ativa) { d.close(); return; } cam = d; iniciar(); }
        public void onDisconnected(CameraDevice d) { d.close(); if (cam == d) falha("A câmera foi usada por outro app. Feche e abra de novo."); abrindo = false; }
        public void onError(CameraDevice d, int e) { d.close(); abrindo = false; if (ativa) falha("Não consegui abrir a câmera. Feche e abra de novo."); }
      }, Motor.ui);
    } catch (CameraAccessException e) { falha("A câmera está em uso ou bloqueada."); } catch (RuntimeException e) { android.util.Log.e("ScanCam", "abrir", e); falha("Não consegui abrir a câmera."); }
  }
  /** Maior tamanho 4:3 com o lado maior até o limite; se não houver, o maior de qualquer proporção. */
  static Size escolher(Size[] l, int max) {
    Size a = null, b = null;
    for (Size s : l) { long n = (long) s.getWidth() * s.getHeight(); if (s.getWidth() > max || s.getWidth() < s.getHeight()) continue; if (b == null || n > (long) b.getWidth() * b.getHeight()) b = s; if (Math.abs(s.getWidth() / (float) s.getHeight() - 4 / 3f) < .03f && (a == null || n > (long) a.getWidth() * a.getHeight())) a = s; }
    return a != null ? a : b != null ? b : l[0];
  }
  private void iniciar() {
    try {
      SurfaceTexture t = tv.getSurfaceTexture(); if (t == null) return; t.setDefaultBufferSize(tamPrevia.getWidth(), tamPrevia.getHeight()); final Surface s = new Surface(t); previa = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW); previa.addTarget(s); final CameraDevice dona = cam;
      cam.createCaptureSession(Arrays.asList(s, leitor.getSurface()), new CameraCaptureSession.StateCallback() { public void onConfigured(CameraCaptureSession x) { if (cam != dona || !ativa) { x.close(); return; } sessao = x; repetir(); } public void onConfigureFailed(CameraCaptureSession x) { if (cam == dona) falha("Não consegui iniciar a câmera."); } }, Motor.ui);
    } catch (Exception e) { android.util.Log.e("ScanCam", "iniciar", e); falha("Não consegui iniciar a câmera."); }
  }
  private void comum(CaptureRequest.Builder b) { b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO); b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE); b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON); if (temLuz) b.set(CaptureRequest.FLASH_MODE, luzLigada ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF); }
  private void repetir() {
    if (sessao == null || previa == null) return;
    try { comum(previa); sessao.setRepeatingRequest(previa.build(), new CameraCaptureSession.CaptureCallback() { public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest q, TotalCaptureResult r) { Integer a = r.get(CaptureResult.CONTROL_AF_STATE); focado = a == null || (a != CaptureResult.CONTROL_AF_STATE_PASSIVE_SCAN && a != CaptureResult.CONTROL_AF_STATE_ACTIVE_SCAN); } }, mao); }
    catch (Exception e) { android.util.Log.e("ScanCam", "repetir", e); }
  }
  private void fotografar() {
    if (sessao == null || fotografando) return; fotografando = true; armado = false; capturado = suave == null ? null : suave.clone(); firmes = 0; disparo.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); dizer("Fotografando, mantenha firme");
    try {
      CaptureRequest.Builder b = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE); b.addTarget(leitor.getSurface()); comum(b); b.set(CaptureRequest.JPEG_ORIENTATION, orientacao); b.set(CaptureRequest.JPEG_QUALITY, (byte) 95);
      sessao.capture(b.build(), new CameraCaptureSession.CaptureCallback() { public void onCaptureFailed(CameraCaptureSession s, CaptureRequest q, CaptureFailure f) { Motor.ui.post(destravar); } }, mao); Motor.ui.postDelayed(destravar, 8000);
    } catch (Exception e) { android.util.Log.e("ScanCam", "fotografar", e); destravar.run(); }
  }
  private final Runnable destravar = new Runnable() { public void run() { Motor.ui.removeCallbacks(this); if (!fotografando) return; fotografando = false; armado = true; aviso = SystemClock.uptimeMillis() + 2500; dizer("A foto falhou. Tente de novo."); if (concluirDepois) { concluirDepois = false; sair(); } } };
  /** Recebe o JPEG no fio da câmera, grava e põe na fila. */
  private void receber(ImageReader r) {
    byte[] d; Image i = null;
    try { i = r.acquireNextImage(); if (i == null) return; ByteBuffer b = i.getPlanes()[0].getBuffer(); d = new byte[b.remaining()]; b.get(d); } catch (IllegalStateException e) { return; } finally { if (i != null) i.close(); }
    final Context c = getApplicationContext(); boolean ok = false;
    if (varios) {
      final File f = new File(pastaVarios(c), UUID.randomUUID() + ".jpg"); try { FileOutputStream o = new FileOutputStream(f); try { o.write(d); } finally { o.close(); } ok = true; } catch (IOException e) { android.util.Log.e("ScanCam", "gravar foto", e); }
      final boolean bom = ok; Motor.ui.post(new Runnable() { public void run() { Motor.ui.removeCallbacks(destravar); fotografando = false; concluirDepois = false; armado = true; if (!bom) { dizer("Sem espaço para salvar a foto"); return; } if (isFinishing()) return; bordas.piscar(); abrirVarios(new ArrayList<String>(Collections.singletonList(f.getPath())), doc); } }); return;
    }
    try { synchronized (this) { if (doc == null) doc = Arquivo.criar(c).id; } Arquivo.Pagina p = new Arquivo.Pagina(); FileOutputStream o = new FileOutputStream(Arquivo.camera(c, doc, p.id)); try { o.write(d); } finally { o.close(); } Arquivo.incluir(c, doc, p, -1); Motor.pedir(c, doc, p.id); ok = true; } catch (IOException e) { android.util.Log.e("ScanCam", "gravar foto", e); }
    final boolean certo = ok; Motor.ui.post(new Runnable() { public void run() { Motor.ui.removeCallbacks(destravar); fotografando = false; if (certo) { salvas++; bordas.piscar(); dizer(salvas == 1 ? "Página salva. Vire para a próxima ou conclua." : salvas + " páginas salvas. Vire para a próxima ou conclua."); } else { armado = true; dizer("Sem espaço para salvar a foto"); } aviso = SystemClock.uptimeMillis() + 2500; rotulos(); if (concluirDepois) { concluirDepois = false; sair(); } } });
  }

  // ---------- Detecção ao vivo ----------
  private final Runnable olhar = new Runnable() { public void run() {
    if (!ativa) return; Motor.ui.postDelayed(this, 130); if (analisando || sessao == null || fotografando || !tv.isAvailable()) return;
    if (quadro == null) { int l = varios ? 400 : 320, m = Math.round(l * tv.getWidth() / (float) Math.max(1, tv.getHeight())); quadro = Bitmap.createBitmap(Math.max(120, m), l, Bitmap.Config.ARGB_8888); }
    tv.getBitmap(quadro); final int w = quadro.getWidth(), h = quadro.getHeight(); final int[] p = Motor.pixels(quadro); analisando = true;
    if (varios) { maoVisao.post(new Runnable() { public void run() { List<float[]> v = new ArrayList<float[]>(); try { v = Visao.detectarVarios(p, w, h); } catch (RuntimeException e) { android.util.Log.w("ScanCam", e); } final List<float[]> r = v; Motor.ui.post(new Runnable() { public void run() { analisando = false; if (!ativa || fotografando || !varios) return; bordas.mostrar(r); dizer(r.isEmpty() ? "Espalhe os itens, sem encostar um no outro" : r.size() == 1 ? "1 item encontrado. Toque para fotografar." : r.size() + " itens encontrados. Toque para fotografar."); } }); } }); return; }
    maoVisao.post(new Runnable() { public void run() { float[] q = null; try { q = Visao.detectar(Visao.cinza(p), w, h); } catch (RuntimeException e) { android.util.Log.w("ScanCam", e); } final float[] r = q; Motor.ui.post(new Runnable() { public void run() { analisando = false; if (ativa && !fotografando && !varios) avaliar(r); } }); } });
  } };
  static float distancia(float[] a, float[] b) { float m = 0; for (int i = 0; i < 8; i += 2) m = Math.max(m, (float) Math.hypot(a[i] - b[i], a[i + 1] - b[i + 1])); return m; }
  private void avaliar(float[] q) {
    boolean calado = SystemClock.uptimeMillis() < aviso;
    if (q == null) { if (++perdidos >= 3) { ultimo = suave = null; firmes = 0; armado = true; bordas.mostrar(null, 0); if (!calado) dizer("Procurando a folha"); } return; }
    perdidos = 0; float d = ultimo == null ? 1 : distancia(q, ultimo); ultimo = q; if (suave == null || d > .06f) suave = q.clone(); else for (int i = 0; i < 8; i++) suave[i] += (q[i] - suave[i]) * .5f;
    firmes = d < .015f ? firmes + 1 : 0; if (!armado && (capturado == null || distancia(q, capturado) > .07f)) armado = true;
    boolean conta = automatico && armado; bordas.mostrar(suave, conta ? Math.min(1, firmes / 6f) : 0);
    if (!calado) dizer(!automatico ? "Folha encontrada. Toque para fotografar." : !armado ? "Vire para a próxima página ou conclua" : firmes < 2 ? "Folha encontrada" : "Mantenha firme");
    if (conta && firmes >= 6 && focado && !calado) fotografar();
  }

  // ---------- Saída ----------
  private void concluir() { if (fotografando) { concluirDepois = true; return; } if (salvas == 0 || doc == null) return; if (novo) startActivity(new Intent(this, Documento.class).putExtra("doc", doc)); finish(); }
  private void sair() { if (salvas > 0 || fotografando) concluir(); else finish(); }
  @Override public void onBackPressed() { sair(); }
  @Override public boolean onKeyDown(int k, KeyEvent e) { if (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP) { if (e.getRepeatCount() == 0) fotografar(); return true; } return super.onKeyDown(k, e); }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d); if (r != RESULT_OK) return; if (q == VARIOS) { if (novo && doc != null) startActivity(new Intent(this, Documento.class).putExtra("doc", doc)); finish(); return; } if (q != GALERIA) return; final List<Uri> us = escolhidas(d); if (us.isEmpty()) return; if (varios) { separarDaGaleria(us, doc); return; } if (doc == null) doc = Arquivo.criar(this).id; final int antes = Arquivo.paginas(this, doc).size();
    importar(us, doc, new Runnable() { public void run() { salvas += Arquivo.paginas(Captura.this, doc).size() - antes; rotulos(); if (!isFinishing()) concluir(); } });
  }

  /** Mantém a prévia na proporção exata da foto, sem cortar. */
  static final class Moldura extends FrameLayout {
    private float r = 4 / 3f; Moldura(Context c) { super(c); } void razao(float v) { if (Math.abs(v - r) > .001f) { r = v; requestLayout(); } }
    @Override protected void onMeasure(int a, int b) { int w = MeasureSpec.getSize(a), h = MeasureSpec.getSize(b); if (w * r > h) w = Math.round(h / r); else h = Math.round(w * r); super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)); }
  }
  static final class Bordas extends View {
    private List<float[]> l2 = new ArrayList<float[]>(); private float prog; private long clarao; private final Paint l = new Paint(1), f = new Paint(1); private final Path p = new Path();
    Bordas(Context c, int e) { super(c); l.setColor(ACENTO); l.setStyle(Paint.Style.STROKE); l.setStrokeWidth(e); l.setStrokeJoin(Paint.Join.ROUND); }
    void mostrar(float[] v, float pr) { l2 = new ArrayList<float[]>(); if (v != null) l2.add(v.clone()); prog = pr; invalidate(); } void mostrar(List<float[]> v) { l2 = v; prog = 0; invalidate(); } void piscar() { clarao = SystemClock.uptimeMillis(); invalidate(); }
    @Override protected void onDraw(Canvas c) {
      for (float[] q : l2) { int w = getWidth(), h = getHeight(); p.reset(); p.moveTo(q[0] * w, q[1] * h); for (int i = 2; i < 8; i += 2) p.lineTo(q[i] * w, q[i + 1] * h); p.close(); f.setColor(ACENTO); f.setAlpha(Math.round(25 + 65 * prog)); c.drawPath(p, f); c.drawPath(p, l); }
      long t = SystemClock.uptimeMillis() - clarao; if (clarao > 0 && t < 180) { f.setColor(Color.WHITE); f.setAlpha((int) (130 * (1 - t / 180f))); c.drawRect(0, 0, getWidth(), getHeight(), f); postInvalidateOnAnimation(); }
    }
  }
  static final class Disparo extends View {
    private final Paint a = new Paint(1), b = new Paint(1); Disparo(Context c) { super(c); a.setColor(CLARO); a.setStyle(Paint.Style.STROKE); b.setColor(CLARO); setClickable(true); }
    @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
    @Override protected void onDraw(Canvas c) { float r = getWidth() / 2f; a.setStrokeWidth(r * .08f); c.drawCircle(r, r, r * .92f, a); c.drawCircle(r, r, r * (isPressed() ? .68f : .76f), b); }
  }
}
