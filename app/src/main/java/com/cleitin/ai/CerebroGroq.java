package com.cleitin.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** Cérebro gratuito e rápido: Groq (API compatível com a da OpenAI), na cota grátis, sem cartão. */
public class CerebroGroq extends Cerebro {
    private static final String URL_GROQ = "https://api.groq.com/openai/v1/chat/completions";

    private final String url, chave, modelo, rotulo;
    private final boolean servidorDeCasa;
    private boolean aceitaEsforco; // "reasoning_effort": "low" (pensar pouco), só no Groq

    public CerebroGroq(String chave, String modelo) {
        this(URL_GROQ, chave, modelo, "Groq grátis", false, true);
    }

    /** Mistral, plano grátis "Experiment" (também compatível com a OpenAI). */
    static CerebroGroq mistral(String chave, String modelo) {
        return new CerebroGroq("https://api.mistral.ai/v1/chat/completions", chave, modelo, "Mistral grátis", false, false);
    }

    /** Qualquer servidor compatível com a OpenAI (ex.: FreeLLMAPI rodando no notebook). */
    public CerebroGroq(String url, String chave, String modelo, String rotulo, boolean servidorDeCasa) {
        this(url, chave, modelo, rotulo, servidorDeCasa, !servidorDeCasa);
    }

    public CerebroGroq(String url, String chave, String modelo, String rotulo, boolean servidorDeCasa, boolean esforco) {
        this.url = url;
        this.chave = chave;
        this.modelo = modelo;
        this.rotulo = rotulo;
        this.servidorDeCasa = servidorDeCasa;
        this.aceitaEsforco = esforco;
    }

    /** "192.168.0.10" -> "http://192.168.0.10:3001/v1/chat/completions" */
    static String endereco(String digitado) {
        String u = digitado.trim().replaceAll("/+$", "");
        if (!u.matches("(?i)^https?://.*")) u = "http://" + u;
        if (!u.matches("(?i)^https?://[^/]+:\\d+.*") && !u.matches("(?i)^https://.*")) {
            int barra = u.indexOf('/', u.indexOf("//") + 2);
            u = barra < 0 ? u + ":3001" : u.substring(0, barra) + ":3001" + u.substring(barra);
        }
        if (u.endsWith("/chat/completions")) return u;
        if (!u.endsWith("/v1")) u = u + "/v1";
        return u + "/chat/completions";
    }

    @Override
    public String nome() { return rotulo + " (" + modelo + ")"; }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        Map<String, String> cab = new HashMap<>();
        cab.put("Authorization", "Bearer " + chave);
        String resposta;
        try {
            resposta = postJson(url, corpo(sistema, mensagem, aceitaEsforco).toString(), cab,
                    servidorDeCasa ? 90000 : 60000, servidorDeCasa ? 2500 : 15000);
        } catch (java.net.ConnectException | java.net.SocketTimeoutException | java.net.NoRouteToHostException
                 | java.net.UnknownHostException semRede) {
            if (servidorDeCasa) throw new Exception("não achei o " + rotulo + " (o notebook está ligado e no mesmo Wi-Fi?) [pausa=120]");
            throw semRede;
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (aceitaEsforco && m.contains("HTTP 400") && m.contains("reasoning")) {
                aceitaEsforco = false;
                resposta = postJson(url, corpo(sistema, mensagem, false).toString(), cab, 60000);
            } else if (m.contains("HTTP 429")) {
                throw new Exception("o " + rotulo + " recebeu pedidos demais agora [pausa=60]");
            } else if (m.contains("HTTP 401") || m.contains("HTTP 403")) {
                throw new Exception("a chave do " + rotulo + " foi recusada; confira nas Configurações");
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
        if (escolhas == null || escolhas.length() == 0) throw new Exception("o " + rotulo + " não respondeu");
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
    protected String custoEstimado() { return "custo: grátis (" + rotulo + ")"; }
}
