package br.luan.scancam;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
/** Revisão do escaneamento múltiplo: confere os itens achados, corrige e separa cada um em sua própria imagem. */
public class Varios extends Tela {
  private ArrayList<String> fotos; private String doc; private int atual; private boolean juntos, ocupado = true; private Area area; private TextView dica, remover, aplicar; private LinearLayout modos; private String ultimoDoc; private int total;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); fotos = getIntent().getStringArrayListExtra("fotos"); doc = getIntent().getStringExtra("doc"); atual = s == null ? 0 : s.getInt("atual"); juntos = s == null ? getSharedPreferences("cfg", 0).getBoolean("juntos", false) : s.getBoolean("juntos"); total = s == null ? 0 : s.getInt("total"); ultimoDoc = s == null ? null : s.getString("ultimo");
    if (fotos == null || atual >= fotos.size()) { finish(); return; }
    LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16)); LinearLayout topo = linha(); TextView v = acao("Cancelar", cor(R.color.acento), new Runnable() { public void run() { sair(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v); topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
    remover = acao("", cor(R.color.acento), new Runnable() { public void run() { if (ocupado) return; if (area.ativo >= 0) { area.itens.remove(area.ativo); area.ativo = -1; } else { area.itens.add(new float[]{.3f, .3f, .7f, .3f, .7f, .6f, .3f, .6f}); area.ativo = area.itens.size() - 1; } atualizar(); } }); topo.addView(remover); r.addView(topo);
    area = new Area(this, cor(R.color.acento), getResources().getDisplayMetrics().density); area.varios = true; area.mudou = new Runnable() { public void run() { atualizar(); } }; r.addView(area, lp(-1, 0, 1, 0, 8, 0, 8));
    dica = texto("", 13, cor(R.color.texto2)); dica.setGravity(Gravity.CENTER); r.addView(dica, lp(-1, -2, 0, 0, 0, 0, 16)); modos = linha(); modos.setGravity(Gravity.CENTER); if (doc == null) r.addView(modos, lp(-1, -2, 0, 0, 0, 0, 16));
    aplicar = primario("", new Runnable() { public void run() { separar(); } }); r.addView(aplicar); setContentView(r); carregar();
  }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putInt("atual", atual); o.putBoolean("juntos", juntos); o.putInt("total", total); o.putString("ultimo", ultimoDoc); }
  private void sair() { if (ocupado && area.b != null) return; if (total > 0) terminar(); else finish(); }
  @Override public void onBackPressed() { if (area != null && area.ativo >= 0) { area.ativo = -1; atualizar(); } else sair(); }

  private void carregar() {
    ocupado = true; area.b = null; area.itens.clear(); area.ativo = -1; atualizar(); final File f = new File(fotos.get(atual));
    Motor.fila.execute(new Runnable() { public void run() {
      Bitmap m = null; List<float[]> l = new ArrayList<float[]>();
      try { Bitmap g = Motor.abrir(f, 2000); m = Motor.reduzir(g, 1600); if (m != g) g.recycle(); l = Motor.detectarVarios(m); } catch (Throwable e) { android.util.Log.e("ScanCam", "varios", e); }
      final Bitmap b = m; final List<float[]> q = l;
      Motor.ui.post(new Runnable() { public void run() { if (isDestroyed()) return; ocupado = false; if (b == null) { aviso("Não consegui abrir esta foto."); proxima(); return; } area.b = b; area.itens.addAll(q); atualizar(); } });
    } });
  }
  private void atualizar() {
    int n = area.itens.size(); remover.setText(area.ativo >= 0 ? "Remover item " + (area.ativo + 1) : "Adicionar item"); remover.setTextColor(cor(area.ativo >= 0 ? R.color.perigo : R.color.acento));
    String foto = fotos.size() > 1 ? "Foto " + (atual + 1) + " de " + fotos.size() + ". " : "";
    dica.setText(foto + (ocupado ? area.b == null ? "Procurando os itens" : "Separando" : n == 0 ? "Nenhum item encontrado. Toque em Adicionar item." : area.ativo >= 0 ? "Arraste os cantos para ajustar" : "Toque em um item para ajustar ou remover")); aplicar.setText(n == 1 ? "Separar 1 item" : "Separar " + n + " itens");
    modos.removeAllViews(); modos.addView(chip("Itens separados", !juntos, new Runnable() { public void run() { modo(false); } }), lp(-2, -2, 0, 0, 0, 8, 0)); modos.addView(chip("Um só documento", juntos, new Runnable() { public void run() { modo(true); } })); area.invalidate();
  }
  private void modo(boolean j) { juntos = j; getSharedPreferences("cfg", 0).edit().putBoolean("juntos", j).apply(); atualizar(); }
  private void separar() {
    if (ocupado) return; if (area.itens.isEmpty()) { aviso("Adicione pelo menos um item."); return; } ocupado = true; area.ativo = -1; atualizar();
    final List<float[]> l = new ArrayList<float[]>(area.itens); final File f = new File(fotos.get(atual)); final Context c = getApplicationContext(); final String alvo = doc != null ? doc : juntos ? ultimoDoc : null; final boolean j = juntos;
    Motor.fila.execute(new Runnable() { public void run() {
      String d = null; boolean ok = false; try { d = Motor.separar(c, f, l, alvo, j); ok = true; } catch (Throwable e) { android.util.Log.e("ScanCam", "separar", e); }
      final String u = d; final boolean bom = ok; if (ok) f.delete();
      Motor.ui.post(new Runnable() { public void run() { if (isDestroyed()) return; ocupado = false; if (!bom) { aviso("Não consegui separar os itens. Verifique o espaço livre."); atualizar(); return; } total += l.size(); if (u != null) ultimoDoc = u; proxima(); } });
    } });
  }
  private void proxima() { atual++; if (atual < fotos.size()) carregar(); else if (total > 0) terminar(); else finish(); }
  private void terminar() {
    setResult(RESULT_OK); aviso(total == 1 ? "1 item salvo" : total + " itens salvos");
    if (doc == null) { if (juntos && ultimoDoc != null) startActivity(new Intent(this, Documento.class).putExtra("doc", ultimoDoc)); else startActivity(new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)); }
    finish();
  }
  @Override protected void onDestroy() { super.onDestroy(); if (isFinishing() && fotos != null) for (String f : fotos) new File(f).delete(); }
}
