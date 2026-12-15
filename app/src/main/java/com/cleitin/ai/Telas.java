package com.cleitin.ai;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Ajudas de layout comuns às telas do app. */
final class Telas {
    private Telas() { }

    /**
     * No Android 15+ o app é desenhado até a borda da tela. Aqui a tela ganha espaço
     * para a barra de status, a barra de navegação e o teclado, para nada ficar por baixo delas.
     */
    static void respeitarBarras(View raiz, int padding) {
        raiz.setOnApplyWindowInsetsListener((v, insets) -> {
            int esq, topo, dir, baixo;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
                esq = b.left; topo = b.top; dir = b.right; baixo = b.bottom;
            } else {
                esq = insets.getSystemWindowInsetLeft();
                topo = insets.getSystemWindowInsetTop();
                dir = insets.getSystemWindowInsetRight();
                baixo = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(padding + esq, padding + topo, padding + dir, padding + baixo);
            return insets;
        });
        raiz.requestApplyInsets();
    }
}
