package br.luan.scancam;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;
/** Biblioteca de documentos: uma pasta por documento, com doc.json, os originais e as páginas prontas. */
final class Arquivo {
  private Arquivo() {}
  static final class Pagina {
    String id = novoId(); float[] cantos; int giro, filtro = Visao.COR, versao = 1; boolean erro;
    Pagina copia() { Pagina p = new Pagina(); p.id = id; p.cantos = cantos == null ? null : cantos.clone(); p.giro = giro; p.filtro = filtro; p.versao = versao; p.erro = erro; return p; }
  }
  static final class Doc { String id = novoId(), titulo, grupo = "", etiquetas = "", enviado = "", remoto = ""; long criado = System.currentTimeMillis(), lixo; boolean favorito, foto; final List<Pagina> paginas = new ArrayList<Pagina>(); }

  private static Map<String, Doc> docs;
  private static String novoId() { return UUID.randomUUID().toString().substring(0, 13); }
  static File raiz(Context c) { return new File(c.getFilesDir(), "docs"); }
  static File pasta(Context c, String doc) { return new File(raiz(c), doc); }
  static File camera(Context c, String doc, String pag) { return new File(pasta(c, doc), pag + "_c.jpg"); }
  static File original(Context c, String doc, String pag) { return new File(pasta(c, doc), pag + "_o.jpg"); }
  static File pronta(Context c, String doc, Pagina p) { return new File(pasta(c, doc), p.id + "_" + p.versao + ".jpg"); }

  private static void carregar(Context c) {
    if (docs != null) return;
    docs = new HashMap<String, Doc>(); File[] fs = raiz(c).listFiles(); if (fs == null) return;
    for (File f : fs) try {
      File j = new File(f, "doc.json"); if (!j.exists()) continue;
      JSONObject o = new JSONObject(new String(java.nio.file.Files.readAllBytes(j.toPath()), StandardCharsets.UTF_8));
      Doc d = new Doc(); d.id = f.getName(); d.titulo = o.getString("titulo"); d.criado = o.getLong("criado"); d.grupo = o.optString("grupo"); d.etiquetas = o.optString("etiquetas"); d.enviado = o.optString("enviado"); d.remoto = o.optString("remoto"); d.lixo = o.optLong("lixo"); d.favorito = o.optBoolean("favorito"); d.foto = o.optBoolean("foto"); JSONArray a = o.getJSONArray("paginas");
      for (int i = 0; i < a.length(); i++) {
        JSONObject q = a.getJSONObject(i); Pagina p = new Pagina(); p.id = q.getString("id"); p.giro = q.optInt("giro"); p.filtro = q.optInt("filtro", Visao.COR); p.versao = q.optInt("versao", 1); p.erro = q.optBoolean("erro");
        JSONArray k = q.optJSONArray("cantos"); if (k != null && k.length() == 8) { p.cantos = new float[8]; for (int n = 0; n < 8; n++) p.cantos[n] = (float) k.getDouble(n); }
        d.paginas.add(p);
      }
      docs.put(d.id, d);
    } catch (Exception e) { android.util.Log.w("ScanCam", "Documento ilegível: " + f.getName(), e); }
  }

  private static void salvar(Context c, Doc d) {
    try {
      JSONArray a = new JSONArray();
      for (Pagina p : d.paginas) {
        JSONObject q = new JSONObject().put("id", p.id).put("giro", p.giro).put("filtro", p.filtro).put("versao", p.versao).put("erro", p.erro);
        if (p.cantos != null) { JSONArray k = new JSONArray(); for (float v : p.cantos) k.put((double) v); q.put("cantos", k); }
        a.put(q);
      }
      File dir = pasta(c, d.id), t = new File(dir, "doc.tmp"); dir.mkdirs();
      FileOutputStream o = new FileOutputStream(t);
      try { o.write(new JSONObject().put("titulo", d.titulo).put("criado", d.criado).put("grupo", d.grupo).put("etiquetas", d.etiquetas).put("enviado", d.enviado).put("remoto", d.remoto).put("lixo", d.lixo).put("favorito", d.favorito).put("foto", d.foto).put("paginas", a).toString().getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); } finally { o.close(); }
      if (!t.renameTo(new File(dir, "doc.json"))) throw new IOException("renomear");
    } catch (Exception e) { android.util.Log.e("ScanCam", "Falha ao salvar", e); }
  }

  static synchronized Doc criar(Context c) {
    carregar(c); Doc d = new Doc(); d.titulo = "Documento " + new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("pt", "BR")).format(new Date(d.criado));
    docs.put(d.id, d); salvar(c, d); return d;
  }
  static synchronized Doc criar(Context c, String tipo, int numero, boolean foto) {
    Doc d = criar(c); d.criado -= numero; d.foto = foto; d.titulo = tipo + " " + new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("pt", "BR")).format(new Date(d.criado)) + (numero > 0 ? " (" + numero + ")" : ""); salvar(c, d); return d;
  }
  static List<Doc> lista(Context c) { return lista(c, false); }
  static synchronized List<Doc> lista(Context c, boolean lixeira) {
    carregar(c); List<Doc> l = new ArrayList<Doc>(); for (Doc d : docs.values()) if ((d.lixo > 0) == lixeira) l.add(d);
    Collections.sort(l, new Comparator<Doc>() { public int compare(Doc a, Doc b) { return Long.compare(b.criado, a.criado); } }); return l;
  }
  static synchronized String titulo(Context c, String doc) { carregar(c); Doc d = docs.get(doc); return d == null ? "" : d.titulo; }
  static synchronized Doc doc(Context c, String id) { carregar(c); return docs.get(id); }
  static synchronized void organizar(Context c, String id, String grupo, String etiquetas, boolean favorito) { carregar(c); Doc d = docs.get(id); if (d == null) return; d.grupo = grupo.trim(); d.etiquetas = etiquetas.trim(); d.favorito = favorito; salvar(c, d); }
  static synchronized void lixeira(Context c, String id, boolean sim) { carregar(c); Doc d = docs.get(id); if (d == null) return; d.lixo = sim ? System.currentTimeMillis() : 0; salvar(c, d); }
  static synchronized List<String> grupos(Context c) { TreeSet<String> t = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER); for (Doc d : lista(c)) if (!d.grupo.isEmpty()) t.add(d.grupo); return new ArrayList<String>(t); }
  /** Muda sempre que o conteúdo ou o nome muda; diz se a cópia no Drive está em dia. */
  static synchronized String estado(Doc d) { StringBuilder s = new StringBuilder(d.titulo); for (Pagina p : d.paginas) s.append('|').append(p.id).append('.').append(p.versao); return Integer.toHexString(s.toString().hashCode()) + "-" + d.paginas.size(); }
  static synchronized void enviado(Context c, String id, String estado, String remoto) { Doc d = docs.get(id); if (d != null) { d.enviado = estado; d.remoto = remoto; salvar(c, d); } }
  static synchronized void esquecerEnvios(Context c) { carregar(c); for (Doc d : docs.values()) if (!d.enviado.isEmpty() || !d.remoto.isEmpty()) { d.enviado = d.remoto = ""; salvar(c, d); } }
  static synchronized boolean existe(Context c, String doc) { carregar(c); return doc != null && docs.containsKey(doc); }
  static synchronized List<Pagina> paginas(Context c, String doc) {
    carregar(c); List<Pagina> l = new ArrayList<Pagina>(); Doc d = docs.get(doc); if (d != null) for (Pagina p : d.paginas) l.add(p.copia()); return l;
  }
  static synchronized Pagina pagina(Context c, String doc, String pag) { carregar(c); Pagina p = achar(doc, pag); return p == null ? null : p.copia(); }
  private static Pagina achar(String doc, String pag) { Doc d = docs.get(doc); if (d != null) for (Pagina p : d.paginas) if (p.id.equals(pag)) return p; return null; }

  static synchronized void renomear(Context c, String doc, String t) { carregar(c); Doc d = docs.get(doc); if (d != null && !t.trim().isEmpty()) { d.titulo = t.trim(); salvar(c, d); } }
  static synchronized void incluir(Context c, String doc, Pagina p, int em) { carregar(c); Doc d = docs.get(doc); if (d != null) { d.paginas.add(em < 0 || em > d.paginas.size() ? d.paginas.size() : em, p); salvar(c, d); } }
  /** Grava os ajustes da página. Só gera nova versão da imagem se algo mudou. */
  static synchronized void ajustar(Context c, String doc, String pag, float[] cantos, int giro, int filtro) {
    carregar(c); Pagina p = achar(doc, pag); if (p == null) return;
    if (Arrays.equals(p.cantos, cantos) && p.giro == giro && p.filtro == filtro) return;
    p.cantos = cantos; p.giro = giro; p.filtro = filtro; p.versao++; salvar(c, docs.get(doc));
  }
  /** Cantos achados na importação; não cria versão nova. */
  static synchronized void importada(Context c, String doc, String pag, float[] cantos, boolean erro) {
    Pagina p = achar(doc, pag); if (p == null) return; if (cantos != null) p.cantos = cantos; p.erro = erro; salvar(c, docs.get(doc));
  }
  static synchronized void mover(Context c, String doc, int de, int para) {
    Doc d = docs.get(doc); if (d == null || de == para || de < 0 || para < 0 || de >= d.paginas.size() || para >= d.paginas.size()) return;
    d.paginas.add(para, d.paginas.remove(de)); salvar(c, d);
  }
  /** Tira a página da lista, sem apagar os arquivos (permite desfazer). Devolve a posição. */
  static synchronized int retirar(Context c, String doc, String pag) {
    Doc d = docs.get(doc); if (d == null) return -1;
    for (int i = 0; i < d.paginas.size(); i++) if (d.paginas.get(i).id.equals(pag)) { d.paginas.remove(i); salvar(c, d); return i; }
    return -1;
  }
  static void apagarArquivos(Context c, String doc, String pag) { File[] fs = pasta(c, doc).listFiles(); if (fs != null) for (File f : fs) if (f.getName().startsWith(pag + "_")) f.delete(); }
  static synchronized void apagar(Context c, String doc) { carregar(c); docs.remove(doc); File p = pasta(c, doc); File[] fs = p.listFiles(); if (fs != null) for (File f : fs) f.delete(); p.delete(); }
  /** Remove sobras de páginas excluídas e documentos vazios. Chamar só ao abrir o app. */
  static synchronized void limpar(Context c) {
    carregar(c);
    for (Doc d : new ArrayList<Doc>(docs.values())) {
      if (d.paginas.isEmpty() || (d.lixo > 0 && System.currentTimeMillis() - d.lixo > 30L * 86400000)) { apagar(c, d.id); continue; }
      Map<String, Integer> ids = new HashMap<String, Integer>(); for (Pagina p : d.paginas) ids.put(p.id, p.versao);
      File[] fs = pasta(c, d.id).listFiles(); if (fs == null) continue;
      for (File f : fs) { String n = f.getName(); int i = n.indexOf('_'); if (i < 0) continue; Integer v = ids.get(n.substring(0, i)); String r = n.substring(i + 1);
        if (v == null || (!r.equals("o.jpg") && !r.equals("c.jpg") && !r.equals(v + ".jpg"))) f.delete(); }
    }
  }
}
