package br.luan.scancam;
import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;
/** Configuração da cópia no Google Drive, em passos. */
public class Drive extends Tela implements Motor.Ouvinte {
  private LinearLayout corpo; private EditText url; private TextView principal; private boolean ocupado;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16)); LinearLayout topo = linha(); TextView v = acao("Voltar", cor(R.color.acento), new Runnable() { public void run() { finish(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v); r.addView(topo);
    r.addView(medio("Cópia no Google Drive", 22, cor(R.color.texto)), lp(-1, -2, 0, 0, 8, 0, 16)); ScrollView rol = new ScrollView(this); rol.setVerticalScrollBarEnabled(false); corpo = coluna(); rol.addView(corpo); r.addView(rol, new LinearLayout.LayoutParams(-1, 0, 1)); principal = primario("", null); r.addView(principal, lp(-1, -2, 0, 0, 16, 0, 0)); setContentView(r); montar();
  }
  @Override protected void onResume() { super.onResume(); Motor.ouvir(this); }
  @Override protected void onPause() { super.onPause(); Motor.parar(this); }
  public void mudou(String d) { if (d.equals("nuvem") && Nuvem.ligada(this)) montar(); }
  private void paragrafo(String t) { TextView v = texto(t, 15, cor(R.color.texto)); v.setLineSpacing(dp(4), 1); corpo.addView(v, lp(-1, -2, 0, 0, 0, 0, 16)); }
  private void apoio(String t, int c) { corpo.addView(texto(t, 13, cor(c)), lp(-1, -2, 0, 0, 0, 0, 16)); }
  private void botao(String t, Runnable r) { principal.setText(t); clique(principal, r); }

  private void montar() {
    corpo.removeAllViews(); final SharedPreferences p = Nuvem.cfg(this); String pasta = p.getString("pastaNome", "");
    if (p.getString("url", "").isEmpty()) {
      paragrafo("Cada documento novo ou alterado é copiado para uma pasta sua, em subpastas por data. O envio passa só por um script que roda na sua conta Google.");
      paragrafo("1. Copie o código e abra o Apps Script.\n2. Crie um projeto, apague o que estiver lá e cole o código. Salve.\n3. Toque em Implantar, Nova implantação, tipo App da Web. Em Executar como, escolha Eu. Em Quem pode acessar, escolha Qualquer pessoa.\n4. Autorize e copie o endereço que termina em /exec.\n5. Cole o endereço aqui embaixo.");
      LinearLayout l = linha(); l.addView(secundario("Copiar código", new Runnable() { public void run() { copiarCodigo(); } }), new LinearLayout.LayoutParams(0, -2, 1)); l.addView(secundario("Abrir Apps Script", new Runnable() { public void run() { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://script.google.com/home/projects/create"))); } catch (ActivityNotFoundException e) { aviso("Nenhum navegador encontrado."); } } }), lp(0, -2, 1, 16, 0, 0, 0)); corpo.addView(l, lp(-1, -2, 0, 0, 0, 0, 24));
      corpo.addView(texto("Endereço do script", 13, cor(R.color.texto2)), lp(-1, -2, 0, 0, 0, 0, 4)); url = campo("https://script.google.com/macros/s/.../exec", ""); url.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); corpo.addView(url, lp(-1, -2, 0, 0, 0, 0, 16));
      apoio("O código contém uma chave secreta. Não compartilhe nem publique.", R.color.texto2); botao("Conectar", new Runnable() { public void run() { conectar(); } }); return;
    }
    if (pasta.isEmpty()) { paragrafo("Conectado. Agora escolha a pasta que vai receber as cópias."); botao("Escolher pasta", new Runnable() { public void run() { navegar("", new ArrayList<String>()); } }); corpo.addView(acao("Desconectar", cor(R.color.perigo), new Runnable() { public void run() { desconectar(); } }), lp(-2, -2, 0, 0, 0, 0, 0)); return; }
    boolean on = p.getBoolean("ligada", false); int n = Nuvem.pendentes(this); long q = p.getLong("quando", 0); String erro = p.getString("erro", "");
    corpo.addView(texto("Pasta", 13, cor(R.color.texto2))); corpo.addView(texto(pasta, 15, cor(R.color.texto)), lp(-1, -2, 0, 0, 4, 0, 16));
    apoio(!on ? "Cópia desligada" : Nuvem.rodando ? "Enviando" : n == 0 ? "Tudo copiado" + (q > 0 ? " em " + new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date(q)) : "") : n == 1 ? "1 documento na fila" : n + " documentos na fila", R.color.texto2); if (on && !erro.isEmpty()) apoio(erro, R.color.perigo);
    LinearLayout c = linha(); c.addView(chip(on ? "Ligada" : "Desligada", on, new Runnable() { public void run() { boolean x = !p.getBoolean("ligada", false); p.edit().putBoolean("ligada", x).apply(); if (x) Nuvem.agendar(Drive.this); else Nuvem.cancelar(Drive.this); montar(); } }), lp(-2, -2, 0, 0, 0, 8, 0)); boolean w = p.getBoolean("wifi", true); c.addView(chip("Só no Wi-Fi", w, new Runnable() { public void run() { p.edit().putBoolean("wifi", !p.getBoolean("wifi", true)).apply(); Nuvem.agendar(Drive.this); montar(); } })); corpo.addView(c, lp(-1, -2, 0, 0, 0, 0, 24));
    apoio("Excluir no app não apaga a cópia do Drive. Quem tiver acesso à pasta pode abrir os arquivos.", R.color.texto2);
    corpo.addView(acaoEsq("Trocar pasta", R.color.acento, new Runnable() { public void run() { navegar("", new ArrayList<String>()); } })); corpo.addView(acaoEsq("Desconectar", R.color.perigo, new Runnable() { public void run() { desconectar(); } }));
    botao("Copiar agora", new Runnable() { public void run() { if (!Nuvem.ligada(Drive.this)) { aviso("Ligue a cópia primeiro."); return; } if (Nuvem.rodando) return; Nuvem.rodando = true; Nuvem.cancelar(Drive.this); montar(); final Context a = getApplicationContext(); new Thread("nuvem") { public void run() { boolean r = true; try { r = Nuvem.enviarPendentes(a); } finally { Nuvem.rodando = false; } if (r) Nuvem.agendar(a); Motor.avisar("nuvem"); } }.start(); } });
  }
  private TextView acaoEsq(String t, int c, Runnable r) { TextView v = acao(t, cor(c), r); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(0, 0, 0, 0); return v; }
  private void copiarCodigo() {
    try { InputStream e = getAssets().open("drive.gs"); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = e.read(b)) > 0) o.write(b, 0, n); e.close(); ClipData d = ClipData.newPlainText("ScanCam", new String(o.toByteArray(), StandardCharsets.UTF_8).replace("__CHAVE__", Nuvem.chave(this)));
      PersistableBundle x = new PersistableBundle(); x.putBoolean("android.content.extra.IS_SENSITIVE", true); try { ClipDescription.class.getMethod("setExtras", PersistableBundle.class).invoke(d.getDescription(), x); } catch (Exception i) { android.util.Log.w("ScanCam", i.toString()); }
      ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(d); aviso("Código copiado"); } catch (IOException e) { aviso("Não consegui copiar o código."); }
  }
  private interface Pronto { void ok(JSONObject r) throws JSONException; }
  private void pedir(final String u, final JSONObject q, final Pronto f) {
    if (ocupado) return; ocupado = true; final CharSequence antes = principal.getText(); principal.setText("Aguarde");
    new Thread("drive") { public void run() { JSONObject r = null; String e = null; try { r = Nuvem.pedir(u, q.put("chave", Nuvem.chave(Drive.this)), null); } catch (Nuvem.Erro x) { e = x.getMessage(); } catch (Exception x) { e = "Sem conexão. Verifique a internet e tente de novo."; }
      final JSONObject o = r; final String er = e; Motor.ui.post(new Runnable() { public void run() { ocupado = false; if (isFinishing() || isDestroyed()) return; principal.setText(antes); if (er != null) { new AlertDialog.Builder(Drive.this).setMessage(er).setPositiveButton("Entendi", null).show(); return; } try { f.ok(o); } catch (JSONException x) { aviso("Resposta inesperada do script."); } } }); } }.start();
  }
  private void conectar() {
    final String u = url.getText().toString().trim(); if (!Nuvem.urlValida(u)) { aviso("Cole o endereço completo, que começa com https://script.google.com e termina em /exec."); return; }
    try { pedir(u, new JSONObject().put("acao", "pastas").put("pasta", ""), new Pronto() { public void ok(JSONObject r) throws JSONException { r.getJSONArray("pastas"); Nuvem.cfg(Drive.this).edit().putString("url", u).apply(); montar(); escolher(r, new ArrayList<String>()); } }); } catch (JSONException e) { throw new IllegalStateException(e); }
  }
  private void navegar(String id, final List<String> trilha) { try { pedir(Nuvem.cfg(this).getString("url", ""), new JSONObject().put("acao", "pastas").put("pasta", id), new Pronto() { public void ok(JSONObject r) throws JSONException { escolher(r, trilha); } }); } catch (JSONException e) { throw new IllegalStateException(e); } }
  /** Navegação simples: tocar entra na pasta; o botão usa a pasta aberta. */
  private void escolher(JSONObject r, final List<String> trilha) throws JSONException {
    final String id = r.getJSONObject("atual").getString("id"), nome = r.getJSONObject("atual").getString("nome"); JSONArray a = r.getJSONArray("pastas"); final List<String> ids = new ArrayList<String>(); List<String> nomes = new ArrayList<String>();
    if (!trilha.isEmpty()) { ids.add(trilha.get(trilha.size() - 1)); nomes.add("Voltar para a pasta anterior"); } for (int i = 0; i < a.length(); i++) { ids.add(a.getJSONObject(i).getString("id")); nomes.add(a.getJSONObject(i).getString("nome")); }
    AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(nome).setItems(nomes.toArray(new String[0]), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { List<String> t = new ArrayList<String>(trilha); if (!trilha.isEmpty() && i == 0) t.remove(t.size() - 1); else t.add(id); navegar(ids.get(i), t); } });
    b.setNeutralButton("Nova pasta", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { nova(id, trilha); } }).setNegativeButton("Cancelar", null);
    b.setPositiveButton("Usar esta pasta", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { SharedPreferences p = Nuvem.cfg(Drive.this); if (!id.equals(p.getString("pasta", ""))) { Arquivo.esquecerEnvios(Drive.this); p.edit().remove("indice").apply(); } p.edit().putString("pasta", id).putString("pastaNome", nome).putBoolean("ligada", true).putString("erro", "").apply(); Nuvem.agendar(Drive.this); montar(); } }).show();
  }
  private void nova(final String pai, final List<String> trilha) {
    final EditText e = campo("Nome da pasta", "ScanCam"); FrameLayout q = new FrameLayout(this); q.setPadding(dp(24), dp(16), dp(24), 0); q.addView(e);
    new AlertDialog.Builder(this).setTitle("Nova pasta").setView(q).setNegativeButton("Cancelar", null).setPositiveButton("Criar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { String n = e.getText().toString().trim(); if (n.isEmpty()) return; try { pedir(Nuvem.cfg(Drive.this).getString("url", ""), new JSONObject().put("acao", "criar").put("pasta", pai).put("nome", n), new Pronto() { public void ok(JSONObject r) throws JSONException { List<String> t = new ArrayList<String>(trilha); t.add(pai); navegar(r.getString("id"), t); } }); } catch (JSONException x) { throw new IllegalStateException(x); } } }).show();
  }
  private void desconectar() { new AlertDialog.Builder(this).setTitle("Desconectar do Google Drive?").setMessage("As cópias já feitas continuam no Drive. Para encerrar de vez, exclua também a implantação no Apps Script.").setNegativeButton("Cancelar", null).setPositiveButton("Desconectar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { Nuvem.cancelar(Drive.this); Nuvem.cfg(Drive.this).edit().clear().apply(); Arquivo.esquecerEnvios(Drive.this); montar(); } }).show(); }
}
