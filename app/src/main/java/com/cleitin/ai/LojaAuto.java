package com.cleitin.ai;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.function.Predicate;

/**
 * "Baixa o app X": abre a busca da Play Store, entra no app com o nome pedido (pulando anúncios) e toca em
 * "Instalar". Chame fora da thread principal.
 */
final class LojaAuto {
    private LojaAuto() { }

    static final String LOJA = "com.android.vending";
    private static final long POLL = 150;

    static String instalar(Context ctx, String nome) {
        CleitinService s = CleitinService.get();
        if (s == null) return "Para instalar preciso da acessibilidade ativa.";
        Intent busca = new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(nome) + "&c=apps"))
                .setPackage(LOJA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(busca);
        } catch (Exception e) {
            return "Não consegui abrir a Play Store.";
        }
        List<String> pedidas = Livros.palavras(nome);
        Predicate<String> ehOApp = t -> Livros.nota(pedidas, t) >= 0.99 && !t.contains("patrocinado") && !t.contains("anuncio");

        // 1) o resultado com o nome do app (às vezes a busca já abre direto a página do app)
        AccessibilityNodeInfo resultado = null, botao = null;
        long fim = SystemClock.uptimeMillis() + 8000;
        while (SystemClock.uptimeMillis() < fim) {
            botao = botaoDaPagina(s);
            if (botao != null) break;
            resultado = s.acharNoQue(n -> !n.isEditable(), ehOApp);
            if (resultado != null) break;
            SystemClock.sleep(POLL);
        }
        if (botao == null && resultado == null) return "Não achei \"" + nome + "\" na Play Store.";
        if (botao == null) {
            s.clicar(resultado);
            fim = SystemClock.uptimeMillis() + 6000;
            while (botao == null && SystemClock.uptimeMillis() < fim) {
                botao = botaoDaPagina(s);
                if (botao == null) SystemClock.sleep(POLL);
            }
        }
        if (botao == null) return "Abri \"" + nome + "\" na Play Store, mas não achei o botão de instalar.";
        String t = rotulo(botao);
        if (t.startsWith("abrir") || t.startsWith("open") || t.startsWith("desinstalar") || t.startsWith("uninstall")) {
            return "\"" + nome + "\" já está instalado.";
        }
        if (t.startsWith("atualizar") || t.startsWith("update")) {
            s.clicar(botao);
            return "\"" + nome + "\" já estava instalado; mandei atualizar.";
        }
        s.clicar(botao);
        return "Instalando \"" + nome + "\". A Play Store avisa quando terminar.";
    }

    /** O botão principal da página do app: Instalar / Abrir / Atualizar / Desinstalar. */
    private static AccessibilityNodeInfo botaoDaPagina(CleitinService s) {
        // na lista de resultados (que tem a caixa de busca) os botões podem ser de anúncios: só vale na página do app
        AccessibilityNodeInfo campo = s.campoDeTexto();
        if (campo != null && campo.isVisibleToUser()) return null;
        return s.acharNoQue(n -> !n.isEditable(), t -> t.equals("instalar") || t.equals("install") || t.equals("abrir")
                || t.equals("open") || t.equals("atualizar") || t.equals("update") || t.equals("desinstalar")
                || t.equals("uninstall") || t.startsWith("instalar no") || t.startsWith("install on"));
    }

    private static String rotulo(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        return t == null ? "" : Regras.normalizar(t.toString());
    }
}
