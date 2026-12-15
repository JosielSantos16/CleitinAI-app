package com.cleitin.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vários cérebros grátis em fila: tenta o primeiro; se a cota acabou, estiver sobrecarregado
 * ou sem rede, passa para o próximo. Um cérebro com a cota esgotada fica de lado por 15 minutos.
 */
public class CerebroFila extends Cerebro {

    /** nome do cérebro -> até quando ele fica de lado (cota esgotada) */
    private static final Map<String, Long> DE_LADO = new ConcurrentHashMap<>();
    private static final long PAUSA_COTA_MS = 15 * 60 * 1000L;

    private final List<Cerebro> fila;
    private String ultimoQueRespondeu = "";

    public CerebroFila(List<Cerebro> fila) {
        this.fila = new ArrayList<>(fila);
    }

    public boolean vazia() { return fila.isEmpty(); }

    @Override
    public String nome() {
        if (fila.size() == 1) return fila.get(0).nome();
        StringBuilder sb = new StringBuilder("Automático: ");
        for (int i = 0; i < fila.size(); i++) {
            if (i > 0) sb.append(" → ");
            sb.append(fila.get(i).nome().replaceAll(" \\(.*\\)$", "").replace(" grátis", ""));
        }
        return sb.toString();
    }

    @Override
    public String perguntar(String sistema, String mensagem) throws Exception {
        Exception ultimo = null;
        long agora = System.currentTimeMillis();
        // primeiro os que não estão de lado; se todos estiverem, tenta assim mesmo
        for (int rodada = 0; rodada < 2; rodada++) {
            for (Cerebro c : fila) {
                Long ate = DE_LADO.get(c.nome());
                boolean deLado = ate != null && ate > agora;
                if (rodada == 0 && deLado) continue;
                if (rodada == 1 && !deLado) continue;
                try {
                    String r = c.perguntar(sistema, mensagem);
                    DE_LADO.remove(c.nome());
                    ultimoQueRespondeu = c.nome();
                    return r;
                } catch (Exception e) {
                    ultimo = e;
                    String m = String.valueOf(e.getMessage()).toLowerCase();
                    long pausa = pausaSugerida(e.getMessage());
                    if (pausa > 0) DE_LADO.put(c.nome(), agora + pausa * 1000L);
                    else if (m.contains("cota") || m.contains("429")) DE_LADO.put(c.nome(), agora + PAUSA_COTA_MS);
                    // qualquer erro: tenta o próximo da fila
                }
            }
        }
        boolean temGroq = false;
        for (Cerebro c : fila) if (c.nome().contains("Groq")) temGroq = true;
        String motivo = ultimo == null ? "" : semMarcas(ultimo.getMessage());
        boolean cota = motivo.contains("cota") || motivo.contains("demais");
        throw new Exception((cota
                ? "a IA grátis está no limite agora (" + motivo + "). Os comandos rápidos continuam funcionando."
                : "nenhuma IA grátis respondeu agora (" + motivo + ").")
                + (temGroq ? " Tente de novo daqui a pouco."
                : " Dica: coloque também a chave grátis do Groq nas Configurações, para ter mais cota."));
    }

    @Override
    public void zerarContagem() {
        for (Cerebro c : fila) c.zerarContagem();
    }

    @Override
    public String resumoUso() {
        int ch = 0, ent = 0, sai = 0;
        for (Cerebro c : fila) {
            ch += c.chamadas;
            ent += c.tokensEntrada;
            sai += c.tokensSaida;
        }
        if (ch == 0) return "";
        return ch + (ch == 1 ? " chamada" : " chamadas") + " · custo: grátis"
                + (ultimoQueRespondeu.isEmpty() ? "" : " · respondeu: " + ultimoQueRespondeu);
    }
}
