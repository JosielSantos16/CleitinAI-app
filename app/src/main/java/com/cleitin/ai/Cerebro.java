package com.cleitin.ai;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Quem decide a próxima ação no modo agente (Claude na nuvem ou Ollama no PC). */
public abstract class Cerebro {
    protected int tokensEntrada = 0;
    protected int tokensSaida = 0;
    protected int chamadas = 0;

    /** Recebe as instruções de sistema e a mensagem do passo; devolve o texto (JSON) do modelo. */
    public abstract String perguntar(String sistema, String mensagem) throws Exception;

    public abstract String nome();

    public void zerarContagem() {
        tokensEntrada = 0;
        tokensSaida = 0;
        chamadas = 0;
    }

    /** Ex.: "6 chamadas, 21.480 tokens de entrada + 1.310 de saída · custo estimado: US$ 0,0028" */
    public String resumoUso() {
        if (chamadas == 0) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(chamadas).append(chamadas == 1 ? " chamada, " : " chamadas, ")
          .append(String.format(java.util.Locale.ROOT, "%,d", tokensEntrada).replace(',', '.'))
          .append(" tokens de entrada + ")
          .append(String.format(java.util.Locale.ROOT, "%,d", tokensSaida).replace(',', '.'))
          .append(" de saída");
        String custo = custoEstimado();
        if (custo != null) sb.append(" · ").append(custo);
        return sb.toString();
    }

    protected String custoEstimado() { return null; }

    // ------------------------------------------------------------------ HTTP
    protected static String postJson(String url, String corpo, Map<String, String> cabecalhos, int timeoutMs)
            throws Exception {
        return postJson(url, corpo, cabecalhos, timeoutMs, 15000);
    }

    /** @param conectarMs quanto esperar para conectar (curto para servidores da rede de casa, que podem estar desligados) */
    protected static String postJson(String url, String corpo, Map<String, String> cabecalhos, int timeoutMs, int conectarMs)
            throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(conectarMs);
        con.setReadTimeout(timeoutMs);
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (cabecalhos != null) {
            for (Map.Entry<String, String> e : cabecalhos.entrySet()) {
                con.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        try (OutputStream os = con.getOutputStream()) {
            os.write(corpo.getBytes(StandardCharsets.UTF_8));
        }
        int status = con.getResponseCode();
        InputStream is = status >= 400 ? con.getErrorStream() : con.getInputStream();
        String resposta = lerTudo(is);
        con.disconnect();
        if (status >= 400) {
            throw new Exception("HTTP " + status + ": " + encurtar(resposta, status == 429 ? 3000 : 300));
        }
        return resposta;
    }

    private static String lerTudo(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = is.read(b)) != -1) buf.write(b, 0, n);
        is.close();
        return buf.toString("UTF-8");
    }

    /** "[pausa=60]" dentro de uma mensagem de erro: por quantos segundos deixar o cérebro de lado. */
    static long pausaSugerida(String msg) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[pausa=(\\d+)\\]").matcher(String.valueOf(msg));
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }

    /** Tira as marcas internas ("[pausa=60]") antes de mostrar o erro para a pessoa. */
    static String semMarcas(String msg) {
        return String.valueOf(msg).replaceAll("\\s*\\[pausa=\\d+\\]", "");
    }

    static String encurtar(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
