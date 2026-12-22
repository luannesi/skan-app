package br.luan.scancam;
import android.app.job.*;
import android.content.*;
import android.util.Base64;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;
/** Cópia no Google Drive por um Apps Script do próprio usuário. Desligada por padrão. */
final class Nuvem {
  private Nuvem() {}
  static final class Erro extends IOException { final boolean definitivo; Erro(String m, boolean d) { super(m); definitivo = d; } }
  private static final int TRABALHO = 1; private static final long MAXIMO = 35L << 20;
  static volatile boolean rodando;
  static SharedPreferences cfg(Context c) { return c.getSharedPreferences("nuvem", 0); }
  static boolean ligada(Context c) { SharedPreferences p = cfg(c); return p.getBoolean("ligada", false) && !p.getString("url", "").isEmpty() && !p.getString("pasta", "").isEmpty(); }
  static String chave(Context c) { SharedPreferences p = cfg(c); String k = p.getString("chave", ""); if (k.isEmpty()) { byte[] b = new byte[24]; new java.security.SecureRandom().nextBytes(b); k = Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING); p.edit().putString("chave", k).apply(); } return k; }
  static boolean urlValida(String u) { return u.matches("https://script\\.google\\.com/(a/macros/[\\w.-]+|macros)/s/[\\w-]+/exec"); }

  /** Agenda o envio para dali a alguns segundos; chamadas seguidas apenas adiam. */
  static void agendar(Context c) {
    if (!ligada(c)) return; JobScheduler j = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); if (rodando) return;
    j.schedule(new JobInfo.Builder(TRABALHO, new ComponentName(c, NuvemJob.class)).setRequiredNetworkType(cfg(c).getBoolean("wifi", true) ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(15000).setBackoffCriteria(60000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
  }
  static void cancelar(Context c) { ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(TRABALHO); }
  static int pendentes(Context c) { int n = 0; for (Arquivo.Doc d : Arquivo.lista(c)) if (!Arquivo.estado(d).equals(d.enviado)) n++; return n; }

  /** Envia o que mudou. Devolve true se deve tentar de novo depois. */
  static boolean enviarPendentes(Context c) {
    SharedPreferences p = cfg(c); boolean repetir = false, enviou = false; String erro = "";
    for (Arquivo.Doc d : Arquivo.lista(c)) {
      if (!ligada(c)) return false; String estado = Arquivo.estado(d); if (estado.equals(d.enviado)) continue;
      boolean pronto = true; for (Arquivo.Pagina g : Arquivo.paginas(c, d.id)) if (!g.erro && !Arquivo.pronta(c, d.id, g).exists()) pronto = false; else if (g.erro) pronto = false; if (!pronto) continue;
      File dir = Exportar.novaPasta(c);
      try {
        File f = Exportar.gerar(c, d.id, !d.foto || Arquivo.paginas(c, d.id).size() > 1, dir).get(0);
        if (f.length() > MAXIMO) throw new Erro("\"" + d.titulo + "\" passa do limite de envio do Google. Divida o documento.", true);
        JSONObject r = pedir(p.getString("url", ""), new JSONObject().put("chave", chave(c)).put("acao", "enviar").put("pasta", p.getString("pasta", "")).put("data", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(d.criado))).put("nome", f.getName()).put("mime", f.getName().endsWith(".pdf") ? "application/pdf" : "image/jpeg").put("anterior", d.remoto), f);
        Arquivo.enviado(c, d.id, estado, r.getString("id")); enviou = true;
      } catch (Erro e) { erro = e.getMessage(); if (!e.definitivo) { repetir = true; break; } if (!erro.startsWith("\"")) break; }
      catch (Exception e) { Log.w("ScanCam", "envio", e); erro = "Sem conexão com o Google Drive. Vou tentar de novo."; repetir = true; break; }
      finally { File[] l = dir.listFiles(); if (l != null) for (File f : l) f.delete(); dir.delete(); }
    }
    if (enviou) try { indice(c); } catch (Exception e) { Log.w("ScanCam", "índice", e); }
    SharedPreferences.Editor e = p.edit().putString("erro", erro); if (erro.isEmpty()) e.putLong("quando", System.currentTimeMillis()); e.apply(); return repetir;
  }
  /** Lista de documentos com pastas e etiquetas, para uma futura restauração. */
  private static void indice(Context c) throws Exception {
    JSONArray a = new JSONArray(); for (Arquivo.Doc d : Arquivo.lista(c)) a.put(new JSONObject().put("titulo", d.titulo).put("criado", d.criado).put("pasta", d.grupo).put("etiquetas", d.etiquetas).put("favorito", d.favorito).put("arquivo", d.remoto));
    File f = File.createTempFile("indice", ".json", c.getCacheDir());
    try { FileOutputStream o = new FileOutputStream(f); try { o.write(new JSONObject().put("versao", 1).put("documentos", a).toString(1).getBytes(StandardCharsets.UTF_8)); } finally { o.close(); }
      SharedPreferences p = cfg(c); JSONObject r = pedir(p.getString("url", ""), new JSONObject().put("chave", chave(c)).put("acao", "enviar").put("pasta", p.getString("pasta", "")).put("nome", "scancam-indice.json").put("mime", "application/json").put("anterior", p.getString("indice", "")), f); p.edit().putString("indice", r.getString("id")).apply(); }
    finally { f.delete(); }
  }

  /** Envia o JSON (com o arquivo em base64 no campo "dados") e lê a resposta. O Apps Script sempre responde por um redirecionamento. */
  static JSONObject pedir(String url, JSONObject q, File f) throws IOException {
    String t = q.toString(); byte[] ini = (f == null ? t : t.substring(0, t.length() - 1) + ",\"dados\":\"").getBytes(StandardCharsets.UTF_8), fim = (f == null ? "" : "\"}").getBytes(StandardCharsets.UTF_8); long total = ini.length + fim.length + (f == null ? 0 : (f.length() + 2) / 3 * 4);
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    try {
      h.setInstanceFollowRedirects(false); h.setConnectTimeout(20000); h.setReadTimeout(120000); h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json; charset=utf-8"); h.setFixedLengthStreamingMode(total);
      OutputStream o = new BufferedOutputStream(h.getOutputStream(), 65536); o.write(ini);
      if (f != null) { InputStream e = new BufferedInputStream(new FileInputStream(f), 65536); try { byte[] b = new byte[57 * 1024]; int n; while ((n = encher(e, b)) > 0) o.write(Base64.encode(b, 0, n, Base64.NO_WRAP)); } finally { e.close(); } o.write(fim); }
      o.close(); int s = h.getResponseCode();
      for (int volta = 0; volta < 5 && (s == 301 || s == 302 || s == 303 || s == 307); volta++) {
        String l = h.getHeaderField("Location"); h.disconnect(); if (l == null) break; URL u = new URL(new URL(url), l); String host = u.getHost();
        if (!u.getProtocol().equals("https") || !(host.endsWith(".google.com") || host.endsWith(".googleusercontent.com"))) throw new Erro("Resposta inesperada do Google.", true);
        if (host.equals("accounts.google.com")) throw new Erro("O script pede login. Na implantação, escolha \"Qualquer pessoa\" em Quem pode acessar.", true);
        h = (HttpURLConnection) u.openConnection(); h.setInstanceFollowRedirects(false); h.setConnectTimeout(20000); h.setReadTimeout(120000); s = h.getResponseCode();
      }
      if (s == 401 || s == 403 || s == 404) throw new Erro("O Google recusou o acesso. Confira o endereço e a implantação do script.", true);
      if (s != 200) throw new Erro("O Google respondeu com erro " + s + ". Vou tentar de novo.", false);
      InputStream e = h.getInputStream(); ByteArrayOutputStream m = new ByteArrayOutputStream(); try { byte[] b = new byte[8192]; int n; while ((n = e.read(b)) > 0 && m.size() < 2 << 20) m.write(b, 0, n); } finally { e.close(); }
      JSONObject r; try { r = new JSONObject(m.toString("UTF-8")); } catch (JSONException x) { throw new Erro("O endereço não respondeu como o script do ScanCam. Confira se o código foi colado e implantado.", true); }
      String er = r.optString("erro"); if (er.equals("chave")) throw new Erro("A chave do script é diferente. Copie o código de novo e reimplante.", true); if (!er.isEmpty()) throw new Erro("Google Drive: " + er, false);
      return r;
    } finally { h.disconnect(); }
  }
  /** Lê até encher o bloco (múltiplo de 3), para o base64 não ter preenchimento no meio. */
  private static int encher(InputStream e, byte[] b) throws IOException { int t = 0, n; while (t < b.length && (n = e.read(b, t, b.length - t)) > 0) t += n; return t; }
}
