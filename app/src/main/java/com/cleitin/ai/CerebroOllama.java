package com.cleitin.ai;

import org.json.JSONArray;
import org.json.JSONObject;

/** Cérebro gratuito: Ollama rodando no notebook, acessado pelo Wi-Fi (mesma rede). */
public class CerebroOllama extends Cerebro {
    private final String url;
    private final String modelo;

    public CerebroOllama(String url, String modelo) {
        String u = url.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://" + u;
        if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (!u.matches(".*:\\d+$")) u = u + ":11434";
        this.url = u;
        this.modelo = modelo;
    }

    @Override
    public String nome() { return "Ollama (" + modelo + ")"; }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        JSONObject corpo = new JSONObject();
        corpo.put("model", modelo);
        corpo.put("stream", false);
        corpo.put("format", "json");
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", sistema));
        msgs.put(new JSONObject().put("role", "user").put("content", mensagem));
        corpo.put("messages", msgs);
        corpo.put("options", new JSONObject().put("temperature", 0.1));

        String resposta = postJson(url + "/api/chat", corpo.toString(), null, 180000);
        JSONObject json = new JSONObject(resposta);
        chamadas++;
        tokensEntrada += json.optInt("prompt_eval_count", 0);
        tokensSaida += json.optInt("eval_count", 0);
        JSONObject msg = json.optJSONObject("message");
        return msg == null ? "" : msg.optString("content", "");
    }

    @Override
    protected String custoEstimado() { return "custo: grátis"; }
}
