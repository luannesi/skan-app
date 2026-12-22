package br.luan.scancam;
import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;
/** Documentos excluídos, guardados por 30 dias. */
public class Lixeira extends Tela {
  private LinearLayout lista; private TextView info;
  @Override public void onCreate(Bundle s) {
    super.onCreate(s); LinearLayout r = preparar(); r.setPadding(dp(24), dp(8), dp(24), dp(16)); LinearLayout topo = linha(); TextView v = acao("Voltar", cor(R.color.acento), new Runnable() { public void run() { finish(); } }); v.setPadding(0, 0, dp(16), 0); topo.addView(v); topo.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, 1, 1));
    topo.addView(acao("Esvaziar", cor(R.color.perigo), new Runnable() { public void run() { final List<Arquivo.Doc> l = Arquivo.lista(Lixeira.this, true); if (!l.isEmpty()) confirmar(l.size() == 1 ? "Apagar 1 documento para sempre?" : "Apagar " + l.size() + " documentos para sempre?", l); } })); r.addView(topo);
    r.addView(medio("Lixeira", 22, cor(R.color.texto)), lp(-1, -2, 0, 0, 8, 0, 4)); info = texto("", 13, cor(R.color.texto2)); r.addView(info, lp(-1, -2, 0, 0, 0, 0, 16)); ScrollView q = new ScrollView(this); lista = coluna(); q.addView(lista); r.addView(q, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(r); atualizar();
  }
  private void atualizar() {
    lista.removeAllViews(); List<Arquivo.Doc> l = Arquivo.lista(this, true); info.setText(l.isEmpty() ? "A lixeira está vazia" : "Apagados para sempre após 30 dias");
    for (final Arquivo.Doc d : l) { LinearLayout i = linha(); LinearLayout t = coluna(); t.addView(texto(d.titulo, 15, cor(R.color.texto))); long f = Math.max(1, 30 - (System.currentTimeMillis() - d.lixo) / 86400000L); t.addView(texto(f == 1 ? "Falta 1 dia" : "Faltam " + f + " dias", 12, cor(R.color.texto2)), lp(-2, -2, 0, 0, 4, 0, 0)); i.addView(t, lp(0, -2, 1, 0, 12, 8, 12));
      i.addView(acao("Restaurar", cor(R.color.acento), new Runnable() { public void run() { Arquivo.lixeira(Lixeira.this, d.id, false); atualizar(); } })); i.addView(acao("Apagar", cor(R.color.perigo), new Runnable() { public void run() { confirmar("Apagar \"" + d.titulo + "\" para sempre?", Collections.singletonList(d)); } })); lista.addView(i); }
  }
  private void confirmar(String t, final List<Arquivo.Doc> l) { new AlertDialog.Builder(this).setMessage(t).setNegativeButton("Cancelar", null).setPositiveButton("Apagar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int i) { for (Arquivo.Doc d : l) Arquivo.apagar(Lixeira.this, d.id); atualizar(); } }).show(); }
}
