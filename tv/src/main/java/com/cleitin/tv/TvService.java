package com.cleitin.tv;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Acessibilidade da TV: voltar, início, desligar a tela e "clica em X". Só age quando o Cleitin pede. */
public class TvService extends AccessibilityService {
    private static TvService instancia;

    static TvService get() { return instancia; }

    @Override protected void onServiceConnected() { instancia = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { instancia = null; super.onDestroy(); }

    boolean voltar() { return performGlobalAction(GLOBAL_ACTION_BACK); }
    boolean inicio() { return performGlobalAction(GLOBAL_ACTION_HOME); }
    boolean desligarTela() {
        return android.os.Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** Toca no item da tela cujo texto (ou descrição) mais parece com `nome`. */
    boolean clicar(String nome) {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz == null) return false;
        String alvo = Comandos.normalizar(nome);
        AccessibilityNodeInfo[] melhor = {null};
        int[] nota = {0};
        procurar(raiz, alvo, melhor, nota, 0);
        if (melhor[0] == null) return false;
        AccessibilityNodeInfo n = melhor[0];
        while (n != null && !n.isClickable() && !n.isFocusable()) n = n.getParent();
        if (n == null) return false;
        if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        // na TV muitos itens só "recebem foco": foca e confirma
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private void procurar(AccessibilityNodeInfo n, String alvo, AccessibilityNodeInfo[] melhor, int[] nota, int prof) {
        if (n == null || prof > 40) return;
        for (CharSequence cs : new CharSequence[]{n.getText(), n.getContentDescription()}) {
            if (cs == null || !n.isVisibleToUser()) continue;
            String t = Comandos.normalizar(cs.toString());
            int v = t.equals(alvo) ? 3 : t.startsWith(alvo) ? 2 : t.contains(alvo) ? 1 : 0;
            if (v > nota[0]) { nota[0] = v; melhor[0] = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) procurar(n.getChild(i), alvo, melhor, nota, prof + 1);
    }

    /** Rola a maior lista da tela. */
    boolean rolar(boolean paraBaixo) {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        AccessibilityNodeInfo lista = raiz == null ? null : maiorRolavel(raiz, null, 0);
        return lista != null && lista.performAction(paraBaixo ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    private AccessibilityNodeInfo maiorRolavel(AccessibilityNodeInfo n, AccessibilityNodeInfo melhor, int prof) {
        if (n == null || prof > 40) return melhor;
        if (n.isScrollable() && n.isVisibleToUser()) {
            if (melhor == null || area(n) > area(melhor)) melhor = n;
        }
        for (int i = 0; i < n.getChildCount(); i++) melhor = maiorRolavel(n.getChild(i), melhor, prof + 1);
        return melhor;
    }

    private static int area(AccessibilityNodeInfo n) {
        android.graphics.Rect r = new android.graphics.Rect();
        n.getBoundsInScreen(r);
        return r.width() * r.height();
    }
}
