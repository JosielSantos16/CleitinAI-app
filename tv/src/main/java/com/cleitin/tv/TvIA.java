package com.cleitin.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/**
 * O Claude na TV: quando a frase não é um comando conhecido, ele traduz para um comando que a TV sabe fazer
 * ("bota aquele desenho do cachorro azul" -> "procura Bluey no YouTube") ou responde uma pergunta curta.
 * A chave é a mesma do celular (salva só nesta TV).
 */
final class TvIA {
    private TvIA() { }

    static final String MODELO_PADRAO = "claude-haiku-5-5";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cleitin_tv", Context.MODE_PRIVATE); }
    static String chave(Context c) { return prefs(c).getString("chave_claude", "").trim(); }
    static String modelo(Context c) {
        String m = prefs(c).getString("modelo_claude", "").trim();
        return m.isEmpty() ? MODELO_PADRAO : m;
    }
    static void salvar(Context c, String chave, String modelo) {
        prefs(c).edit().putString("chave_claude", chave.trim()).putString("modelo_claude", modelo == null ? "" : modelo.trim()).apply();
    }

    private static final String SISTEMA = "Você é o Cleitin TV, assistente de voz de uma Android TV, em português do Brasil. "
            + "Trate o usuário por \"senhor\". A frase do usuário não foi entendida pelos comandos fixos. Responda SOMENTE um JSON "
            + "{\"comando\": \"...\" ou null, \"resposta\": \"...\"}.\n"
            + "Se ele quer que a TV faça algo, ponha em \"comando\" UMA frase no formato destes exemplos (são os únicos que a TV executa):\n"
            + "abre a netflix | abre o <nome do app> | procura <assunto> no youtube | procura <título> na netflix | "
            + "aumenta o volume <n> vezes | diminui o volume <n> vezes | volume <0 a 100> | mudo | tira do mudo | pausa | continua | "
            + "proximo episodio | anterior | avanca <n> segundos | volta <n> segundos | volta | tela inicial | "
            + "clica em <texto que aparece na tela> | desce | sobe | desliga a tv | abre as configuracoes\n"
            + "Ex.: \"bota aquele desenho do cachorro azul\" -> {\"comando\": \"procura bluey no youtube\", \"resposta\": \"Procurando Bluey.\"}\n"
            + "Ex.: \"tá muito alto isso\" -> {\"comando\": \"diminui o volume 3 vezes\", \"resposta\": \"Abaixei.\"}\n"
            + "Ex.: \"quem dirigiu titanic\" -> {\"comando\": null, \"resposta\": \"James Cameron, senhor.\"}\n"
            + "Se for uma pergunta, deixe \"comando\" null e responda em no máximo 2 frases curtas (vai ser falado em voz alta). "
            + "Se não der para fazer na TV, diga isso em \"resposta\".";

    /** {comando ou null, resposta}. Chame fora da thread principal. */
    static String[] pensar(Context c, String falado, String apps) throws Exception {
        CerebroClaude cerebro = new CerebroClaude(chave(c), modelo(c));
        String r = cerebro.perguntar(SISTEMA, "Apps instalados na TV: " + apps + "\nFrase do usuário: \"" + falado + "\"");
        int i = r.indexOf('{'), f = r.lastIndexOf('}');
        if (i < 0 || f <= i) return new String[]{null, r.trim()};
        JSONObject j = new JSONObject(r.substring(i, f + 1));
        String cmd = j.isNull("comando") ? null : j.optString("comando", "").trim();
        if (cmd != null && cmd.isEmpty()) cmd = null;
        return new String[]{cmd, j.optString("resposta", "").trim()};
    }
}
