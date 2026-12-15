package com.cleitin.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A "IA própria" do Cleitin, sem internet e sem cota: entende frases ditas de jeitos diferentes.
 *
 * 1) canonizar(): tira enfeites ("por favor", "eu queria que você...") e troca sinônimos pela palavra que os
 *    comandos conhecem ("bota", "põe", "quero ouvir" -> "toca"; "zap" -> "whatsapp"; "conteúdo de" -> "capítulo de").
 * 2) porSemelhanca(): compara a frase com exemplos de cada comando ("tá muito escuro aqui" ~ "liga a lanterna")
 *    pela semelhança das palavras e das letras, e escolhe o comando mais parecido, se for parecido o bastante.
 *
 * Tudo trabalha com texto normalizado (minúsculo, sem acento).
 */
final class Entendedor {
    private Entendedor() { }

    // ================================================================ 1) sinônimos
    /** {regex, troca}, aplicados em ordem. */
    private static final String[][] TROCAS = {
            // enfeites no começo e no fim
            {"^(ei |oi |ok |o )?(cleitin\\w*|cleiton|clayton|kleiton)[, ]+", ""},
            {"\\b(por favor|pfv|por gentileza|faz favor|faz um favor|me faz um favor)\\b", " "},
            {"^(eu )?(queria|quero|gostaria|preciso|precisava)( muito)? (que )?(voce |vc |tu )?", ""},
            {"^(voce |vc |tu )?(pode|poderia|podia|consegue|conseguiria|daria pra|da pra|tem como|sera que (voce )?(pode|consegue))( me)? ", ""},
            {"^(vamos|vamo|bora|agora|entao|e ai|ai|ah|hum|tipo|olha|escuta)[, ]+", ""},
            {"^(me )?(faz|faca) (isso|o seguinte)[:, ]+", ""},
            {"\\s+(pra mim|para mim|ai|aqui|agora|rapidinho|rapido|ja|logo|por favor)$", ""},
            {"\\s+(pra mim|para mim|ai|aqui|agora|rapidinho|rapido|ja|logo)$", ""},

            // nomes de apps falados de outro jeito
            {"\\b(zap ?zap|zap|whats|wpp|zapp|uatsap|uats|whatsap|whatsaap|watsapp)\\b", "whatsapp"},
            {"\\binsta\\b", "instagram"},
            {"\\bface\\b", "facebook"},
            {"\\b(yt|you tube|iutubi|iutube|youtubi)\\b", "youtube"},
            {"\\b(tik tok|tictoc|tic toc|tiktoc)\\b", "tiktok"},
            {"\\b(google tradutor|tradutor do google|google translate|traducao)\\b", "tradutor"},
            {"\\b(samsung notes|caderno de notas|caderninho)\\b", "bloco de notas"},
            {"\\b(you cut|iucut|youcat|editor de video)\\b", "youcut"},
            {"\\b(linked in|linkedim|linkedin)\\b", "linkedin"},
            {"\\b(duo lingo|duolingo|corujinha)\\b", "duolingo"},
            {"\\b(e-mail|e mail|email|emails|meus emails|caixa de entrada)\\b", "gmail"},
            {"\\b(adobe reader|adobe acrobat|adobe|acrobat reader|acrobate|acrobata)\\b", "acrobat"},
            {"\\b(camara|camera do celular|camera)\\b", "camera"},
            {"\\b(minhas fotos|as fotos|fotos|fotografias|imagens|galeria de fotos)\\b", "galeria"},
            {"\\b(navegador|o google chrome|google chrome)\\b", "chrome"},
            {"\\b(calendario|calendario do celular)\\b", "calendario"},

            // verbos de abrir
            {"^(entra|entre|entrar|vai|va|ir|acessa|acesse|acessar|inicia|inicie|iniciar|abrir|abra|abri|carrega|puxa|"
                    + "me mostra|mostra|mostre|quero ver|ver|chama o app|liga o app) (no|na|o|a|pro|pra|para o|para a|em|os|as)? ?"
                    + "(?=(app |aplicativo )?(whatsapp|instagram|facebook|youtube|tiktok|tradutor|bloco de notas|youcut|linkedin|"
                    + "duolingo|gmail|acrobat|camera|galeria|chrome|calendario|calculadora|contatos|spotify|configuracoes|"
                    + "play store|maps|relogio|telefone|mensagens|arquivos|meus arquivos)\\b)", "abre o "},

            // Acrobat: "entra no acrobat e abre o livro X no conteúdo Y"
            {"^abre o acrobat (e |pra |para )?(abre|abra|abrir|procura|procure|pega|pegue|mostra|mostre|acha|ache)? ?"
                    + "(o |a |meu |minha )?(livro|pdf|arquivo|apostila|documento)", "abre o acrobat o livro"},
            {"^(abre|abra|abrir|procura|procure|pega|pegue|acha|ache|mostra|mostre|le|leia) (o |a |meu |minha )?"
                    + "(livro|pdf|apostila) (no|pelo) acrobat ", "abre o acrobat o livro "},
            {"\\b(no|na|em|pelo|pela|onde|que|ate o|ate a) (conteudo|tema|materia|topico|assunto|parte|lugar|pedaco)"
                    + "( (que fala|que trata|que explica|onde fala|que ensina))?( (de|do|da|dos|das|sobre))?\\b", "no capitulo de"},
            {"\\b(onde|que) (fala|trata|explica|ensina) (de|do|da|dos|das|sobre)\\b", "no capitulo de"},

            // tocar música
            {"^(bota|bote|botar|poe|ponha|por|coloca|coloque|colocar|solta|solte|soltar|reproduz|reproduza|reproduzir|"
                    + "da play (em|no|na)|dar play (em|no|na)|play (em|no|na)|manda tocar|deixa tocando|quero ouvir|quero escutar|"
                    + "ouvir|escutar|ouve|escuta) (pra tocar )?", "toca "},
            {"^toca (pra tocar )?(a |o )?(minha |meu )?(playlist|lista|lista de musicas|selecao|mix|playlist do spotify) "
                    + "(?!que |de onde)", "toca minha playlist "},
            {"^(toca|continua|volta)( a tocar)? (o que|aquilo que|a que|as que|a musica que|o som que) (eu )?(tava|estava|to|tive) "
                    + "(ouvindo|escutando)", "toque a playlist que eu estava ouvindo"},
            {"^(continua|continue|retoma|retome|despausa|despausar|volta a tocar|volta|solta o som|play)"
                    + "( (a|o))?( (musica|som|spotify|playlist|audio))?$", "toque a playlist que eu estava ouvindo"},

            // outros verbos
            {"^(fecha|feche|fechar|sai do|sai da|sair do|sair da|mata|mate|matar|encerra o|encerra a|some com) ", "fecha "},
            {"^(procura|procure|busca|busque|ve|veja|olha) no google ", "pesquisa "},
            {"^(traduz|traduza|traduzir|traducao de|tradua) ", "traduz "},
            {"^(tira|tire|tirar|bate|bater|faz|faca) (uma )?(selfie|foto de mim)$", "tira uma selfie"},
            {"^(tira|tire|tirar|bate|bater|faz|faca) (uma )?(foto|fotografia)$", "tira uma foto"},
            {"^(grava|grave|gravar|filma|filme|filmar|faz|faca) (um )?(video|filme)$", "grava um video"},
    };

    private static final java.util.regex.Pattern[] PADROES = new java.util.regex.Pattern[TROCAS.length];
    static {
        for (int i = 0; i < TROCAS.length; i++) PADROES[i] = java.util.regex.Pattern.compile(TROCAS[i][0]);
    }

    /** A frase com os sinônimos trocados (normalizada). */
    static String canonizar(String frase) {
        String t = Regras.normalizar(frase).replaceAll("[.!?,;]+(\\s|$)", " ").replaceAll("\\s+", " ").trim();
        for (int i = 0; i < PADROES.length; i++) {
            t = PADROES[i].matcher(t).replaceAll(TROCAS[i][1]).replaceAll("\\s+", " ").trim();
        }
        return t;
    }

    // ================================================================ 2) semelhança com exemplos
    /** Comando que o Cleitin já sabe fazer -> jeitos de pedir sem usar as palavras do comando. */
    private static final String[][] EXEMPLOS = {
            {"liga a lanterna", "ta escuro", "ta muito escuro aqui", "preciso de luz", "acende a luz do celular", "luz",
                    "nao to enxergando nada", "nao enxergo nada", "ilumina aqui", "acende a luz"},
            {"desliga a lanterna", "apaga a luz", "pode apagar a luz", "tira a luz", "chega de luz", "apaga a luz do celular"},
            {"aumenta o volume", "ta baixo", "ta muito baixo", "nao to ouvindo", "nao da pra ouvir", "mais alto", "bota mais alto",
                    "aumenta isso", "nao escuto nada", "som mais alto"},
            {"diminui o volume", "ta alto", "ta muito alto", "mais baixo", "abaixa isso", "ta alto demais", "som mais baixo",
                    "ta estourando"},
            {"pausa a musica", "para a musica", "silencio", "chega de musica", "para de tocar", "pausa", "para o som",
                    "desliga a musica", "pausa ai", "segura a musica"},
            {"proxima musica", "muda a musica", "troca a musica", "pula essa", "nao gosto dessa", "passa essa", "outra musica",
                    "pula essa musica", "proxima"},
            {"musica anterior", "volta a musica", "a de antes", "toca a anterior", "volta uma"},
            {"o que eu tenho amanha", "tenho algo amanha", "como ta minha agenda amanha", "tenho compromisso amanha",
                    "o que tem pra amanha"},
            {"o que eu tenho hoje", "tenho algo hoje", "como ta minha agenda hoje", "tenho compromisso hoje",
                    "o que tem pra hoje"},
            {"tira uma foto", "quero tirar foto", "abre a camera pra foto", "vou tirar uma foto"},
            {"abre a galeria", "quero ver minhas fotos", "cade minhas fotos", "mostra as fotos", "minhas fotos"},
            {"abre o gmail", "ver meus emails", "chegou email", "tem email novo", "olha meus emails"},
            {"tela inicial", "sai daqui", "volta pro comeco do celular", "fecha tudo e volta", "vai pra home", "tela principal"},
            {"tira um print", "printa a tela", "salva essa tela", "print", "captura a tela", "tira foto da tela"},
            {"o que voce sabe fazer", "o que voce faz", "me ajuda", "quais comandos", "o que da pra pedir", "como te uso"},
            {"bloqueia a tela", "trava o celular", "desliga a tela", "apaga a tela", "bloqueia o celular"},
            {"abre o whatsapp", "ver minhas mensagens", "ver as mensagens do whatsapp", "olha o whatsapp"},
            {"toque a playlist que eu estava ouvindo", "toca de onde parei", "quero continuar ouvindo", "continua de onde parou",
                    "volta a musica que eu tava ouvindo", "bota o que eu tava ouvindo"},
            {"vai pro topo", "volta pro inicio da lista", "sobe tudo", "vai pro comeco da lista"},
            {"vai pro final da lista", "desce tudo", "vai pro fim", "vai la pra baixo"},
            {"desce", "rola pra baixo", "mais pra baixo", "desce um pouco", "desce a tela"},
            {"sobe", "rola pra cima", "mais pra cima", "sobe um pouco", "sobe a tela"},
            {"volta", "volta uma tela", "voltar", "anterior tela", "desfaz"},
    };

    static final double LIMIAR = 0.62;

    /** O comando mais parecido com a frase, ou null se nenhum for parecido o bastante. */
    static String porSemelhanca(String frase) {
        String t = canonizar(frase);
        if (t.isEmpty() || t.split(" ").length > 9) return null; // frase longa demais: não é um desses pedidos curtos
        String melhor = null;
        double melhorNota = LIMIAR;
        for (String[] grupo : EXEMPLOS) {
            for (String ex : grupo) {
                double n = semelhanca(t, canonizar(ex)); // compara as duas frases já com os sinônimos trocados
                if (n > melhorNota) { melhorNota = n; melhor = grupo[0]; }
            }
        }
        return melhor;
    }

    /** Mistura semelhança de palavras (com raiz) e de trechos de 3 letras: 0 (nada a ver) a 1 (igual). */
    static double semelhanca(String a, String b) {
        if (a.equals(b)) return 1;
        Set<String> pa = raizes(a), pb = raizes(b);
        double palavras = jaccard(pa, pb);
        double letras = cosseno(trigramas(a), trigramas(b));
        return 0.55 * palavras + 0.45 * letras;
    }

    private static final Set<String> VAZIAS = new HashSet<>(java.util.Arrays.asList(
            "o", "a", "os", "as", "de", "do", "da", "dos", "das", "um", "uma", "e", "pra", "para", "pro", "no", "na", "em",
            "que", "me", "eu", "isso", "esse", "essa", "aqui", "ai", "ta", "to", "muito", "demais", "bem", "tao", "so", "mesmo",
            "nada", "pouco"));

    private static Set<String> raizes(String s) {
        Set<String> r = new HashSet<>();
        for (String w : s.split(" ")) {
            if (w.isEmpty() || VAZIAS.contains(w)) continue;
            r.add(w.length() > 5 ? w.substring(0, 5) : w); // "musicas" e "musica" -> "music"
        }
        if (r.isEmpty()) for (String w : s.split(" ")) if (!w.isEmpty()) r.add(w);
        return r;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int comum = 0;
        for (String x : a) if (b.contains(x)) comum++;
        return comum / (double) (a.size() + b.size() - comum);
    }

    private static Map<String, Integer> trigramas(String s) {
        Map<String, Integer> m = new HashMap<>();
        String x = "  " + s + "  ";
        for (int i = 0; i + 3 <= x.length(); i++) m.merge(x.substring(i, i + 3), 1, Integer::sum);
        return m;
    }

    private static double cosseno(Map<String, Integer> a, Map<String, Integer> b) {
        double prod = 0, na = 0, nb = 0;
        for (Map.Entry<String, Integer> e : a.entrySet()) {
            na += e.getValue() * e.getValue();
            Integer v = b.get(e.getKey());
            if (v != null) prod += e.getValue() * v;
        }
        for (int v : b.values()) nb += v * v;
        return na == 0 || nb == 0 ? 0 : prod / Math.sqrt(na * nb);
    }

    // ================================================================ apps com nomes diferentes no celular
    /** Nome falado -> pacotes possíveis (Samsung, Google...). O primeiro instalado é aberto. */
    static final Map<String, String[]> APPS = new HashMap<>();
    static {
        APPS.put("bloco de notas", new String[]{"com.samsung.android.app.notes", "com.google.android.keep"});
        APPS.put("notas do samsung", new String[]{"com.samsung.android.app.notes"});
        APPS.put("calculadora", new String[]{"com.sec.android.app.popupcalculator", "com.google.android.calculator"});
        APPS.put("calendario", new String[]{"com.samsung.android.calendar", "com.google.android.calendar"});
        APPS.put("camera", new String[]{"com.sec.android.app.camera", "com.google.android.GoogleCamera"});
        APPS.put("galeria", new String[]{"com.sec.android.gallery3d", "com.google.android.apps.photos"});
        APPS.put("contatos", new String[]{"com.samsung.android.app.contacts", "com.google.android.contacts"});
        APPS.put("tradutor", new String[]{"com.google.android.apps.translate"});
        APPS.put("tiktok", new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"});
        APPS.put("youcut", new String[]{"com.camerasideas.instashot"});
        APPS.put("duolingo", new String[]{"com.duolingo"});
        APPS.put("linkedin", new String[]{"com.linkedin.android"});
        APPS.put("facebook", new String[]{"com.facebook.katana", "com.facebook.lite"});
        APPS.put("gmail", new String[]{"com.google.android.gm"});
        APPS.put("chrome", new String[]{"com.android.chrome"});
        APPS.put("acrobat", new String[]{"com.adobe.reader"});
        APPS.put("instagram", new String[]{"com.instagram.android"});
        APPS.put("whatsapp", new String[]{"com.whatsapp", "com.whatsapp.w4b"});
        APPS.put("youtube", new String[]{"com.google.android.youtube"});
        APPS.put("spotify", new String[]{"com.spotify.music"});
        APPS.put("telefone", new String[]{"com.samsung.android.dialer", "com.google.android.dialer"});
        APPS.put("mensagens", new String[]{"com.samsung.android.messaging", "com.google.android.apps.messaging"});
        APPS.put("relogio", new String[]{"com.sec.android.app.clockpackage", "com.google.android.deskclock"});
        APPS.put("meus arquivos", new String[]{"com.sec.android.app.myfiles", "com.google.android.apps.nbu.files"});
        APPS.put("arquivos", new String[]{"com.sec.android.app.myfiles", "com.google.android.apps.nbu.files"});
    }

    static List<String> pacotesDe(String nomeFalado) {
        List<String> l = new ArrayList<>();
        String[] p = APPS.get(Regras.normalizar(nomeFalado).replaceFirst("^(o|a|os|as) ", ""));
        if (p != null) java.util.Collections.addAll(l, p);
        return l;
    }
}
