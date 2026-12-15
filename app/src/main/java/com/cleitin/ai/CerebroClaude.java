package com.cleitin.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Cérebro na nuvem: API de Mensagens da Anthropic. Cada passo do agente é uma chamada paga. */
public class CerebroClaude extends Cerebro {
    private static final String URL = "https://api.anthropic.com/v1/messages";

    private final String chave;
    private final String modelo;

    public CerebroClaude(String chave, String modelo) {
        this.chave = chave;
        this.modelo = modelo;
    }

    @Override
    public String nome() { return "Claude (" + modelo + ")"; }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        JSONObject corpo = new JSONObject();
        corpo.put("model", modelo);
        corpo.put("max_tokens", 600);
        corpo.put("system", sistema);
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "user").put("content", mensagem));
        corpo.put("messages", msgs);

        Map<String, String> cab = new HashMap<>();
        cab.put("x-api-key", chave);
        cab.put("anthropic-version", "2023-06-01");

        String resposta = postJson(URL, corpo.toString(), cab, 60000);
        JSONObject json = new JSONObject(resposta);
        chamadas++;
        JSONObject uso = json.optJSONObject("usage");
        if (uso != null) {
            tokensEntrada += uso.optInt("input_tokens", 0);
            tokensSaida += uso.optInt("output_tokens", 0);
        }
        if ("refusal".equals(json.optString("stop_reason"))) {
            throw new Exception("o Claude recusou este pedido");
        }
        JSONArray conteudo = json.optJSONArray("content");
        StringBuilder texto = new StringBuilder();
        if (conteudo != null) {
            for (int i = 0; i < conteudo.length(); i++) {
                JSONObject bloco = conteudo.getJSONObject(i);
                if ("text".equals(bloco.optString("type"))) texto.append(bloco.optString("text"));
            }
        }
        return texto.toString();
    }

    /** Preços por milhão de tokens (entrada, saída). Confira os valores oficiais no console da Anthropic. */
    @Override
    protected String custoEstimado() {
        double entrada, saida;
        if (modelo.startsWith("claude-haiku-5-5")) {
            entrada = 0.10; saida = 0.50;
        } else if (modelo.startsWith("claude-sonnet-5-5")) {
            entrada = 2.0; saida = 10.0;
        } else if (modelo.startsWith("claude-opus-5-5")) {
            entrada = 4.0; saida = 20.0;
        } else {
            return null;
        }
        double us = tokensEntrada / 1e6 * entrada + tokensSaida / 1e6 * saida;
        return String.format(Locale.ROOT, "custo estimado: US$ %.4f", us).replace('.', ',');
    }
}
