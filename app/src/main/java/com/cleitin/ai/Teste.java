package com.cleitin.ai;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Porta de teste pelo cabo USB (ADB). Só o ADB consegue usar: o receptor exige a permissão DUMP, que
 * apps comuns não têm. Assim o script ferramentas/testar_no_celular.py manda comandos como se você
 * tivesse falado com a bolinha e lê as respostas no logcat (etiqueta "CleitinTeste").
 *
 *   adb shell am broadcast -a com.cleitin.ai.TESTE --es texto "abre o youtube" -n com.cleitin.ai/.Teste
 *   adb shell am broadcast -a com.cleitin.ai.TELA -n com.cleitin.ai/.Teste
 */
public class Teste extends BroadcastReceiver {
    static final String ETIQUETA = "CleitinTeste";

    /** Registra uma resposta/aviso para o script de teste (não aparece para o usuário). */
    static void log(String tipo, String texto) {
        Log.i(ETIQUETA, tipo + ": " + String.valueOf(texto).replace('\n', ' '));
    }

    /** Toast que também vai para o registro de teste (resultado de tarefas demoradas: livro, Spotify, rolar). */
    static android.widget.Toast avisar(Context ctx, String texto, int duracao) {
        log("AVISO", texto);
        return android.widget.Toast.makeText(ctx, texto, duracao);
    }

    @Override
    public void onReceive(Context ctx, Intent i) {
        String acao = i.getAction();
        CleitinService s = CleitinService.get();
        if ("com.cleitin.ai.TELA".equals(acao)) {
            if (s == null) { log("TELA", "sem acessibilidade"); return; }
            CleitinService.Tela t = s.lerTela();
            log("TELA", "pacote=" + t.pacote);
            for (CleitinService.Elemento e : t.itens) log("ITEM", e.rotulo);
            for (String tx : t.textos) log("TEXTO", tx);
            log("TELA", "fim");
            return;
        }
        if ("com.cleitin.ai.TESTE".equals(acao)) {
            String texto = i.getStringExtra("texto");
            log("PEDIDO", texto);
            if (s == null) { log("ERRO", "acessibilidade desligada"); return; }
            s.comandoDeTeste(texto);
        }
    }
}
