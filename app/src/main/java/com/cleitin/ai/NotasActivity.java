package com.cleitin.ai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Lista das notas e ideias ditadas. Tocar numa nota permite apagar; dá para compartilhar tudo. */
public class NotasActivity extends Activity {

    private LinearLayout lista;
    private Notas notas;

    @Override
    protected void onCreate(Bundle salvo) {
        super.onCreate(salvo);
        notas = new Notas(this);
        int pad = dp(16);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.parseColor("#111413"));
        raiz.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText("Notas e ideias");
        titulo.setTextSize(22);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(Color.parseColor("#9FE1CB"));
        raiz.addView(titulo);

        TextView dica = new TextView(this);
        dica.setText("Diga \"anota comprar pão\" ou \"ideia: app de ônibus\", de qualquer app pela bolinha. Toque numa nota para apagar.");
        dica.setTextColor(Color.parseColor("#9A9A9A"));
        dica.setTextSize(13);
        dica.setPadding(0, dp(4), 0, dp(8));
        raiz.addView(dica);

        Button compartilhar = new Button(this);
        compartilhar.setText("Compartilhar tudo");
        compartilhar.setAllCaps(false);
        compartilhar.setOnClickListener(v -> {
            String texto = notas.comoTexto();
            if (texto.isEmpty()) return;
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
            startActivity(Intent.createChooser(i, "Compartilhar notas"));
        });
        raiz.addView(compartilhar);

        ScrollView rolagem = new ScrollView(this);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        rolagem.addView(lista);
        raiz.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1));

        Telas.respeitarBarras(raiz, pad);
        setContentView(raiz);
    }

    @Override
    protected void onResume() {
        super.onResume();
        preencher();
    }

    private void preencher() {
        lista.removeAllViews();
        List<Notas.Item> itens = notas.todas();
        if (itens.isEmpty()) {
            TextView vazio = new TextView(this);
            vazio.setText("Nenhuma nota ainda.");
            vazio.setTextColor(Color.parseColor("#9A9A9A"));
            vazio.setPadding(0, dp(16), 0, 0);
            lista.addView(vazio);
            return;
        }
        for (int i = itens.size() - 1; i >= 0; i--) {
            Notas.Item it = itens.get(i);
            final int indice = i;
            TextView tv = new TextView(this);
            tv.setText((it.tipo.equals(Notas.IDEIA) ? "💡 " : "📝 ") + it.texto + "\n" + it.dataCurta());
            tv.setTextColor(Color.parseColor("#E1F5EE"));
            tv.setTextSize(16);
            tv.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable fundo = new GradientDrawable();
            fundo.setColor(Color.parseColor("#232826"));
            fundo.setCornerRadius(dp(12));
            tv.setBackground(fundo);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            tv.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage("Apagar esta " + (it.tipo.equals(Notas.IDEIA) ? "ideia" : "nota") + "?\n\n" + it.texto)
                    .setPositiveButton("Apagar", (d, w) -> { notas.apagar(indice); preencher(); })
                    .setNegativeButton("Cancelar", null)
                    .show());
            lista.addView(tv, lp);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
