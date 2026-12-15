package com.cleitin.ai;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Voz do Cleitin. Não dá para usar a voz do Jarvis do filme (é a voz de um ator, com direitos), então o
 * "modo Jarvis" usa a voz masculina em português que o celular tiver, um pouco mais grave e firme, e
 * respostas formais ("Pois não, senhor").
 */
final class Voz {
    private Voz() { }

    static final String AUTOMATICA = "";

    /** Aplica idioma, voz, tom e velocidade escolhidos nas Configurações. */
    static void aplicar(TextToSpeech tts, Config config) {
        tts.setLanguage(new Locale("pt", "BR"));
        Voice escolhida = null;
        String nome = config.voz();
        List<Voice> vozes = vozesPt(tts);
        if (!nome.isEmpty()) {
            for (Voice v : vozes) if (v.getName().equals(nome)) escolhida = v;
        }
        if (escolhida == null && config.jarvis()) escolhida = masculina(vozes);
        if (escolhida != null) {
            try { tts.setVoice(escolhida); } catch (Exception ignorado) { }
        }
        tts.setPitch(config.jarvis() ? 0.82f : 1.0f);
        tts.setSpeechRate(config.jarvis() ? 1.05f : 1.0f);
    }

    /** Vozes em português do Brasil instaladas no celular (as que funcionam sem internet primeiro). */
    static List<Voice> vozesPt(TextToSpeech tts) {
        List<Voice> lista = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) {
                Locale l = v.getLocale();
                if (l == null || !"pt".equals(l.getLanguage())) continue;
                if (!"BR".equalsIgnoreCase(l.getCountry()) && !l.getCountry().isEmpty()) continue;
                if (v.getFeatures() != null && v.getFeatures().contains("notInstalled")) continue;
                lista.add(v);
            }
        } catch (Exception ignorado) { }
        lista.sort((a, b) -> Boolean.compare(a.isNetworkConnectionRequired(), b.isNetworkConnectionRequired()));
        return lista;
    }

    /** Tenta achar uma voz masculina pelo nome (cada fabricante nomeia de um jeito). */
    static Voice masculina(List<Voice> vozes) {
        for (Voice v : vozes) if (eMasculina(v)) return v;
        return null;
    }

    static boolean eMasculina(Voice v) {
        String n = v.getName().toLowerCase(Locale.ROOT);
        if (n.contains("female")) return false;
        return n.contains("male") || n.contains("-ptd-") || n.contains("-ptc-") || n.contains("smtm")
                || n.matches(".*[-_]m\\d+.*");
    }

    /** Nome amigável para a lista ("Voz 3 · masculina · sem internet"). */
    static String rotulo(Voice v, int i) {
        StringBuilder sb = new StringBuilder("Voz ").append(i + 1);
        if (eMasculina(v)) sb.append(" · masculina");
        sb.append(v.isNetworkConnectionRequired() ? " · precisa de internet" : " · sem internet");
        sb.append("  (").append(v.getName()).append(")");
        return sb.toString();
    }

    /** "senhor" no modo Jarvis, "chefe" no normal. */
    static String tratamento(Config c) {
        return c.jarvis() ? "senhor" : "chefe";
    }
}
