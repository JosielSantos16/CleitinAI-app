package com.cleitin.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Cérebro gratuito na nuvem: API do Gemini (Google AI Studio), na cota gratuita, sem cartão.
 * A cota gratuita tem limite de pedidos por dia, e o Google pode usar o conteúdo para melhorar os modelos.
 */
public class CerebroGemini extends Cerebro {
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String chave;
    private final String modelo;

    /** Como pedir "pense pouco" para cada modelo: 0 = thinkingLevel low, 1 = thinkingBudget 0, 2 = não pedir. */
    private static final java.util.Map<String, Integer> MODO_PENSAR = new java.util.concurrent.ConcurrentHashMap<>();

    public CerebroGemini(String chave, String modelo) {
        this.chave = chave;
        this.modelo = modelo;
    }

    @Override
    public String nome() { return "Gemini grátis (" + modelo + ")"; }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        JSONObject corpo = new JSONObject();
        corpo.put("systemInstruction", new JSONObject().put("parts",
                new JSONArray().put(new JSONObject().put("text", sistema))));
        corpo.put("contents", new JSONArray().put(new JSONObject()
                .put("role", "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", mensagem)))));
        Integer modoSalvo = MODO_PENSAR.get(modelo);
        int modo = modoSalvo == null ? 0 : modoSalvo;

        Map<String, String> cab = new HashMap<>();
        cab.put("x-goog-api-key", chave);
        String resposta = null;
        Exception ultimo = null;
        int esperasDeMinuto = 0;
        for (int tentativa = 0; tentativa < 5 && resposta == null; tentativa++) {
            JSONObject gc = new JSONObject()
                    .put("temperature", 0.1)
                    .put("maxOutputTokens", 2048)
                    .put("responseMimeType", "application/json");
            if (modo == 0) gc.put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));
            else if (modo == 1) gc.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
            corpo.put("generationConfig", gc);
            try {
                resposta = postJson(BASE + modelo + ":generateContent", corpo.toString(), cab, 60000);
                MODO_PENSAR.put(modelo, modo);
            } catch (Exception e) {
                ultimo = e;
                String m = String.valueOf(e.getMessage());
                // o modelo não aceita esse jeito de pedir "pense pouco": tenta o próximo
                if (m.contains("HTTP 400") && modo < 2 && (m.toLowerCase().contains("thinking")
                        || m.contains("Unknown name") || m.contains("INVALID_ARGUMENT"))) {
                    modo++;
                    continue;
                }
                if (m.contains("HTTP 429")) {
                    // limite POR MINUTO (o grátis aceita poucos pedidos por minuto): espera o tempo que o Google
                    // pediu e tenta de novo; limite POR DIA: desiste deste modelo
                    long espera = segundosParaTentar(m);
                    if (!porDia(m) && esperasDeMinuto < 2 && espera <= 35) {
                        esperasDeMinuto++;
                        Thread.sleep((espera > 0 ? espera + 1 : 15) * 1000L);
                        tentativa--;
                        continue;
                    }
                    break;
                }
                boolean sobrecarga = m.contains("HTTP 503") || m.contains("HTTP 500") || m.contains("HTTP 502");
                if (!sobrecarga) break;
                Thread.sleep(tentativa == 0 ? 2000 : 5000);
            }
        }
        if (resposta == null) {
            Exception e = ultimo == null ? new Exception("sem resposta") : ultimo;
            String m = String.valueOf(e.getMessage());
            if (m.contains("HTTP 503") || m.contains("HTTP 500") || m.contains("HTTP 502"))
                throw new Exception("o Gemini está sobrecarregado agora (pico de uso no Google). Tente de novo em alguns minutos");
            if (m.contains("HTTP 429")) {
                if (porDia(m)) throw new Exception("a cota grátis de hoje do Gemini (" + modelo + ") acabou [pausa=3600]");
                long seg = Math.max(60, segundosParaTentar(m));
                throw new Exception("o Gemini (" + modelo + ") recebeu pedidos demais neste minuto [pausa=" + seg + "]");
            }
            if (m.contains("HTTP 404")) throw new Exception("o modelo \"" + modelo + "\" não existe; confira o nome no AI Studio");
            if (m.contains("API_KEY") || m.contains("API key") || m.contains("HTTP 403"))
                throw new Exception("a chave do Gemini foi recusada; confira nas Configurações");
            throw e;
        }
        JSONObject json = new JSONObject(resposta);
        chamadas++;
        JSONObject uso = json.optJSONObject("usageMetadata");
        if (uso != null) {
            tokensEntrada += uso.optInt("promptTokenCount", 0);
            tokensSaida += uso.optInt("candidatesTokenCount", 0);
        }
        JSONArray candidatos = json.optJSONArray("candidates");
        if (candidatos == null || candidatos.length() == 0) throw new Exception("o Gemini não respondeu");
        JSONObject conteudo = candidatos.getJSONObject(0).optJSONObject("content");
        StringBuilder texto = new StringBuilder();
        if (conteudo != null && conteudo.optJSONArray("parts") != null) {
            JSONArray partes = conteudo.getJSONArray("parts");
            for (int i = 0; i < partes.length(); i++) {
                JSONObject p = partes.getJSONObject(i);
                if (!p.optBoolean("thought", false)) texto.append(p.optString("text", ""));
            }
        }
        return texto.toString();
    }

    /** O Google diz quanto esperar: "retryDelay": "34s". */
    static long segundosParaTentar(String erro) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("retryDelay\\\"?\\s*:\\s*\\\"(\\d+)").matcher(erro);
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }

    /** O limite estourado é o do dia (e não o do minuto)? */
    static boolean porDia(String erro) {
        return erro.contains("PerDay") || erro.contains("per day") || erro.contains("RequestsPerDay");
    }

    @Override
    protected String custoEstimado() { return "custo: grátis (cota gratuita do Gemini)"; }
}
