package com.cleitin.ai;

import android.content.Context;
import android.content.SharedPreferences;

/** Configurações salvas no próprio celular (SharedPreferences). */
public class Config {
    public static final String CEREBRO_NENHUM = "nenhum";
    public static final String CEREBRO_CLAUDE = "claude";
    public static final String CEREBRO_OLLAMA = "ollama";
    public static final String CEREBRO_GEMINI = "gemini";

    public static final String MODELO_CLAUDE_PADRAO = "claude-haiku-5-5";
    public static final String MODELO_OLLAMA_PADRAO = "qwen2.5:3b";
    /** Modelo esperto: usado no modo agente. */
    public static final String MODELO_GEMINI_PADRAO = "gemini-flash-latest";
    /** Modelo rápido: usado para entender frases (uma chamada curta). */
    public static final String MODELO_GEMINI_RAPIDO_PADRAO = "gemini-flash-lite-latest";

    private final SharedPreferences prefs;

    public Config(Context ctx) {
        prefs = ctx.getSharedPreferences("cleitin", Context.MODE_PRIVATE);
    }

    public String cerebro() { return prefs.getString("cerebro", CEREBRO_NENHUM); }
    public String chaveClaude() { return prefs.getString("chave_claude", "").trim(); }
    public String modeloClaude() { return vazioOu(prefs.getString("modelo_claude", ""), MODELO_CLAUDE_PADRAO); }
    public String urlOllama() { return prefs.getString("url_ollama", "").trim(); }
    public String modeloOllama() { return vazioOu(prefs.getString("modelo_ollama", ""), MODELO_OLLAMA_PADRAO); }
    public String chaveGemini() { return prefs.getString("chave_gemini", "").trim(); }
    public String modeloGemini() { return vazioOu(prefs.getString("modelo_gemini", ""), MODELO_GEMINI_PADRAO); }

    public String modeloGeminiRapido() {
        return vazioOu(prefs.getString("modelo_gemini_rapido", ""), MODELO_GEMINI_RAPIDO_PADRAO);
    }

    public void salvarGemini(String chave, String modelo, String modeloRapido) {
        prefs.edit().putString("chave_gemini", chave.trim()).putString("modelo_gemini", modelo.trim())
                .putString("modelo_gemini_rapido", modeloRapido.trim()).apply();
    }

    /** Cérebro para entender frases: o mais rápido disponível (no Gemini, o Flash-Lite). */
    public Cerebro criarCerebroRapido() {
        if (CEREBRO_GEMINI.equals(cerebro()) && !chaveGemini().isEmpty()) {
            return new CerebroGemini(chaveGemini(), modeloGeminiRapido());
        }
        return criarCerebro();
    }

    public boolean falar() { return prefs.getBoolean("falar", true); }
    public int maxPassos() { return prefs.getInt("max_passos", 15); }
    public boolean bolha() { return prefs.getBoolean("bolha", true); }

    /** Palavra de ativação ("Cleitin"): serviço que fica ouvindo o nome, com a tela ligada. */
    public boolean vigia() { return prefs.getBoolean("vigia", false); }
    public void vigia(boolean ligado) { prefs.edit().putBoolean("vigia", ligado).apply(); }

    public static final String PALAVRAS_PADRAO = "cleitin, cleiton, cleitinho, clayton, cleyton, kleiton, claiton, clinton";
    public String palavrasAtivacao() {
        String v = prefs.getString("palavras", "");
        return v == null || v.trim().isEmpty() ? PALAVRAS_PADRAO : v;
    }
    public void palavrasAtivacao(String v) { prefs.edit().putString("palavras", v.trim()).apply(); }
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
        if (CEREBRO_GEMINI.equals(c) && !chaveGemini().isEmpty()) {
            return new CerebroGemini(chaveGemini(), modeloGemini());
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
