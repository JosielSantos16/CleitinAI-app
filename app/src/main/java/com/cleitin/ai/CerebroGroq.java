package com.cleitin.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** Cérebro gratuito e rápido: Groq (API compatível com a da OpenAI), na cota grátis, sem cartão. */
public class CerebroGroq extends Cerebro {
    private static final String URL = "https://api.groq.com/openai/v1/chat/completions";

    private final String chave;
    private final String modelo;
    private static volatile boolean aceitaEsforco = true; // "reasoning_effort": "low" (pensar pouco)

    public CerebroGroq(String chave, String modelo) {
        this.chave = chave;
        this.modelo = modelo;
    }

    @Override
    public String nome() { return "Groq grátis (" + modelo + ")"; }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        Map<String, String> cab = new HashMap<>();
        cab.put("Authorization", "Bearer " + chave);
        String resposta;
        try {
            resposta = postJson(URL, corpo(sistema, mensagem, aceitaEsforco).toString(), cab, 60000);
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (aceitaEsforco && m.contains("HTTP 400") && m.contains("reasoning")) {
                aceitaEsforco = false;
                resposta = postJson(URL, corpo(sistema, mensagem, false).toString(), cab, 60000);
            } else if (m.contains("HTTP 429")) {
                throw new Exception("o Groq recebeu pedidos demais agora [pausa=60]");
            } else if (m.contains("HTTP 401") || m.contains("HTTP 403")) {
                throw new Exception("a chave do Groq foi recusada; confira nas Configurações");
            } else {
                throw e;
            }
        }
        JSONObject json = new JSONObject(resposta);
        chamadas++;
        JSONObject uso = json.optJSONObject("usage");
        if (uso != null) {
            tokensEntrada += uso.optInt("prompt_tokens", 0);
            tokensSaida += uso.optInt("completion_tokens", 0);
        }
        JSONArray escolhas = json.optJSONArray("choices");
        if (escolhas == null || escolhas.length() == 0) throw new Exception("o Groq não respondeu");
        JSONObject msg = escolhas.getJSONObject(0).optJSONObject("message");
        return msg == null ? "" : msg.optString("content", "");
    }

    private JSONObject corpo(String sistema, String mensagem, boolean esforcoBaixo) throws Exception {
        JSONObject c = new JSONObject();
        c.put("model", modelo);
        c.put("temperature", 0.1);
        c.put("max_tokens", 1024);
        if (esforcoBaixo) c.put("reasoning_effort", "low");
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", sistema));
        msgs.put(new JSONObject().put("role", "user").put("content", mensagem));
        c.put("messages", msgs);
        return c;
    }

    @Override
    protected String custoEstimado() { return "custo: grátis (cota gratuita do Groq)"; }
}
