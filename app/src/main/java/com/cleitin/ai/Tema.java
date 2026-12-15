package com.cleitin.ai;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** Cores e peças visuais do CleitinAI (as mesmas da logo: roxo-noite, dourado e creme). */
final class Tema {
    private Tema() { }

    static final int FUNDO = Color.parseColor("#0E0B21");
    static final int CARTAO = Color.parseColor("#1B1638");
    static final int CARTAO_2 = Color.parseColor("#262050");
    static final int BORDA = Color.parseColor("#332B63");
    static final int DOURADO = Color.parseColor("#F2A541");
    static final int DOURADO_ESCURO = Color.parseColor("#C98222");
    static final int CREME = Color.parseColor("#FFE3B3");
    static final int TEXTO = Color.parseColor("#F4F1FF");
    static final int TEXTO_2 = Color.parseColor("#A9A3C9");
    static final int VERMELHO = Color.parseColor("#E5484D");
    static final int VERDE = Color.parseColor("#3DD68C");
    static final int TINTA = Color.parseColor("#1A1300"); // texto em cima do dourado

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable arredondado(int cor, float raioPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raioPx);
        return g;
    }

    static GradientDrawable arredondado(int cor, float raioPx, int borda, int larguraBorda) {
        GradientDrawable g = arredondado(cor, raioPx);
        g.setStroke(larguraBorda, borda);
        return g;
    }

    /** Botão em forma de pílula, com o efeito de toque do Android. */
    static Button pilula(Context c, String texto, int fundo, int corTexto) {
        Button b = new Button(c);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(corTexto);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        b.setBackground(toque(arredondado(fundo, dp(c, 24)), dp(c, 24)));
        return b;
    }

    /** Deixa um botão comum com o visual do app (dourado = principal). */
    static void estilo(Button b, boolean principal) {
        Context c = b.getContext();
        b.setAllCaps(false);
        b.setTextColor(principal ? TINTA : TEXTO);
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        b.setBackground(toque(arredondado(principal ? DOURADO : CARTAO_2, dp(c, 24)), dp(c, 24)));
        android.view.ViewGroup.LayoutParams lp = b.getLayoutParams();
        if (lp instanceof android.view.ViewGroup.MarginLayoutParams) ((android.view.ViewGroup.MarginLayoutParams) lp).topMargin = dp(c, 8);
    }

    static android.widget.LinearLayout.LayoutParams margem(Context c) {
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 10);
        return lp;
    }

    /** Botão redondo só com um símbolo (🎤, ➤, ⚙). */
    static Button redondo(Context c, String simbolo, int fundo, int corTexto, int tamanhoDp) {
        Button b = new Button(c);
        b.setText(simbolo);
        b.setTextSize(18);
        b.setTextColor(corTexto);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fundo);
        b.setBackground(toque(g, dp(c, tamanhoDp) / 2f));
        return b;
    }

    /** Etiqueta pequena de estado ("Acessibilidade ✓"). */
    static TextView etiqueta(Context c, String texto, boolean ok) {
        TextView t = new TextView(c);
        t.setText(texto);
        t.setTextSize(12);
        t.setTextColor(ok ? CREME : TEXTO_2);
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        t.setBackground(arredondado(ok ? CARTAO_2 : Color.TRANSPARENT, dp(c, 12), BORDA, dp(c, 1)));
        return t;
    }

    private static RippleDrawable toque(GradientDrawable fundo, float raio) {
        GradientDrawable mascara = new GradientDrawable();
        mascara.setColor(Color.WHITE);
        mascara.setCornerRadius(raio);
        return new RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), fundo, mascara);
    }
}
