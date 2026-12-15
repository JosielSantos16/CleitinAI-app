package com.cleitin.ai;

import android.content.Context;
import android.content.SharedPreferences;

/** Configurações salvas no próprio celular (SharedPreferences). */
public class Config {
    public static final String CEREBRO_NENHUM = "nenhum";
    public static final String CEREBRO_CLAUDE = "claude";
    public static final String CEREBRO_OLLAMA = "ollama";

    public static final String MODELO_CLAUDE_PADRAO = "claude-haiku-5-5";
    public static final String MODELO_OLLAMA_PADRAO = "qwen2.5:3b";

    private final SharedPreferences prefs;

    public Config(Context ctx) {
        prefs = ctx.getSharedPreferences("cleitin", Context.MODE_PRIVATE);
    }

    public String cerebro() { return prefs.getString("cerebro", CEREBRO_NENHUM); }
    public String chaveClaude() { return prefs.getString("chave_claude", "").trim(); }
    public String modeloClaude() { return vazioOu(prefs.getString("modelo_claude", ""), MODELO_CLAUDE_PADRAO); }
    public String urlOllama() { return prefs.getString("url_ollama", "").trim(); }
    public String modeloOllama() { return vazioOu(prefs.getString("modelo_ollama", ""), MODELO_OLLAMA_PADRAO); }
    public boolean falar() { return prefs.getBoolean("falar", true); }
    public int maxPassos() { return prefs.getInt("max_passos", 15); }
    public boolean bolha() { return prefs.getBoolean("bolha", true); }
    /** Modo conversa: depois de responder, a bolinha volta a ouvir sozinha. */
    public boolean conversa() { return prefs.getBoolean("conversa", true); }
    public void conversa(boolean ligado) { prefs.edit().putBoolean("conversa", ligado).apply(); }
    public void bolha(boolean ligada) { prefs.edit().putBoolean("bolha", ligada).apply(); }

    public void salvar(String cerebro, String chave, String modeloClaude, String url, String modeloOllama,
                       boolean falar, int maxPassos) {
        prefs.edit()
                .putString("cerebro", cerebro)
                .putString("chave_claude", chave.trim())
                .putString("modelo_claude", modeloClaude.trim())
                .putString("url_ollama", url.trim())
                .putString("modelo_ollama", modeloOllama.trim())
                .putBoolean("falar", falar)
                .putInt("max_passos", maxPassos)
                .apply();
    }

    /** Devolve o cérebro configurado, ou null se o modo agente está desligado / incompleto. */
    public Cerebro criarCerebro() {
        String c = cerebro();
        if (CEREBRO_CLAUDE.equals(c) && !chaveClaude().isEmpty()) {
            return new CerebroClaude(chaveClaude(), modeloClaude());
        }
        if (CEREBRO_OLLAMA.equals(c) && !urlOllama().isEmpty()) {
            return new CerebroOllama(urlOllama(), modeloOllama());
        }
        return null;
    }

    private static String vazioOu(String valor, String padrao) {
        return valor == null || valor.trim().isEmpty() ? padrao : valor.trim();
    }
}
