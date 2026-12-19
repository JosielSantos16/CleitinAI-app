package com.cleitin.tv;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Entende o que você falou para a TV, sem IA (na hora e sem cota). Só decide O QUE fazer; quem faz é a
 * TvActivity. Separado assim para dar para testar as frases sem uma TV.
 */
final class Comandos {
    private Comandos() { }

    enum Tipo {
        AJUDA, ABRIR, YOUTUBE, NETFLIX, VOLUME_MAIS, VOLUME_MENOS, VOLUME_EM, MUDO, SEM_MUDO, PAUSA, CONTINUA,
        PLAY_PAUSE, PROXIMO, ANTERIOR, AVANCAR, RETROCEDER, VOLTAR, INICIO, CLICAR, DESCER, SUBIR, DESLIGAR,
        CONFIGURACOES, RESPOSTA, NADA
    }

    /** O que fazer + o detalhe (nome do app, o que procurar, quantos passos...). */
    static final class Acao {
        final Tipo tipo;
        final String arg;
        final int n;
        Acao(Tipo tipo, String arg, int n) { this.tipo = tipo; this.arg = arg; this.n = n; }
        @Override public String toString() { return tipo + (arg.isEmpty() ? "" : " [" + arg + "]") + (n != 0 ? " " + n : ""); }
    }

    static Acao a(Tipo t) { return new Acao(t, "", 0); }
    static Acao a(Tipo t, String arg) { return new Acao(t, arg, 0); }
    static Acao a(Tipo t, int n) { return new Acao(t, "", n); }

    static String normalizar(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t.toLowerCase(Locale.ROOT).replaceAll("[.!?,;]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** Tira "Cleitin", "por favor", "você pode"... e troca sinônimos. */
    static String limpar(String frase) {
        String t = normalizar(frase);
        t = t.replaceFirst("^(ei |oi |ok |o )?(cleitin\\w*|cleiton|clayton|kleiton) ?", "");
        t = t.replaceAll("\\b(por favor|pfv|por gentileza)\\b", " ").replaceAll("\\s+", " ").trim();
        t = t.replaceFirst("^(eu )?(queria|quero|gostaria|preciso)( que)?( voce| vc)? ", "");
        t = t.replaceFirst("^(voce |vc )?(pode|poderia|consegue|da pra|tem como)( me)? ", "");
        t = t.replaceFirst("\\s+(pra mim|ai|agora|rapidinho|na tv|na televisao)$", "");
        t = t.replaceAll("\\b(you tube|iutubi|yt)\\b", "youtube").replaceAll("\\bnetflics\\b", "netflix")
             .replaceAll("\\b(globo play)\\b", "globoplay").replaceAll("\\b(amazon prime|prime)\\b", "prime video")
             .replaceAll("\\bprime video video\\b", "prime video").replaceAll("\\b(disney plus|disney mais)\\b", "disney")
             .replaceAll("\\b(hbo max|hbo)\\b", "max");
        return t.trim();
    }

    // ================================================================ apps de TV
    /** Nome falado -> pacotes conhecidos na Android TV (o primeiro instalado abre). */
    static final Map<String, String[]> APPS = new LinkedHashMap<>();
    static {
        APPS.put("netflix", new String[]{"com.netflix.ninja"});
        APPS.put("youtube", new String[]{"com.google.android.youtube.tv", "com.google.android.youtube.googletv"});
        APPS.put("youtube kids", new String[]{"com.google.android.youtube.tvkids"});
        APPS.put("youtube music", new String[]{"com.google.android.youtube.tvmusic"});
        APPS.put("globoplay", new String[]{"com.globo.globotv"});
        APPS.put("prime video", new String[]{"com.amazon.amazonvideo.livingroom"});
        APPS.put("disney", new String[]{"com.disney.disneyplus"});
        APPS.put("max", new String[]{"com.wbd.stream", "com.hbo.hbonow"});
        APPS.put("spotify", new String[]{"com.spotify.tv.android"});
        APPS.put("deezer", new String[]{"deezer.android.tv"});
        APPS.put("pluto", new String[]{"tv.pluto.android"});
        APPS.put("twitch", new String[]{"tv.twitch.android.app"});
        APPS.put("play store", new String[]{"com.android.vending"});
        APPS.put("google play", new String[]{"com.android.vending"});
        APPS.put("paramount", new String[]{"com.cbs.ott", "com.cbs.ca"});
        APPS.put("apple tv", new String[]{"com.apple.atve.androidtv.appletv"});
        APPS.put("crunchyroll", new String[]{"com.crunchyroll.crunchyroid"});
    }

    // ================================================================ frases
    private static final String ABRE = "(abre|abra|abrir|abri|entra|entre|entrar|vai|va|liga|ligar|coloca|coloque|bota|poe|"
            + "inicia|inicie|acessa|acesse|mostra|mostre|quero ver|ver|assistir|quero assistir|chama)";
    private static final Pattern ABRIR = Pattern.compile("^" + ABRE + "( (no|na|o|a|pro|pra|para o|para a|em))? (?<app>.+?)$");
    private static final Pattern YOUTUBE = Pattern.compile("^(procura|procure|pesquisa|pesquise|busca|busque|coloca|coloque|"
            + "bota|poe|toca|toque|passa|assistir|quero ver|quero assistir|ver|mostra|abre)( (o|a|um|uma))? (?<q>.+?) "
            + "(no|na|pelo) youtube$|^(youtube|abre o youtube e (procura|pesquisa|busca|coloca|poe|toca)) (?<q2>.+)$");
    private static final Pattern NETFLIX = Pattern.compile("^(procura|procure|pesquisa|pesquise|busca|busque|coloca|coloque|"
            + "bota|poe|assistir|quero ver|quero assistir|ver|abre)( (o|a|um|uma))? (?<q>.+?) (na|no|pela) netflix$|"
            + "^abre a netflix e (procura|pesquisa|busca|coloca|poe) (?<q2>.+)$");
    private static final Pattern VOL_MAIS = Pattern.compile("^(aumenta|aumente|aumentar|sobe|suba|subir|mais)( o)? (volume|som)"
            + "( (?<n>\\d{1,2}|um|dois|tres|quatro|cinco|seis|sete|oito|nove|dez)( vezes)?)?$|^(mais alto|ta baixo|ta muito baixo|"
            + "nao to ouvindo|nao da pra ouvir|aumenta|aumenta isso)$");
    private static final Pattern VOL_MENOS = Pattern.compile("^(diminui|diminua|diminuir|abaixa|abaixe|abaixar|baixa|baixar|"
            + "desce|menos)( o)? (volume|som)( (?<n>\\d{1,2}|um|dois|tres|quatro|cinco|seis|sete|oito|nove|dez)( vezes)?)?$|"
            + "^(mais baixo|ta alto|ta muito alto|abaixa|abaixa isso|diminui)$");
    private static final Pattern VOL_EM = Pattern.compile("^((coloca|coloque|poe|bota|deixa|muda)( o)? )?volume( (em|no|na|para|pra))? "
            + "(?<v>\\d{1,3})( ?(%|por cento))?$");
    private static final Pattern MUDO = Pattern.compile("^((coloca|poe|bota|deixa)( no| em)? )?(mudo|silencio|sem som)$|^(tira o som|muta|silencia)$");
    private static final Pattern SEM_MUDO = Pattern.compile("^(tira (do|o) mudo|desmuta|volta o som|liga o som|com som)$");
    private static final Pattern PAUSA = Pattern.compile("^(pausa|pause|pausar|para|pare|parar|segura)( (o|a|esse|essa))?( (video|filme|serie|musica|episodio|isso))?$");
    private static final Pattern CONTINUA = Pattern.compile("^(continua|continue|continuar|despausa|play|da play|solta|volta a passar|volta a tocar|"
            + "pode continuar)( (o|a))?( (video|filme|serie|musica|episodio))?$");
    private static final Pattern PROXIMO = Pattern.compile("^(proximo|proxima|pula|pular|passa)( (o|a))?( (episodio|video|musica|faixa))?$|"
            + "^(proximo episodio|proximo video|proxima musica)$");
    private static final Pattern ANTERIOR = Pattern.compile("^(anterior|(o |a )?(episodio|video|musica) anterior|volta (o|a) (episodio|video|musica))$");
    private static final Pattern AVANCAR = Pattern.compile("^(avanca|avance|avancar|adianta|adiante|pula)( (?<n>\\d{1,3}) (segundos|segundo))?$");
    private static final Pattern RETROCEDER = Pattern.compile("^(volta|volte|retrocede|retroceda|atrasa)( (?<n>\\d{1,3}) (segundos|segundo))$|"
            + "^(volta um pouco|retrocede|volta um pouquinho)$");
    private static final Pattern VOLTAR = Pattern.compile("^(volta|voltar|volte|sai|sair|sai daqui|fecha|fecha isso|fechar|tela anterior)$");
    private static final Pattern INICIO = Pattern.compile("^(inicio|tela inicial|home|menu|vai (pro|para o|pra) (inicio|menu)|"
            + "volta (pro|para o|pra) (inicio|menu|comeco)|fecha tudo)$");
    private static final Pattern CLICAR = Pattern.compile("^(clica|clique|clicar|seleciona|selecione|escolhe|escolha|aperta|aperte|"
            + "entra|entre|abre|abra|toca|toque)( (em|no|na|o|a))* (?<x>.+?)( na tela)?$");
    private static final Pattern DESCER = Pattern.compile("^(desce|desca|descer|rola|role|rolar|mais pra baixo)( (a tela|a lista|um pouco|mais))?( (pra|para) baixo)?$");
    private static final Pattern SUBIR = Pattern.compile("^(sobe|suba|subir|mais pra cima)( (a tela|a lista|um pouco|mais))?$|^(rola|role) (pra|para) cima$");
    private static final Pattern DESLIGAR = Pattern.compile("^(desliga|desligar|desligue|apaga|apague)( a)? (tv|televisao|tela)$|^(boa noite|vou dormir)$");
    private static final Pattern CONFIG = Pattern.compile("^(abre |abrir |vai (nas|para as|pras) )?(as )?(configuracoes|ajustes|configuracao)( da tv)?$");
    private static final Pattern AJUDA = Pattern.compile("^(o que (voce|vc) (sabe|consegue|pode) fazer|o que (voce|vc) faz|comandos|ajuda|me ajuda)$");

    private static final Map<String, Integer> NUM = new HashMap<>();
    static {
        String[] n = {"zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez"};
        for (int i = 0; i < n.length; i++) NUM.put(n[i], i);
    }

    static int num(String s, int padrao) {
        if (s == null) return padrao;
        if (s.matches("\\d+")) return Integer.parseInt(s);
        Integer v = NUM.get(s);
        return v == null ? padrao : v;
    }

    /** A frase -> o que fazer. `appExiste` diz se um nome (ex.: "globoplay") é um app instalado na TV. */
    static Acao interpretar(String frase, java.util.function.Predicate<String> appExiste) {
        String t = limpar(frase);
        if (t.isEmpty()) return a(Tipo.NADA);
        Matcher m;
        if (AJUDA.matcher(t).matches()) return a(Tipo.AJUDA);
        if ((m = YOUTUBE.matcher(t)).matches()) return a(Tipo.YOUTUBE, m.group("q") != null ? m.group("q") : m.group("q2"));
        if ((m = NETFLIX.matcher(t)).matches()) return a(Tipo.NETFLIX, m.group("q") != null ? m.group("q") : m.group("q2"));
        if ((m = VOL_EM.matcher(t)).matches()) return a(Tipo.VOLUME_EM, Integer.parseInt(m.group("v")));
        if ((m = VOL_MAIS.matcher(t)).matches()) return a(Tipo.VOLUME_MAIS, num(m.group("n"), 2));
        if ((m = VOL_MENOS.matcher(t)).matches()) return a(Tipo.VOLUME_MENOS, num(m.group("n"), 2));
        if (MUDO.matcher(t).matches()) return a(Tipo.MUDO);
        if (SEM_MUDO.matcher(t).matches()) return a(Tipo.SEM_MUDO);
        if (PAUSA.matcher(t).matches()) return a(Tipo.PAUSA);
        if (CONTINUA.matcher(t).matches()) return a(Tipo.CONTINUA);
        if (PROXIMO.matcher(t).matches()) return a(Tipo.PROXIMO);
        if (ANTERIOR.matcher(t).matches()) return a(Tipo.ANTERIOR);
        if ((m = AVANCAR.matcher(t)).matches()) return a(Tipo.AVANCAR, num(m.group("n"), 10));
        if ((m = RETROCEDER.matcher(t)).matches()) return a(Tipo.RETROCEDER, num(m.group("n"), 10));
        if (INICIO.matcher(t).matches()) return a(Tipo.INICIO);
        if (VOLTAR.matcher(t).matches()) return a(Tipo.VOLTAR);
        if (DESCER.matcher(t).matches()) return a(Tipo.DESCER);
        if (SUBIR.matcher(t).matches()) return a(Tipo.SUBIR);
        if (DESLIGAR.matcher(t).matches()) return a(Tipo.DESLIGAR);
        if (CONFIG.matcher(t).matches()) return a(Tipo.CONFIGURACOES);
        // "abre a netflix", "coloca no globoplay", "quero ver youtube"
        if ((m = ABRIR.matcher(t)).matches()) {
            String app = m.group("app").replaceFirst("^(app|aplicativo) ", "").replaceFirst("^(o|a) ", "").trim();
            if (APPS.containsKey(app) || appExiste.test(app)) return a(Tipo.ABRIR, app);
        }
        if (APPS.containsKey(t) || appExiste.test(t)) return a(Tipo.ABRIR, t); // só o nome: "netflix"
        // "clica em Assistir", "seleciona Temporada 2"
        if ((m = CLICAR.matcher(t)).matches()) return a(Tipo.CLICAR, m.group("x"));
        String conta = Calculadora.responder(t);
        if (conta != null) return a(Tipo.RESPOSTA, conta);
        return a(Tipo.NADA);
    }

    static final String AJUDA_TEXTO = "Na TV eu sei:\n"
            + "• Abrir apps: \"abre a Netflix\", \"coloca no Globoplay\", \"YouTube\"\n"
            + "• Procurar: \"procura receita de bolo no YouTube\", \"procura Round 6 na Netflix\"\n"
            + "• Volume: \"aumenta o volume\", \"volume 20\", \"mudo\"\n"
            + "• Vídeo: \"pausa\", \"continua\", \"próximo episódio\", \"avança 30 segundos\", \"volta 10 segundos\"\n"
            + "• Tela: \"volta\", \"tela inicial\", \"clica em Assistir\", \"desce\", \"sobe\"\n"
            + "• Contas e horas: \"que horas são\", \"quanto é 17 vezes 23\"\n"
            + "• \"desliga a TV\"";
}
