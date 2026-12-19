package com.cleitin.ai;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.KeyEvent;

import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Comandos rápidos, sem IA. {@link #tentar} devolve a resposta para mostrar/falar,
 * ou null quando o pedido não é um comando conhecido (aí ele vai para o agente).
 */
public class Regras {

    private final Context ctx;
    private final Activity act; // null quando o comando vem da bolinha (fora da tela do app)
    private String original;   // pedido como foi escrito (NFC, espaços normalizados)
    private String texto;      // minúsculo e sem acento, mesmo tamanho de `original`

    /** Ação que precisa de um "sim" antes (ex.: ligar no WhatsApp). Quem chama pergunta e executa. */
    public Runnable acaoPendente;
    public String perguntaPendente;
    /** O comando abriu um app ou uma tela (aí a bolinha não volta a ouvir por cima). */
    public boolean abriuAlgo;

    public Regras(Activity act) { this(act, act); }

    public Regras(Context ctx, Activity act) {
        this.ctx = ctx;
        this.act = act;
    }

    /** Confere permissões; se faltar, pede (na tela do app) ou explica (na bolinha). Devolve a mensagem ou null se ok. */
    private String faltaPermissao(String oQue, String... permissoes) {
        List<String> faltando = new ArrayList<>();
        for (String p : permissoes) {
            if (ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) faltando.add(p);
        }
        if (faltando.isEmpty()) return null;
        if (act != null) {
            act.requestPermissions(faltando.toArray(new String[0]), 10);
            return "Preciso de permissão para " + oQue + ". Toque em Permitir e repita o pedido.";
        }
        return "Preciso de permissão para " + oQue + ". Abra o CleitinAI e toque em \"Dar permissões\".";
    }

    // ================================================================ normalização
    public static String semAcento(String s) {
        String nfd = Normalizer.normalize(s, Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}+", "");
    }

    public static String normalizar(String s) {
        return semAcento(s).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Erros comuns do reconhecimento de voz: "a nota" -> "anota", "a genda" -> "agenda" etc. */
    static String corrigirVoz(String s) {
        String t = s.trim();
        t = t.replaceFirst("(?iu)^(a|à|há) (nota|note|notar)\\b", "a$2");
        t = t.replaceFirst("(?iu)^(a|à|há) (genda|gende|gendar)\\b", "a$2");
        t = t.replaceFirst("(?iu)^(a|à|há) (bre|bra|brir)\\b", "a$2");
        t = t.replaceFirst("(?iu)^(o|ó) (que voc[eê] sabe)", "o que você sabe");
        // "Cleitin, anota...", "ei Cleiton liga pra..." -> tira o nome do começo
        t = t.replaceFirst("(?iu)^((ei|oi|ok|ô|o|e aí|eai),?\\s+)?(clei?t[ie]n(ho)?|cleiton|cleyton|clayton|kleiton|claiton)[,!.]?\\s+", "");
        // "por favor" não muda o pedido
        t = t.replaceAll("(?iu)[,]?\\s*\\bpor favor\\b[,]?", " ").trim();
        // "você pode ligar pra minha mãe?" -> "ligar pra minha mãe"
        String semPedido = t.replaceFirst("(?iu)^(voc[eê] |vc |tu )?(pode|poderia|podia|consegue|conseguiria|dá pra|da pra|quero que (voc[eê] )?)\\s*", "");
        if (!semPedido.equals(t) && semPedido.trim().split("\\s+").length >= 2) t = semPedido.trim();
        t = t.replaceAll("\\?+$", "").trim();
        return t;
    }

    private void preparar(String comando) {
        String o = Normalizer.normalize(corrigirVoz(comando), Normalizer.Form.NFC).replaceAll("\\s+", " ").trim();
        o = o.replaceAll("[.!?]+$", "").trim();
        String t = semAcento(o).toLowerCase(Locale.ROOT);
        if (t.length() != o.length()) { // por segurança: sem mapeamento de posições
            original = t;
        } else {
            original = o;
        }
        texto = t;
    }

    /** Trecho do grupo no texto ORIGINAL (mantém acentos e maiúsculas). */
    private String trecho(Matcher m, String grupo) {
        int ini = m.start(grupo), fim = m.end(grupo);
        if (ini < 0) return "";
        return original.substring(ini, fim).trim();
    }

    private static Pattern p(String regex) { return Pattern.compile(regex); }

    // ================================================================ entrada
    /**
     * Entende o pedido sem IA: primeiro como foi dito; depois com os sinônimos trocados ("bota minha lista X" ->
     * "toca minha playlist X"); depois como conta/data ("quanto é 17 vezes 23", "qual minha idade se nasci em 2002");
     * por fim, pelo comando mais parecido ("tá muito escuro aqui" -> "liga a lanterna").
     */
    public String tentar(String comando) {
        String r = tentarDireto(comando);
        if (r != null) return r;
        String canonico = Entendedor.canonizar(comando);
        if (!canonico.isEmpty() && !canonico.equals(normalizar(comando))) {
            r = tentarDireto(canonico);
            if (r != null) return r;
        }
        r = Calculadora.responder(canonico.isEmpty() ? normalizar(comando) : canonico);
        if (r != null) { entendido = "conta"; return r; }
        String parecido = Entendedor.porSemelhanca(comando);
        if (parecido != null) {
            r = tentarDireto(parecido);
            if (r != null) { entendido = parecido; return r; }
        }
        return null;
    }

    /** Quando entendeu por semelhança, qual comando ele achou que era (para mostrar "entendi: ..."). */
    public String entendido;

    private String tentarDireto(String comando) {
        acaoPendente = null;
        perguntaPendente = null;
        abriuAlgo = false;
        entendido = null;
        preparar(comando);
        if (texto.isEmpty()) return null;
        String r;
        if ((r = ajuda()) != null) return r;
        if ((r = basicos()) != null) return r;
        if ((r = lanterna()) != null) return r;
        if ((r = midia()) != null) return r;
        if ((r = volume()) != null) return r;
        if ((r = brilho()) != null) return r;
        if ((r = agenda()) != null) return r;
        if ((r = notas()) != null) return r;
        if ((r = alarme()) != null) return r;
        if ((r = timer()) != null) return r;
        if ((r = whatsapp()) != null) return r;
        if ((r = chamadaWhatsapp()) != null) return r;
        if ((r = ligacao()) != null) return r;
        if ((r = youtube()) != null) return r;
        if ((r = livro()) != null) return r;
        if ((r = camera()) != null) return r;
        if ((r = baixarApp()) != null) return r;
        if ((r = traduzir()) != null) return r;
        if ((r = tela()) != null) return r;
        if ((r = spotifyEspecial()) != null) return r;
        if ((r = spotify()) != null) return r;
        if ((r = maps()) != null) return r;
        if ((r = google()) != null) return r;
        if ((r = secaoDeApp()) != null) return r;
        if ((r = fechar()) != null) return r;
        if ((r = recurso()) != null) return r;
        if ((r = configuracoes()) != null) return r;
        if ((r = abrirApp()) != null) return r;
        return null;
    }

    // ================================================================ ajuda
    private static final Pattern AJUDA = p("^(o que (voce|vc|tu) (sabe|consegue|pode) fazer|o que (voce|vc) faz|"
            + "quais (sao )?(os )?(seus )?comandos|comandos|ajuda|help|me ajuda)$");

    public static final String TEXTO_AJUDA =
            "Sei fazer na hora, sem IA:\n"
            + "• Apps: \"abre o WhatsApp\", \"abrir calculadora\"\n"
            + "• Configurações: \"Wi-Fi\", \"vai em bateria\", \"sobre o telefone\"\n"
            + "• Lanterna: \"liga a lanterna\"\n"
            + "• Volume: \"volume 7\", \"volume 50%\", \"volume no máximo\"\n"
            + "• Brilho: \"brilho 50%\", \"brilho no máximo\"\n"
            + "• Mídia: \"pausa\", \"continua\", \"próxima\", \"anterior\"\n"
            + "• Alarme e timer: \"me acorda às 7\", \"timer de 5 minutos\"\n"
            + "• Notas: \"anota comprar pão\", \"ideia: app de ônibus\", \"lê minhas notas\"\n"
            + "• Agenda: \"marca dentista sexta às 15h\", \"o que eu tenho amanhã?\"\n"
            + "• Ligação: \"liga para Maria\" (abre o discador), \"liga pra mãe no WhatsApp\", \"encerra a chamada\"\n"
            + "• WhatsApp: \"manda mensagem para Maria dizendo chego já\" (você toca em enviar)\n"
            + "• Música: \"toca Mamonas Assassinas no Spotify\"\n"
            + "• Pesquisas: \"pesquisa lofi no YouTube\", \"pesquisa clima amanhã\"\n"
            + "• Maps: \"navega até a rodoviária\", \"onde fica o shopping\"\n"
            + "• Fechar: \"fecha o WhatsApp\", \"fecha tudo\"\n"
            + "• Básico: voltar, início, recentes, notificações, bloquear tela, tirar print\n"
            + "Outros pedidos vão para o modo agente (se você ligar um cérebro nas configurações).";

    private String ajuda() { return AJUDA.matcher(texto).matches() ? TEXTO_AJUDA : null; }

    // ================================================================ básicos (serviço)
    private String basicos() {
        String t = texto;
        if (t.matches("^(voltar|volta|volte)$")) return global("voltar");
        if (t.matches("^(inicio|home|tela inicial|(vai|va|ir|volta|volte|voltar)( (para|pra|pro|a|na|ao))?( a)? (tela inicial|inicio))$"))
            return global("inicio");
        if (t.matches("^((abre |abrir |mostra |mostrar )?(os )?(apps )?recentes)$")) return global("recentes");
        if (t.matches("^((abre |abrir |mostra |mostrar |puxa )?(as )?notificacoes)$")) return global("notificacoes");
        if (t.matches("^((abre |abrir )?(os )?(ajustes|atalhos) rapidos)$")) return global("rapidos");
        if (t.matches("^(bloquear|bloqueia|bloqueie|trava|travar|apaga|apagar|desliga) (a )?tela$")) return global("bloquear");
        if (ENCERRAR.matcher(t).matches() && (!t.matches("^\\w+$") || CleitinService.emLigacao(ctx))) return encerrar();
        if (t.matches("^(tira|tirar|tire|bate|bater) (um |uma )?(print|captura( de tela)?|screenshot)$")) return global("print");
        return null;
    }

    private static final Pattern ENCERRAR = p("^(encerra|encerrar|encerre|desliga|desligar|desligue|termina|terminar|termine|"
            + "finaliza|finalizar|finalize|corta|cortar|corte|sai|sair|saia)"
            + "( ((a|essa|esta|da|dessa) )?(chamada|ligacao|videochamada|video chamada|chamada de video))?"
            + "( (no|do) (whatsapp|zap))?$");

    /** "encerra a chamada", "desliga" (durante uma ligação). */
    private String encerrar() {
        CleitinService s = CleitinService.get();
        if (s == null) return "Para encerrar a chamada preciso do serviço de acessibilidade ligado.";
        new Thread(() -> {
            String r = s.encerrarChamada();
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    Teste.avisar(s, "Cleitin: " + r, android.widget.Toast.LENGTH_SHORT).show());
        }, "cleitin-encerrar").start();
        return "Encerrando a chamada…";
    }

    private String global(String qual) {
        CleitinService s = CleitinService.get();
        if (s == null) return "Para isso preciso do serviço de acessibilidade ligado (toque em \"Ativar acessibilidade\").";
        switch (qual) {
            case "voltar": s.voltar(); return "Voltei.";
            case "inicio": s.inicio(); return "Fui para a tela inicial.";
            case "recentes": s.recentes(); return "Apps recentes.";
            case "notificacoes": s.notificacoes(); return "Abri as notificações.";
            case "rapidos": s.ajustesRapidos(); return "Abri os ajustes rápidos.";
            case "bloquear": return s.bloquearTela() ? "Tela bloqueada." : "Não consegui bloquear a tela neste Android.";
            case "print":
                if (act != null) {
                    act.moveTaskToBack(true);
                    SystemClock.sleep(700);
                }
                return s.tirarPrint() ? "Print salvo na galeria." : "Não consegui tirar o print.";
        }
        return null;
    }

    // ================================================================ lanterna
    private static final Pattern LANTERNA = p("^(?<v>liga|ligar|ligue|acende|acender|acenda|ativa|ativar|desliga|desligar|"
            + "desligue|apaga|apagar|apague|desativa|desativar) (a )?lanterna$");

    private String lanterna() {
        Matcher m = LANTERNA.matcher(texto);
        if (!m.matches()) return null;
        boolean ligar = !m.group("v").startsWith("des") && !m.group("v").startsWith("apag");
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    cm.setTorchMode(id, ligar);
                    return ligar ? "Lanterna ligada." : "Lanterna desligada.";
                }
            }
            return "Não achei flash neste celular.";
        } catch (Exception e) {
            return "Não consegui mexer na lanterna: " + e.getMessage();
        }
    }

    // ================================================================ mídia
    private static final Pattern PAUSAR = p("^(pausa|pausar|pause)( (a|o) (musica|video|midia|podcast|audio))?$");
    private static final Pattern CONTINUAR = p("^(continua|continuar|continue|retoma|retomar|despausa|despausar|play|"
            + "da play|solta (a|o) (musica|som))( (a|o) (musica|video|midia|podcast|audio))?$");
    private static final Pattern PROXIMA = p("^((proxima|proximo|pula|pular|pule|avanca|avancar)"
            + "( (a |essa |esta )?(musica|faixa|video|episodio))?|(musica|faixa) seguinte)$");
    private static final Pattern ANTERIOR = p("^(anterior|(a )?(musica|faixa) anterior|volta(r)? (a |uma )?(musica|faixa))$");

    private String midia() {
        int tecla;
        String msg;
        if (PAUSAR.matcher(texto).matches()) { tecla = KeyEvent.KEYCODE_MEDIA_PAUSE; msg = "Mídia pausada."; }
        else if (CONTINUAR.matcher(texto).matches()) { tecla = KeyEvent.KEYCODE_MEDIA_PLAY; msg = "Mídia tocando."; }
        else if (PROXIMA.matcher(texto).matches()) { tecla = KeyEvent.KEYCODE_MEDIA_NEXT; msg = "Próxima faixa."; }
        else if (ANTERIOR.matcher(texto).matches()) { tecla = KeyEvent.KEYCODE_MEDIA_PREVIOUS; msg = "Faixa anterior."; }
        else return null;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, tecla));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, tecla));
        return msg;
    }

    // ================================================================ números
    private static final Map<String, Integer> NUMEROS = new HashMap<>();
    static {
        String[] n = {"zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez",
                "onze", "doze", "treze", "quatorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove", "vinte"};
        for (int i = 0; i < n.length; i++) NUMEROS.put(n[i], i);
        NUMEROS.put("uma", 1); NUMEROS.put("duas", 2); NUMEROS.put("catorze", 14);
        NUMEROS.put("trinta", 30); NUMEROS.put("quarenta", 40); NUMEROS.put("cinquenta", 50);
        NUMEROS.put("sessenta", 60); NUMEROS.put("setenta", 70); NUMEROS.put("oitenta", 80);
        NUMEROS.put("noventa", 90); NUMEROS.put("cem", 100);
    }

    static Integer numero(String s) {
        s = s.trim();
        if (s.matches("\\d{1,4}")) return Integer.parseInt(s);
        int total = 0;
        boolean achou = false;
        for (String parte : s.split(" ")) {
            if (parte.equals("e") || parte.isEmpty()) continue;
            Integer v = NUMEROS.get(parte);
            if (v == null) return null;
            total += v;
            achou = true;
        }
        return achou ? total : null;
    }

    // ================================================================ volume e brilho
    private static final String AJUSTE = "((coloca|colocar|coloque|poe|por|ponha|deixa|deixar|deixe|muda|mudar|mude|ajusta|"
            + "ajustar|ajuste|bota|botar) )?(o )?";
    private static final Pattern VOLUME_NUM = p("^" + AJUSTE + "volume( (em|no|na|para|pra|a))? (?<v>\\d{1,3}|[a-z]+( e [a-z]+)?)"
            + " ?(?<pct>%|por cento|porcento)?$");
    private static final Pattern VOLUME_PAL = p("^" + AJUSTE + "volume( (no|na|em|para|pra))? (?<p>maximo|max|total|talo|minimo|"
            + "min|mudo|zero|metade|medio)$");
    private static final Pattern VOLUME_REL = p("^(?<d>aumenta|aumentar|aumente|sobe|subir|suba|diminui|diminuir|diminua|abaixa|"
            + "abaixar|abaixe|baixa|baixar) (o )?(volume|som)( (?<n>\\d{1,2}|[a-z]+))?( vezes)?$");

    private String volume() {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int nivel;
        Matcher m;
        if ((m = VOLUME_PAL.matcher(texto)).matches()) {
            String pal = m.group("p");
            if (pal.startsWith("max") || pal.equals("total") || pal.equals("talo")) nivel = max;
            else if (pal.equals("metade") || pal.equals("medio")) nivel = Math.round(max / 2f);
            else nivel = 0;
        } else if ((m = VOLUME_NUM.matcher(texto)).matches()) {
            Integer v = numero(m.group("v"));
            if (v == null) return null;
            if (m.group("pct") != null || v > max) {
                if (v > 100) return "O volume vai de 0 a 100% (ou do nível 0 ao " + max + ").";
                nivel = Math.round(v * max / 100f);
            } else {
                nivel = v;
            }
        } else if ((m = VOLUME_REL.matcher(texto)).matches()) {
            Integer n = m.group("n") == null ? Integer.valueOf(1) : numero(m.group("n"));
            if (n == null) return null;
            boolean sobe = m.group("d").startsWith("aument") || m.group("d").startsWith("sob") || m.group("d").startsWith("sub");
            nivel = am.getStreamVolume(AudioManager.STREAM_MUSIC) + (sobe ? n : -n);
        } else {
            return null;
        }
        nivel = Math.max(0, Math.min(max, nivel));
        am.setStreamVolume(AudioManager.STREAM_MUSIC, nivel, AudioManager.FLAG_SHOW_UI);
        return "Volume de mídia no nível " + nivel + " de " + max + ".";
    }

    private static final Pattern BRILHO_NUM = p("^" + AJUSTE + "brilho( (em|no|na|para|pra|a))? (?<v>\\d{1,3}|[a-z]+( e [a-z]+)?)"
            + " ?(%|por cento|porcento)?$");
    private static final Pattern BRILHO_PAL = p("^" + AJUSTE + "brilho( (no|na|em|para|pra))? (?<p>maximo|max|total|todo|minimo|"
            + "min|metade|medio)$");
    private static final Pattern BRILHO_REL = p("^(?<d>aumenta|aumentar|aumente|sobe|subir|suba|diminui|diminuir|diminua|abaixa|"
            + "abaixar|abaixe|baixa|baixar) (o )?brilho( um pouco)?$");

    private String brilho() {
        Integer pct = null;
        Matcher m;
        if ((m = BRILHO_PAL.matcher(texto)).matches()) {
            String pal = m.group("p");
            pct = pal.startsWith("max") || pal.equals("total") || pal.equals("todo") ? 100
                    : (pal.equals("metade") || pal.equals("medio") ? 50 : 0);
        } else if ((m = BRILHO_NUM.matcher(texto)).matches()) {
            pct = numero(m.group("v"));
            if (pct == null) return null;
            if (pct > 100) return "O brilho vai de 0 a 100%.";
        } else if ((m = BRILHO_REL.matcher(texto)).matches()) {
            int atual = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            boolean sobe = m.group("d").startsWith("aument") || m.group("d").startsWith("sob") || m.group("d").startsWith("sub");
            pct = Math.round(atual * 100f / 255f) + (sobe ? 20 : -20);
        } else {
            return null;
        }
        if (!Settings.System.canWrite(ctx)) {
            Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.getPackageName()));
            abrir(i);
            return "Para mudar o brilho, ative \"Permitir modificação das configurações do sistema\" para o CleitinAI "
                    + "e repita o pedido.";
        }
        pct = Math.max(0, Math.min(100, pct));
        int valor = Math.max(1, Math.round(pct * 255f / 100f));
        Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, valor);
        return "Brilho em " + pct + "% (brilho automático desligado).";
    }

    // ================================================================ alarme e timer
    private static final String CRIAR = "((cria|criar|crie|coloca|colocar|coloque|poe|por|ponha|define|definir|defina|programa|"
            + "programar|marca|marcar|bota|botar|inicia|iniciar|comeca|comecar) )?(um |o )?";
    private static final Pattern ALARME = p("^" + CRIAR + "(alarme|despertador) ((para|pra|pras|as|a|de) )*(?<h>.+)$"
            + "|^me acord(a|e|ar) ((as|a|para|pra|pras) )?(?<h2>.+)$");
    private static final Pattern TIMER = p("^" + CRIAR + "(timer|temporizador|cronometro) ((de|para|pra|por|com) )?(?<d>.+)$");

    /** "7", "7h", "6:30", "7h30", "7 e meia", "sete e quinze", "8 da noite", "meio dia" -> {h, m} */
    static int[] hora(String s) {
        String t = s.trim();
        String periodo = null;
        Matcher mp = p("\\s*(da|de) (manha|tarde|noite|madrugada)$").matcher(t);
        if (mp.find()) { periodo = mp.group(2); t = t.substring(0, mp.start()).trim(); }
        t = t.replaceAll("\\s*(horas|hora|hrs|hr)$", "");
        if (t.matches("meio[ -]?dia")) return new int[]{12, 0};
        if (t.matches("meia[ -]?noite")) return new int[]{0, 0};
        int h, min;
        Matcher m = p("^(\\d{1,2})\\s*(:|h|\\s)\\s*(\\d{2})$").matcher(t);
        Matcher m2 = p("^(\\d{1,2})\\s*h?$").matcher(t);
        if (m.matches()) {
            h = Integer.parseInt(m.group(1));
            min = Integer.parseInt(m.group(3));
        } else if (m2.matches()) {
            h = Integer.parseInt(m2.group(1));
            min = 0;
        } else {
            String[] partes = t.split(" e ");
            int resto = 1;
            Integer hh;
            if (partes.length >= 2 && partes[0].equals("vinte") && numero(partes[1]) != null
                    && numero(partes[1]) >= 1 && numero(partes[1]) <= 3) {
                hh = 20 + numero(partes[1]);
                resto = 2;
            } else {
                hh = numero(partes[0]);
            }
            if (hh == null) return null;
            h = hh;
            StringBuilder r = new StringBuilder();
            for (int i = resto; i < partes.length; i++) {
                if (r.length() > 0) r.append(" e ");
                r.append(partes[i]);
            }
            String rs = r.toString();
            if (rs.isEmpty()) min = 0;
            else if (rs.equals("meia")) min = 30;
            else {
                Integer mm = numero(rs.replaceAll("\\s*minutos?$", ""));
                if (mm == null) return null;
                min = mm;
            }
        }
        if (("tarde".equals(periodo) || "noite".equals(periodo)) && h < 12) h += 12;
        if (h < 0 || h > 23 || min < 0 || min > 59) return null;
        return new int[]{h, min};
    }

    /** "5 minutos", "1 hora e 30 minutos", "meia hora", "dez segundos", "3" (minutos) -> segundos */
    static Integer duracao(String s) {
        String t = s.trim();
        if (t.equals("meia hora")) return 1800;
        if (t.matches("\\d{1,3}")) return Integer.parseInt(t) * 60;
        Matcher m = p("(\\d+|[a-z]+( e [a-z]+)?)\\s*(horas|hora|h|minutos|minuto|mins|min|segundos|segundo|segs|seg|s)\\b").matcher(t);
        int total = 0;
        boolean achou = false;
        while (m.find()) {
            Integer n = numero(m.group(1));
            if (n == null) return null;
            String u = m.group(3);
            int mult = u.startsWith("h") ? 3600 : (u.startsWith("m") ? 60 : 1);
            total += n * mult;
            achou = true;
        }
        return achou && total > 0 ? total : null;
    }

    private String alarme() {
        Matcher m = ALARME.matcher(texto);
        if (!m.matches()) return null;
        String h = m.group("h") != null ? m.group("h") : m.group("h2");
        int[] hm = hora(h);
        if (hm == null) return "Não entendi o horário. Exemplo: \"alarme para 6:30\".";
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hm[0])
                .putExtra(AlarmClock.EXTRA_MINUTES, hm[1])
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (!abrir(i)) return "Não achei um app de relógio para criar o alarme.";
        return String.format(Locale.ROOT, "Alarme criado para %02d:%02d.", hm[0], hm[1]);
    }

    private String timer() {
        Matcher m = TIMER.matcher(texto);
        if (!m.matches()) return null;
        Integer seg = duracao(m.group("d"));
        if (seg == null) return "Não entendi a duração. Exemplo: \"timer de 5 minutos\".";
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seg)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (!abrir(i)) return "Não achei um app de relógio para o timer.";
        int h = seg / 3600, mi = (seg % 3600) / 60, s = seg % 60;
        StringBuilder sb = new StringBuilder("Timer de");
        if (h > 0) sb.append(' ').append(h).append(" h");
        if (mi > 0) sb.append(' ').append(mi).append(" min");
        if (s > 0) sb.append(' ').append(s).append(" s");
        return sb.append(" iniciado.").toString();
    }

    // ================================================================ notas e ideias
    private static final Pattern IDEIA = p("^((anota|anote|anotar|salva|salve|guarda|guarde) (uma |essa |a )?ideia|ideia|"
            + "tive uma ideia|nova ideia|minha ideia)( que)? ?:? (?<t>.+)$");
    private static final Pattern NOTA = p("^(anota|anote|anotar|nota|(cria|crie|criar|salva|salve|faz|faca) uma nota)"
            + "( ai| isso| (nas|na) (minhas )?notas| no bloco( de notas)?)?( que)? ?:? (?<t>.+)$");
    private static final Pattern LER_NOTAS = p("^((le|ler|leia|mostra|mostre|fala|quais sao|quais) (as )?(minhas )?(ultimas )?notas"
            + "|o que (eu )?anotei)$");
    private static final Pattern LER_IDEIAS = p("^((le|ler|leia|mostra|mostre|fala|quais sao|quais) (as )?(minhas )?(ultimas )?ideias"
            + "( (de hoje|dessa semana|desta semana|da semana))?)$");
    private static final Pattern APAGAR_NOTA = p("^(apaga|apague|apagar|deleta|delete|remove|remova|exclui|exclua) "
            + "(a )?ultima (?<tipo>nota|ideia)$");

    private String notas() {
        Notas n = new Notas(ctx);
        Matcher m;
        if ((m = IDEIA.matcher(texto)).matches()) {
            String t = trecho(m, "t");
            n.adicionar(Notas.IDEIA, t);
            return "💡 Ideia anotada: " + t;
        }
        if ((m = NOTA.matcher(texto)).matches()) {
            String t = trecho(m, "t");
            n.adicionar(Notas.NOTA, t);
            return "📝 Anotado: " + t;
        }
        if (LER_NOTAS.matcher(texto).matches()) return listarNotas(n.doTipo(Notas.NOTA), "notas", "nota");
        if ((m = LER_IDEIAS.matcher(texto)).matches()) {
            List<Notas.Item> ideias = n.doTipo(Notas.IDEIA);
            if (texto.contains("semana") || texto.contains("hoje")) {
                long limite = System.currentTimeMillis() - (texto.contains("hoje") ? 24L : 7L * 24) * 3600 * 1000;
                List<Notas.Item> recentes = new ArrayList<>();
                for (Notas.Item it : ideias) if (it.quando >= limite) recentes.add(it);
                ideias = recentes;
            }
            return listarNotas(ideias, "ideias", "ideia");
        }
        if ((m = APAGAR_NOTA.matcher(texto)).matches()) {
            String tipo = m.group("tipo").equals("ideia") ? Notas.IDEIA : Notas.NOTA;
            String t = n.apagarUltima(tipo);
            return t == null ? "Não tem " + m.group("tipo") + " para apagar." : "Apaguei: " + t;
        }
        return null;
    }

    private static String listarNotas(List<Notas.Item> itens, String plural, String singular) {
        if (itens.isEmpty()) return "Você ainda não tem " + plural + " anotadas.";
        StringBuilder sb = new StringBuilder();
        int ini = Math.max(0, itens.size() - 5);
        sb.append(itens.size() == 1 ? "Você tem 1 " + singular : "Você tem " + itens.size() + " " + plural)
          .append(itens.size() > 5 ? ". As últimas 5:\n" : ":\n");
        for (int i = itens.size() - 1; i >= ini; i--) sb.append("• ").append(itens.get(i).texto).append('\n');
        return sb.toString().trim();
    }

    // ================================================================ agenda
    private static final Pattern AGENDA_VER = p("^(o que (eu )?tenho|qual (e )?(a )?minha agenda|minha agenda|meus compromissos|"
            + "(tenho|eu tenho) (algum )?compromisso|agenda)( (pra|para|de|na|no))? ?(?<q>hoje|amanha|depois de amanha|"
            + "essa semana|esta semana|semana)?$");
    private static final Pattern AGENDA_CRIAR = p("^(marca|marcar|marque|agenda|agendar|agende|cria (um )?evento|criar (um )?evento|"
            + "(anota|coloca|coloque|poe|bota|adiciona|adicione|salva|salve) (isso )?na (minha )?agenda|lembra que (eu )?tenho)"
            + "( (um|uma))?:? (?<r>.+)$");

    private String agenda() {
        Matcher m;
        if ((m = AGENDA_VER.matcher(texto)).matches() && !texto.equals("agenda")) {
            String falta = faltaPermissao("ver sua agenda", Manifest.permission.READ_CALENDAR);
            if (falta != null) return falta;
            String q = m.group("q") == null ? "hoje" : m.group("q");
            java.util.Calendar de = java.util.Calendar.getInstance();
            de.set(java.util.Calendar.HOUR_OF_DAY, 0);
            de.set(java.util.Calendar.MINUTE, 0);
            de.set(java.util.Calendar.SECOND, 0);
            int dias = 1;
            String nome = "hoje";
            if (q.equals("amanha")) { de.add(java.util.Calendar.DAY_OF_MONTH, 1); nome = "amanhã"; }
            else if (q.equals("depois de amanha")) { de.add(java.util.Calendar.DAY_OF_MONTH, 2); nome = "depois de amanhã"; }
            else if (q.contains("semana")) { dias = 7; nome = "nos próximos 7 dias"; }
            java.util.Calendar ate = (java.util.Calendar) de.clone();
            ate.add(java.util.Calendar.DAY_OF_MONTH, dias);
            List<String> eventos = new Agenda(ctx).listar(de, ate);
            if (eventos.isEmpty()) return "Você não tem nada na agenda " + nome + ".";
            return "Sua agenda " + nome + ":\n• " + String.join("\n• ", eventos);
        }
        if ((m = AGENDA_CRIAR.matcher(texto)).matches()
                && !m.group("r").matches("^(o |um |uma )?(alarme|despertador|timer|temporizador)\\b.*")) {
            int ini = m.start("r");
            Agenda.Evento e = Agenda.interpretar(texto.substring(ini), original.substring(ini), java.util.Calendar.getInstance());
            if (e == null) return "Para quando? Exemplo: \"marca reunião sexta às 15h\".";
            String falta = faltaPermissao("mexer na sua agenda", Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR);
            if (falta != null) return falta;
            if (!new Agenda(ctx).criar(e)) return "Não achei um calendário onde eu possa salvar.";
            return "📅 Marquei \"" + e.titulo + "\" para " + Agenda.descrever(e) + ".";
        }
        return null;
    }

    // ================================================================ contatos
    /** [nome, número] do contato, ou null. Se precisar de permissão, pede e devolve null com aviso em `avisoContato`. */
    private String avisoContato;

    private static final Map<String, String[]> APELIDOS_FAMILIA = new java.util.HashMap<>();
    static {
        String[] mae = {"mae", "mamae", "mainha", "mamis", "mom", "mother", "mama", "minha mae"};
        String[] pai = {"pai", "papai", "painho", "dad", "father", "papa", "meu pai"};
        String[] vo = {"vo", "vovo", "vozinha", "avo"};
        for (String[] g : new String[][]{mae, pai, vo}) for (String n : g) APELIDOS_FAMILIA.put(n, g);
    }

    private String[] contato(String alvo) {
        avisoContato = null;
        boolean variacao = alvo.startsWith("~");
        alvo = alvo.replace("~", "");
        alvo = alvo.replaceFirst("(?iu)^((o|a|os|as) )?((meu|minha|meus|minhas) )?", "");
        String digitos = alvo.replaceAll("\\D", "");
        if (digitos.length() >= 8 && !normalizar(alvo).matches(".*[a-z].*")) return new String[]{alvo, alvo};
        String falta = faltaPermissao("ler seus contatos", Manifest.permission.READ_CONTACTS);
        if (falta != null) {
            avisoContato = falta;
            return null;
        }
        String[] pedidas = normalizar(alvo).split(" ");
        List<String[]> achados = new ArrayList<>();
        Cursor c = ctx.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null);
        if (c != null) {
            List<String> vistos = new ArrayList<>();
            while (c.moveToNext()) {
                String nome = c.getString(0), num = c.getString(1);
                if (nome == null || num == null) continue;
                String[] pal = normalizar(nome).split(" ");
                boolean ok = true;
                for (String pp : pedidas) {
                    boolean tem = false;
                    for (String pc : pal) if (pc.startsWith(pp)) { tem = true; break; }
                    if (!tem) { ok = false; break; }
                }
                String d = num.replaceAll("\\D", "");
                if (ok && !vistos.contains(d)) { vistos.add(d); achados.add(new String[]{nome, num}); }
            }
            c.close();
        }
        if (achados.isEmpty()) {
            // "mãe" pode estar salva como "Mamãe", "Mainha", "Mom"...
            String[] outros = APELIDOS_FAMILIA.get(normalizar(alvo));
            if (outros != null && !variacao) {
                for (String o : outros) {
                    String[] r = contato("~" + o);
                    if (r != null) return r;
                }
            }
            avisoContato = "Não achei \"" + alvo + "\" nos contatos.";
            return null;
        }
        if (achados.size() > 1) {
            // se um nome bate exatamente, usa ele
            for (String[] a : achados) if (normalizar(a[0]).equals(normalizar(alvo))) return a;
            StringBuilder sb = new StringBuilder("Achei mais de um contato: ");
            for (int i = 0; i < Math.min(4, achados.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(achados.get(i)[0]);
            }
            avisoContato = sb.append(". Diga o nome completo.").toString();
            return null;
        }
        return achados.get(0);
    }

    // ================================================================ chamada no WhatsApp
    private static final Pattern CHAMADA_WPP = p("^(liga|ligar|ligue|chama|chamar|telefona|telefonar|faz|faca|fazer|"
            + "inicia|iniciar|da) ?(uma )?(ligacao|chamada|videochamada|video chamada)?(?<video> de video)? "
            + "((para|pra|pro|com|ao|a|o) )?(?<alvo>.+?) (no|pelo|por) (whatsapp|zap|whats|wpp)$"
            + "|^(?<v2>videochamada|video chamada|chamada de video) ((para|pra|pro|com|ao|a|o) )?(?<alvo2>.+?)"
            + "( (no|pelo|por) (whatsapp|zap|whats|wpp))?$");
    private static final String MIME_VOZ = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call";
    private static final String MIME_VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.video.call";

    private String chamadaWhatsapp() {
        Matcher m = CHAMADA_WPP.matcher(texto);
        if (!m.matches()) return null;
        boolean video = m.group("video") != null || m.group("v2") != null || texto.contains("video");
        String alvo = m.start("alvo") >= 0 ? trecho(m, "alvo") : trecho(m, "alvo2");
        alvo = alvo.replaceFirst("(?iu)^((o|a|os|as) )?((meu|minha|meus|minhas) )?", "");
        String falta = faltaPermissao("ler seus contatos", Manifest.permission.READ_CONTACTS);
        if (falta != null) return falta;
        if (!instalado("com.whatsapp")) return "O WhatsApp não está instalado.";
        String mime = video ? MIME_VIDEO : MIME_VOZ;
        String[] pedidas = normalizar(alvo).split(" ");
        long idAchado = -1;
        String nomeAchado = null;
        int achados = 0;
        try (Cursor c = ctx.getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                new String[]{ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME},
                ContactsContract.Data.MIMETYPE + "=?", new String[]{mime}, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String nome = c.getString(1);
                    if (nome == null) continue;
                    String[] pal = normalizar(nome).split(" ");
                    boolean ok = true;
                    for (String pp : pedidas) {
                        boolean tem = false;
                        for (String pc : pal) if (pc.startsWith(pp)) { tem = true; break; }
                        if (!tem) { ok = false; break; }
                    }
                    if (!ok) continue;
                    if (normalizar(nome).equals(normalizar(alvo))) { idAchado = c.getLong(0); nomeAchado = nome; achados = 1; break; }
                    achados++;
                    if (idAchado < 0) { idAchado = c.getLong(0); nomeAchado = nome; }
                }
            }
        }
        if (idAchado < 0) return "Não achei \"" + alvo + "\" nos contatos do WhatsApp.";
        if (achados > 1) return "Achei mais de um contato com \"" + alvo + "\" no WhatsApp. Diga o nome completo.";
        final Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(android.content.ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, idAchado), mime)
                .setPackage("com.whatsapp");
        final String nome = nomeAchado;
        acaoPendente = () -> {
            if (!abrir(i)) abrir(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/")));
        };
        if (!new Config(ctx).confirmarLigacao()) {
            Runnable ligar = acaoPendente;
            acaoPendente = null;
            ligar.run();
            return (video ? "Chamada de vídeo para " : "Ligando para ") + nome + " no WhatsApp.";
        }
        perguntaPendente = (video ? "Chamada de vídeo para " : "Ligar pra ") + nome + "?";
        return perguntaPendente;
    }

    // ================================================================ ligação
    private static final Pattern LIGACAO = p("^(?<v>liga|ligar|ligue|telefona|telefonar|telefone|disca|discar|"
            + "faz uma ligacao|fazer uma ligacao|faca uma ligacao) (?<prep>(para|pra|pro|pros|pras|ao) )?(o |a )?(?<alvo>.+)$");

    private String ligacao() {
        Matcher m = LIGACAO.matcher(texto);
        if (!m.matches()) return null;
        if (m.group("prep") == null && !m.group("alvo").matches(".*\\d{4}.*") && m.group("v").startsWith("lig")) return null;
        String[] c = contato(trecho(m, "alvo"));
        if (c == null) return avisoContato;
        String tel = c[1].replaceAll("[^\\d+]", "");
        abrir(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(tel))));
        return "Abri o discador com o número de " + c[0] + ". Toque em ligar.";
    }

    // ================================================================ WhatsApp
    private static final Pattern WHATSAPP = p("^(manda|mandar|mande|envia|enviar|envie|escreve|escrever|escreva) (uma |um )?"
            + "(mensagem|msg|zap|whats|whatsapp|wpp|recado) ((no|pelo) (whatsapp|zap|whats|wpp) )?(para|pra|pro|ao|a) "
            + "(?<alvo>.+?)( ?:| dizendo| falando| escrito| com o texto| que) (?<msg>.+)$");

    private String whatsapp() {
        Matcher m = WHATSAPP.matcher(texto);
        if (!m.matches()) return null;
        String[] c = contato(trecho(m, "alvo"));
        if (c == null) return avisoContato;
        String num = c[1].replaceAll("\\D", "");
        if ((num.length() == 10 || num.length() == 11) && !num.startsWith("55")) num = "55" + num;
        String url = "https://wa.me/" + num + "?text=" + Uri.encode(trecho(m, "msg"));
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (instalado("com.whatsapp")) i.setPackage("com.whatsapp");
        abrir(i);
        return "Abri a conversa com " + c[0] + " com a mensagem pronta. Confira e toque em enviar.";
    }

    // ================================================================ pesquisas e Maps
    private static final String BUSCA = "(pesquisa|pesquisar|pesquise|procura|procurar|procure|busca|buscar|busque)";
    private static final Pattern YOUTUBE = p("^(" + BUSCA + "|toca|tocar|toque|coloca|colocar|coloque|bota|botar|poe|assistir|ver) "
            + "(o |a )?(?<q>.+?) no (youtube|yt)$|^(" + BUSCA + " no (youtube|yt)|youtube|yt) (?<q2>.+)$");
    private static final Pattern GOOGLE = p("^(" + BUSCA + "|googla|googlar|joga no google) (no google )?(sobre |por )?(?<q>.+?)( no google)?$"
            + "|^google (?<q2>.+)$");
    private static final Pattern NAVEGAR = p("^(navega|navegar|navegue|me leva|me leve|tracar rota|traca rota|rota|como (eu )?chego|"
            + "como chegar) (ate|para|pra|pro|em|no|na|a|ao) ((o|a|os|as) )?(?<d>.+)$");
    private static final Pattern MAPA = p("^(onde fica|onde e|cade|mostra no mapa|mostrar no mapa) ((o|a|os|as) )?(?<q>.+)$");

    private String grupo(Matcher m, String a, String b) {
        return m.start(a) >= 0 ? trecho(m, a) : trecho(m, b);
    }

    private String youtube() {
        Matcher m = YOUTUBE.matcher(texto);
        if (!m.matches()) return null;
        String q = grupo(m, "q", "q2");
        Intent i = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=" + enc(q)));
        if (instalado("com.google.android.youtube")) i.setPackage("com.google.android.youtube");
        abrir(i);
        return "Pesquisando \"" + q + "\" no YouTube.";
    }

    private static final Pattern SPOTIFY = p("^(toca|toque|tocar|coloca|coloque|colocar|poe|por|bota|bote|botar|play|escutar|ouvir) "
            + "((a|o|as|os|uma|um) )?((musica|musicas|playlist|album|som) )?((de|do|da|dos|das) )?(?<q>.+?)(?<sp> no spotify)?$");

    // ================================================================ Spotify: continuar e minhas playlists
    private static final Pattern RETOMAR = p("^(toca|toque|tocar|coloca|coloque|continua|continue|continuar|volta|volte|"
            + "retoma|retome|bota|bote|poe|voltar)( a tocar)?( (a|o|as|os|minha|meu|minhas|meus|aquela|aquele))? ?"
            + "(playlist|musica|musicas|som|album|spotify|lista)?( (que|q) (eu )?(estava|tava|to|estou|tive) (ouvindo|escutando)"
            + "| de onde (eu )?parei| onde (eu )?parei| que parei| de antes| anterior)( no spotify)?$");
    private static final Pattern MINHA_PLAYLIST = p("^(toca|toque|tocar|coloca|coloque|poe|bota|bote|escutar|ouvir|abre|abra)"
            + "( (a|o))?( minha)? playlist (?<q>.+?)( (do|desde o) (comeco|inicio))?( no spotify)?$");

    private String spotifyEspecial() {
        if (RETOMAR.matcher(texto).matches()) return retomarSpotify();
        Matcher m = MINHA_PLAYLIST.matcher(texto);
        if (!m.matches() || !instalado("com.spotify.music")) return null;
        String q = trecho(m, "q")
                .replaceFirst("(?iu)^(do|da|de|dos|das|chamada|que se chama)\\s+", "")
                .replaceFirst("(?iu)\\s+((na|da|em|que (esta|ta) na) (minha )?biblioteca|no spotify|do spotify)$", "").trim();
        if (q.isEmpty()) return null;
        // vai em Sua Biblioteca, acha a playlist e dá play (pela tela, com a acessibilidade)
        if (CleitinService.get() == null) return "Para achar sua playlist preciso da acessibilidade ativa.";
        emSegundoPlano(() -> SpotifyAuto.tocarMinhaPlaylist(ctx, q));
        abriuAlgo = true;
        return "Procurando a playlist \"" + q + "\" na sua biblioteca…";
    }

    /** Continua de onde parou: o botão "play" vai para o último app de música (o Spotify lembra a playlist e a música). */
    private String retomarSpotify() {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        Runnable play = () -> {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY));
        };
        Intent abrirSpotify = ctx.getPackageManager().getLaunchIntentForPackage("com.spotify.music");
        if (abrirSpotify != null) {
            abrir(abrirSpotify); // com o Spotify aberto, o "play" vai certo para ele
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(play, 2500);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (!am.isMusicActive()) play.run(); // segunda tentativa, se o Spotify demorou a abrir
            }, 5000);
        } else {
            play.run();
        }
        return "Continuando de onde você parou.";
    }

    // ================================================================ livros em PDF (Acrobat)
    private static final Pattern LIVRO = p("^(abre|abra|abrir|abri|mostra|mostre)( (o|no|a|na))? "
            + "((acrobat|adobe( acrobat)?( reader)?|leitor de pdf)( (e|com))?( (o|no|a|na))? )?"
            + "(livro|pdf|arquivo|apostila|documento)( (de|do|da|dos|das|chamado|sobre))? (?<livro>.+?)"
            + "( (no|na|em|pelo|pela|ate o|ate a) (?<tipo>capitulo|parte|secao|topico|assunto|pagina|unidade)"
            + "( (que fala|que trata|que explica|onde fala|que ensina|sobre)( (de|do|da|dos|das|sobre))?| (de|do|da|dos|das|sobre))? "
            + "(?<cap>.+))?$");

    private String livro() {
        Matcher m = LIVRO.matcher(texto);
        if (!m.matches()) return null;
        String livro = trecho(m, "livro");
        String cap = m.group("cap") == null ? "" : trecho(m, "cap");
        String tipo = m.group("tipo") == null ? "" : m.group("tipo");
        int pagina = -1;
        if (!cap.isEmpty() && (tipo.equals("pagina") || tipo.equals("capitulo") || tipo.equals("unidade"))) {
            Integer n = numero(cap);
            if (n != null) {
                if (tipo.equals("pagina")) { pagina = n; cap = ""; }
                else cap = String.valueOf(n);
            }
        }
        if (!Livros.temAcessoAosArquivos()) {
            Livros.pedirAcessoAosArquivos(ctx);
            return "Para achar seus livros, preciso de acesso aos arquivos. Ative \"Permitir acesso a todos os arquivos\" "
                    + "para o CleitinAI na tela que abri e peça de novo.";
        }
        final String c = cap;
        final int pg = pagina;
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> Livros.abrir(ctx, livro, c, pg, txt -> ui.post(() ->
                Teste.avisar(ctx, "Cleitin: " + txt, android.widget.Toast.LENGTH_LONG).show())),
                "cleitin-livro").start();
        abriuAlgo = true;
        return "Procurando o livro \"" + livro + "\"" + (c.isEmpty() ? "" : ", capítulo de " + c) + "…";
    }

    // ================================================================ baixar app (Play Store)
    private static final Pattern BAIXAR_APP = p("^(baixa|baixar|baixe|instala|instalar|instale|pega|pegar|coloca|coloque|poe)"
            + "( pra mim)?( o| a| um| uma)?( (app|aplicativo|jogo))?( (do|da|de|chamado))? (?<q>.+?)( (da|na|pela) (play store|loja))?$");

    private String baixarApp() {
        Matcher m = BAIXAR_APP.matcher(texto);
        if (!m.matches()) return null;
        String q = trecho(m, "q");
        // "coloca/põe X" sem dizer "app" é outra coisa (música, alarme...): só aceita se disse app/baixa/instala
        if (texto.matches("^(pega|pegar|coloca|coloque|poe) .*") && !texto.matches("^\\S+( pra mim)?( o| a| um| uma)? (app|aplicativo|jogo) .*")) return null;
        if (q.isEmpty() || q.matches("(musica|video|foto|arquivo|pdf|livro).*")) return null;
        if (!instalado("com.android.vending")) return "Não achei a Play Store neste celular.";
        if (CleitinService.get() == null) return "Para instalar preciso da acessibilidade ativa.";
        emSegundoPlano(() -> LojaAuto.instalar(ctx, q));
        abriuAlgo = true;
        return "Procurando \"" + q + "\" na Play Store…";
    }

    // ================================================================ câmera
    private static final Pattern CAMERA = p("^(?<o>tira (uma )?foto|tira (uma )?selfie|grava (um )?video|abre (a )?camera( frontal| de selfie)?|"
            + "camera( frontal)?|selfie)$");

    private String camera() {
        Matcher m = CAMERA.matcher(texto);
        if (!m.matches()) return null;
        String o = m.group("o");
        boolean video = o.contains("video");
        boolean frente = o.contains("selfie") || o.contains("frontal");
        Intent i = new Intent(video ? android.provider.MediaStore.INTENT_ACTION_VIDEO_CAMERA
                : android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        if (frente) {
            i.putExtra("android.intent.extras.CAMERA_FACING", 1)
             .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
             .putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        }
        if (!abrir(i)) return "Não consegui abrir a câmera.";
        return video ? "Câmera de vídeo aberta." : frente ? "Câmera de selfie aberta." : "Câmera aberta.";
    }

    // ================================================================ tradutor
    private static final String IDIOMAS = "(?<l>ingles|espanhol|frances|italiano|alemao|japones|chines|coreano|russo|portugues|"
            + "arabe|holandes|hebraico|hindi|turco|grego|polones|latim|esperanto)";
    private static final Pattern TRADUZ = p("^(traduz|traduza|traduzir|traducao de|tradua)( ai| pra mim)?:? (?<t>.+?) "
            + "(para|pro|pra|em|no) (o )?" + IDIOMAS + "$");
    private static final Pattern COMO_DIZ = p("^como (e que )?(se )?(diz|fala|escreve|falo|digo|escrevo) (?<t>.+?) em " + IDIOMAS + "$");
    private static final Map<String, String> COD_IDIOMA = new HashMap<>();
    static {
        String[][] c = {{"ingles", "en"}, {"espanhol", "es"}, {"frances", "fr"}, {"italiano", "it"}, {"alemao", "de"},
                {"japones", "ja"}, {"chines", "zh-CN"}, {"coreano", "ko"}, {"russo", "ru"}, {"portugues", "pt"},
                {"arabe", "ar"}, {"holandes", "nl"}, {"hebraico", "iw"}, {"hindi", "hi"}, {"turco", "tr"}, {"grego", "el"},
                {"polones", "pl"}, {"latim", "la"}, {"esperanto", "eo"}};
        for (String[] x : c) COD_IDIOMA.put(x[0], x[1]);
    }

    private String traduzir() {
        Matcher m = TRADUZ.matcher(texto);
        if (!m.matches()) { m = COMO_DIZ.matcher(texto); if (!m.matches()) return null; }
        String t = trecho(m, "t").replaceAll("^[\"“']|[\"”']$", "");
        String l = m.group("l");
        Uri u = Uri.parse("https://translate.google.com/?sl=auto&tl=" + COD_IDIOMA.get(l) + "&op=translate&text=" + Uri.encode(t));
        Intent i = new Intent(Intent.ACTION_VIEW, u);
        if (instalado("com.google.android.apps.translate")) {
            Intent app = new Intent(Intent.ACTION_VIEW, u).setPackage("com.google.android.apps.translate");
            if (abrir(app)) return "Traduzindo \"" + t + "\" para " + l + ".";
        }
        if (abrir(i)) return "Traduzindo \"" + t + "\" para " + l + ".";
        return "Não consegui abrir o tradutor.";
    }

    // ================================================================ tela atual (sem IA)
    private static final String LETRAS = "(?<letra>[a-z]|a|be|ce|de|e|efe|ge|aga|i|jota|ca|ka|ele|eme|ene|o|pe|que|quê|erre|"
            + "esse|te|u|ve|dabliu|xis|ipsilon|ze)";
    private static final Pattern IR_LETRA = p("^(vai|va|ir|desce|desca|descer|sobe|suba|rola|role|rolar|procura|procure|"
            + "acha|ache|me leva|leva|pula|pule|passa)( (ate|pra|para|pras|pros|nas|nos|na|no|as|os|a|o|em))*"
            + "( (musicas|musica|itens|item|nomes|contatos|videos|arquivos|livros|coisas))?"
            + "( (que comecam|que comeca|comecando|comecadas|com|da|de|na|pela|em))*( (a )?letra)? " + LETRAS + "$");
    private static final Pattern IR_NOME = p("^(desce|desca|descer|sobe|suba|rola|role|rolar|vai|va)( a lista| a tela)? ate "
            + "((a|o) )?((musica|video|contato|item|parte) )?(?<nome>.+?)$");
    private static final Pattern ACHAR_NA_TELA = p("^(procura|procure|acha|ache|encontra|encontre)( (a|o))? (?<nome>.+?) "
            + "(na|nessa|nesta|da) (tela|lista|playlist|pagina)$");
    private static final Pattern TOPO = p("^(vai|volta|volte|sobe|suba|rola|role)( (pro|para o|ao|pra|ate o))? "
            + "(topo|comeco da (lista|tela|playlist|pagina)|inicio da (lista|tela|playlist|pagina))$");
    private static final Pattern FIM = p("^(vai|desce|desca|rola|role)( (pro|para o|ao|pra|ate o))? (fim|final)"
            + "( da (lista|tela|playlist|pagina))?$");
    private static final Pattern DESCER = p("^(desce|desca|descer|rola|role|rolar)( (a tela|a lista|um pouco|mais))?"
            + "( (pra|para) baixo)?$");
    private static final Pattern SUBIR = p("^((sobe|suba|subir)( (a tela|a lista|um pouco|mais))?|(rola|role|rolar) (pra|para) cima)$");

    private static final Map<String, String> NOME_LETRA = new HashMap<>();
    static {
        String[][] l = {{"be", "b"}, {"ce", "c"}, {"de", "d"}, {"efe", "f"}, {"ge", "g"}, {"aga", "h"}, {"jota", "j"},
                {"ca", "k"}, {"ka", "k"}, {"ele", "l"}, {"eme", "m"}, {"ene", "n"}, {"pe", "p"}, {"que", "q"},
                {"erre", "r"}, {"esse", "s"}, {"te", "t"}, {"ve", "v"}, {"dabliu", "w"}, {"xis", "x"}, {"ipsilon", "y"},
                {"ze", "z"}};
        for (String[] x : l) NOME_LETRA.put(x[0], x[1]);
    }

    private String tela() {
        CleitinService s = CleitinService.get();
        Matcher m;
        if (DESCER.matcher(texto).matches() || SUBIR.matcher(texto).matches()) {
            if (s == null) return "Para rolar a tela preciso da acessibilidade ativa.";
            boolean baixo = DESCER.matcher(texto).matches();
            return s.rolar(baixo ? "baixo" : "cima") ? (baixo ? "Desci." : "Subi.") : "Não consegui rolar esta tela.";
        }
        if (TOPO.matcher(texto).matches() || FIM.matcher(texto).matches()) {
            if (s == null) return "Para rolar a tela preciso da acessibilidade ativa.";
            boolean topo = TOPO.matcher(texto).matches();
            emSegundoPlano(() -> s.rolarTudo(topo ? "cima" : "baixo") ? (topo ? "Cheguei ao topo." : "Cheguei ao fim.")
                    : "Não achei uma lista para rolar.");
            return topo ? "Indo para o topo…" : "Indo para o fim…";
        }
        String letra = null, nome = null;
        if ((m = IR_LETRA.matcher(texto)).matches()) {
            letra = m.group("letra");
            letra = NOME_LETRA.getOrDefault(letra, letra.substring(0, 1));
        } else if ((m = IR_NOME.matcher(texto)).matches()) {
            nome = trecho(m, "nome");
        } else if ((m = ACHAR_NA_TELA.matcher(texto)).matches()) {
            nome = trecho(m, "nome");
        } else {
            return null;
        }
        if (s == null) return "Para mexer na tela preciso da acessibilidade ativa.";
        final String l = letra, n = nome == null ? null : normalizar(nome);
        if (l != null) {
            emSegundoPlano(() -> s.rolarAte(t -> t.startsWith(l), "na letra " + l.toUpperCase()));
            return "Procurando os itens com a letra " + l.toUpperCase() + "…";
        }
        final String nomeDito = nome;
        emSegundoPlano(() -> s.rolarAte(t -> t.contains(n), "em \"" + nomeDito + "\""));
        return "Procurando \"" + nome + "\" na lista…";
    }

    /** Roda uma tarefa demorada de tela e mostra o resultado num aviso. */
    private void emSegundoPlano(java.util.concurrent.Callable<String> tarefa) {
        new Thread(() -> {
            String r;
            try { r = tarefa.call(); } catch (Exception e) { r = "Deu erro: " + e.getMessage(); }
            String fr = r;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    Teste.avisar(ctx, "Cleitin: " + fr, android.widget.Toast.LENGTH_LONG).show());
        }, "cleitin-tela").start();
    }

    private String spotify() {
        Matcher m = SPOTIFY.matcher(texto);
        if (!m.matches()) return null;
        boolean pediuSpotify = m.group("sp") != null;
        if (!pediuSpotify && !instalado("com.spotify.music")) return null;
        String q = trecho(m, "q");
        if (q.isEmpty()) return null;
        Intent i = new Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH")
                .putExtra(android.app.SearchManager.QUERY, q)
                .putExtra("android.intent.extra.focus", "vnd.android.cursor.item/*")
                .setPackage("com.spotify.music");
        if (abrir(i)) return "Tocando \"" + q + "\" no Spotify.";
        Intent busca = new Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q)));
        if (abrir(busca)) return "Abri a busca de \"" + q + "\" no Spotify. Toque no resultado para ouvir.";
        return "O Spotify não está instalado.";
    }

    private String google() {
        Matcher m = GOOGLE.matcher(texto);
        if (!m.matches()) return null;
        String q = grupo(m, "q", "q2");
        Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", q);
        if (!abrir(i)) abrir(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + enc(q))));
        return "Pesquisando \"" + q + "\" no Google.";
    }

    private String maps() {
        Matcher m = NAVEGAR.matcher(texto);
        if (m.matches()) {
            String d = trecho(m, "d");
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)));
            if (instalado("com.google.android.apps.maps")) i.setPackage("com.google.android.apps.maps");
            abrir(i);
            return "Navegando até " + d + ".";
        }
        m = MAPA.matcher(texto);
        if (m.matches()) {
            String q = trecho(m, "q");
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)));
            abrir(i);
            return "Mostrando " + q + " no mapa.";
        }
        return null;
    }

    // ================================================================ recursos (painéis)
    private static final Pattern RECURSO = p("^(?<v>liga|ligar|ligue|ativa|ativar|ative|habilita|habilitar|desliga|desligar|"
            + "desligue|desativa|desativar|desative|desabilita|desabilitar) (o |a |os )?(?<r>.+)$");

    private String recurso() {
        Matcher m = RECURSO.matcher(texto);
        if (!m.matches()) return null;
        String r = m.group("r").replaceAll(" (do celular|do telefone|por favor|pfv)$", "");
        String acao;
        String nome;
        if (r.matches("wi-?fi|wi fi|wireless")) {
            nome = "Wi-Fi";
            acao = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS;
        } else if (r.matches("internet|dados( moveis)?")) {
            nome = "internet";
            acao = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY : Settings.ACTION_DATA_ROAMING_SETTINGS;
        } else if (r.matches("bluetooth|blutu")) {
            nome = "Bluetooth";
            acao = Settings.ACTION_BLUETOOTH_SETTINGS;
        } else if (r.matches("nfc")) {
            nome = "NFC";
            acao = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_NFC : Settings.ACTION_NFC_SETTINGS;
        } else if (r.matches("modo (de )?aviao|aviao")) {
            nome = "modo avião";
            acao = Settings.ACTION_AIRPLANE_MODE_SETTINGS;
        } else if (r.matches("localizacao|gps")) {
            nome = "localização";
            acao = Settings.ACTION_LOCATION_SOURCE_SETTINGS;
        } else if (r.matches("modo escuro|tema escuro|dark mode|modo noturno")) {
            nome = "modo escuro";
            acao = Settings.ACTION_DISPLAY_SETTINGS;
        } else if (r.matches("(modo )?nao perturbe|(modo )?nao perturbar")) {
            nome = "não perturbe";
            acao = "android.settings.ZEN_MODE_SETTINGS";
        } else if (r.matches("roteador|hotspot|ponto de acesso")) {
            nome = "roteador";
            acao = "android.settings.TETHER_SETTINGS";
        } else if (r.matches("rotacao( automatica)?|girar (a )?tela")) {
            CleitinService s = CleitinService.get();
            if (s != null) { s.ajustesRapidos(); return "Abri os ajustes rápidos: toque em \"Rotação automática\"."; }
            nome = "rotação";
            acao = Settings.ACTION_DISPLAY_SETTINGS;
        } else {
            return null;
        }
        abrir(new Intent(acao));
        return "Abri " + nome + ": o Android não deixa apps ligarem isso sozinhos, então toque no botão para "
                + (m.group("v").startsWith("des") ? "desligar." : "ligar.");
    }

    // ================================================================ possessivos
    private static final Pattern POSSESSIVO = p("^((o|a|os|as) )?(meu|minha|meus|minhas|seu|sua|seus|suas) ");

    /** "meu whatsapp" -> "whatsapp", "as minhas notificacoes" -> "notificacoes" */
    static String semPossessivo(String alvo) {
        return POSSESSIVO.matcher(alvo.trim()).replaceFirst("").trim();
    }

    // ================================================================ configurações
    private static final LinkedHashMap<String, String> TOPICOS = new LinkedHashMap<>();
    static {
        TOPICOS.put("wi-?fi|wi fi", Settings.ACTION_WIFI_SETTINGS);
        TOPICOS.put("bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS);
        TOPICOS.put("bateria|energia", Intent.ACTION_POWER_USAGE_SUMMARY);
        TOPICOS.put("tela|display", Settings.ACTION_DISPLAY_SETTINGS);
        TOPICOS.put("sons?( e vibracao)?|toques?", Settings.ACTION_SOUND_SETTINGS);
        TOPICOS.put("localizacao|gps", Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        TOPICOS.put("conexoes|redes?", Settings.ACTION_WIRELESS_SETTINGS);
        TOPICOS.put("modo (de )?aviao", Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        TOPICOS.put("dados moveis|uso de dados", Settings.ACTION_DATA_ROAMING_SETTINGS);
        TOPICOS.put("notificacoes", "android.settings.NOTIFICATION_SETTINGS");
        TOPICOS.put("aplicativos|apps", Settings.ACTION_APPLICATION_SETTINGS);
        TOPICOS.put("armazenamento|memoria", Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
        TOPICOS.put("data e hora|data|hora", Settings.ACTION_DATE_SETTINGS);
        TOPICOS.put("idiomas?( e teclado)?|teclado", Settings.ACTION_LOCALE_SETTINGS);
        TOPICOS.put("seguranca", Settings.ACTION_SECURITY_SETTINGS);
        TOPICOS.put("privacidade", Settings.ACTION_PRIVACY_SETTINGS);
        TOPICOS.put("acessibilidade", Settings.ACTION_ACCESSIBILITY_SETTINGS);
        TOPICOS.put("sobre o (telefone|celular|aparelho)|informacoes do (telefone|celular)", Settings.ACTION_DEVICE_INFO_SETTINGS);
        TOPICOS.put("nfc( e pagamentos?)?|pagamentos?", Settings.ACTION_NFC_SETTINGS);
        TOPICOS.put("opcoes do desenvolvedor|desenvolvedor", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        TOPICOS.put("contas|contas e backup|sincronizacao", Settings.ACTION_SYNC_SETTINGS);
        TOPICOS.put("papel de parede", "android.settings.WALLPAPER_SETTINGS");
        TOPICOS.put("configuracoes|config|ajustes", Settings.ACTION_SETTINGS);
    }

    private static final Pattern IR = p("^((abre|abrir|abra|vai|va|vamos|ir|entra|entrar|entre|acessa|acessar|mostra|mostrar)"
            + "( (as|os|a|o))?( (configuracoes|config|ajustes) e (vai|va|entra|entre|abre|abra))?"
            + "( (em|no|na|nos|nas|para|pra|pro|a|o|as|os))? )?"
            + "((a )?(tela|configuracoes|configuracao|config|ajustes|parte) (de|do|da|dos|das) )?(?<alvo>.+)$");

    private String configuracoes() {
        Matcher m = IR.matcher(texto);
        if (!m.matches()) return null;
        String alvo = semPossessivo(m.group("alvo"));
        for (Map.Entry<String, String> e : TOPICOS.entrySet()) {
            if (alvo.matches(e.getKey())) {
                if (!abrir(new Intent(e.getValue()))) abrir(new Intent(Settings.ACTION_SETTINGS));
                String nome = alvo.equals("configuracoes") || alvo.equals("config") || alvo.equals("ajustes")
                        ? "as configurações" : "as configurações de " + alvo;
                return "Abrindo " + nome + ".";
            }
        }
        return null;
    }

    // ================================================================ partes de apps (atalhos diretos)
    /** "abre o instagram e me mostra as mensagens", "mostra minhas mensagens do instagram" */
    private static final Pattern SECAO_COMPOSTA = p("^(abre|abrir|abra|entra|entrar|entre|vai|va|acessa|acessar)"
            + "( (no|na|o|a|meu|minha))* (?<app>[a-z0-9 ]+?) e( me)?( (mostra|mostre|mostrar|abre|abra|vai|va|entra|entre|"
            + "ve|ver|olha|olhar|le|ler|checa|checar|confere|conferir))?( (as|os|a|o|nas|nos|na|no|em|minhas|meus|minha|meu))* "
            + "(?<parte>.+)$");
    private static final Pattern SECAO_DIRETA = p("^(abre|abrir|abra|mostra|mostre|mostrar|ver|ve|vai|entra|olha|checa|confere)"
            + "( (as|os|a|o|nas|nos|na|no|em|minhas|meus|minha|meu))* (?<parte>.+?) (do|da|no|na) (?<app>[a-z0-9 ]+)$");

    private static final String[][] SECOES = {
            // app (regex), parte (regex), endereço, pacote, nome para a resposta
            {"instagram|insta", "mensagens?|directs?|dms?|conversas?|chats?|inbox", "instagram://direct-inbox",
                    "com.instagram.android", "as mensagens do Instagram"},
            {"instagram|insta", "camera|stories|story|storys", "instagram://story-camera",
                    "com.instagram.android", "a câmera de stories do Instagram"},
            {"youtube|yt", "inscricoes|inscritos|canais inscritos", "https://www.youtube.com/feed/subscriptions",
                    "com.google.android.youtube", "as inscrições do YouTube"},
            {"youtube|yt", "historico", "https://www.youtube.com/feed/history",
                    "com.google.android.youtube", "o histórico do YouTube"},
            {"youtube|yt", "shorts?", "https://www.youtube.com/shorts",
                    "com.google.android.youtube", "os Shorts do YouTube"},
            {"youtube|yt", "assistir mais tarde|ver mais tarde", "https://www.youtube.com/playlist?list=WL",
                    "com.google.android.youtube", "o Assistir mais tarde do YouTube"},
            {"spotify", "musicas curtidas|curtidas|favoritas|musicas favoritas", "spotify:collection:tracks",
                    "com.spotify.music", "suas músicas curtidas no Spotify"},
            {"spotify", "biblioteca|playlists|minhas playlists", "spotify:collection",
                    "com.spotify.music", "sua biblioteca do Spotify"},
    };

    private String secaoDeApp() {
        Matcher m = SECAO_COMPOSTA.matcher(texto);
        if (!m.matches()) {
            m = SECAO_DIRETA.matcher(texto);
            if (!m.matches()) return null;
        }
        String app = semPossessivo(m.group("app")).trim();
        String parte = m.group("parte").trim().replaceFirst("^(as|os|a|o|minhas|meus|minha|meu) ", "");
        for (String[] sec : SECOES) {
            if (app.matches(sec[0]) && parte.matches("(" + sec[1] + ")( (dele|dela|de lá|de la|la))?")) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(sec[2]));
                if (instalado(sec[3])) i.setPackage(sec[3]);
                if (!abrir(i)) {
                    Intent app2 = ctx.getPackageManager().getLaunchIntentForPackage(sec[3]);
                    if (app2 == null || !abrir(app2)) return "Não consegui abrir " + sec[4] + ".";
                }
                return "Abrindo " + sec[4] + ".";
            }
        }
        return null;
    }

    // ================================================================ fechar apps
    private static final Pattern FECHAR = p("^(fecha|fechar|feche|fecho|encerra|encerrar|encerre|mata|matar|mate|finaliza|"
            + "finalizar|finalize|sai|sair|saia|sai fora|some com|sumir com|tira)( (do|da|dos|das|o|a|os|as))? (?<alvo>.+)$");
    private static final Pattern ATUAL = p("^((a|essa|esta) )?tela( atual| aberta)?$|^isso( ai| aqui)?$|^aqui$|"
            + "^(esse|este|o) (app|aplicativo)( atual| aberto)?$|^(app|aplicativo) (atual|aberto)$|^(o )?que (esta|ta) aberto$|"
            + "^(essa|esta) (pagina|janela)$");
    private static final Pattern TUDO = p("^(tudo|todos|todas|todos os (apps|aplicativos)|os (apps|aplicativos)( abertos)?|"
            + "apps abertos|aplicativos abertos|todos os abertos|tudo que (esta|ta) aberto)$");

    private String fechar() {
        Matcher m = FECHAR.matcher(texto);
        if (!m.matches()) return null;
        String alvo = semPossessivo(m.group("alvo")).replaceFirst("^(app|aplicativo) ", "");
        CleitinService s = CleitinService.get();
        if (ATUAL.matcher(alvo).matches()) {
            if (s == null) return "Para fechar o app da tela preciso da acessibilidade ativa.";
            String pacote = s.pacoteAtual();
            if (pacote.isEmpty() || pacote.equals(ctx.getPackageName()) || pacote.contains("launcher")
                    || pacote.equals("com.android.systemui")) return "Não tem nenhum app aberto na tela agora.";
            s.inicio();
            SystemClock.sleep(500);
            android.app.ActivityManager am = (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            try { am.killBackgroundProcesses(pacote); } catch (Exception ignorado) { }
            return "Fechei o app que estava na tela.";
        }
        if (TUDO.matcher(alvo).matches()) {
            if (s == null) return "Para fechar tudo preciso da acessibilidade ativa.";
            return s.fecharTudo() ? "Fechei todos os apps." : "Abri os recentes, mas não achei o botão \"Fechar tudo\".";
        }
        String[] app = acharApp(alvo);
        if (app == null) return null;
        boolean naFrente = s != null && app[1].equals(s.pacoteAtual());
        if (naFrente) {
            s.inicio();
            SystemClock.sleep(500);
        }
        android.app.ActivityManager am = (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        try { am.killBackgroundProcesses(app[1]); } catch (Exception ignorado) { }
        return "Fechei o " + app[0] + ".";
    }

    // ================================================================ abrir app
    private static final Pattern ABRIR = p("^(abre|abrir|abra|abri|inicia|iniciar|inicie|executa|executar|roda|rodar|"
            + "entra|entrar|entre|vai|va|ir|acessa|acessar|acesse) ((no|na|em|nos|nas|para|pra|pro|o|a|os|as) )?"
            + "(app |aplicativo )?(?<alvo>.+)$");

    private String abrirApp() {
        Matcher m = ABRIR.matcher(texto);
        if (!m.matches()) return null;
        String alvo = semPossessivo(m.group("alvo"));
        alvo = alvo.replaceFirst("^(app|aplicativo) ", "");
        if (alvo.contains(" e ")) return null; // pedido composto: vai para o agente
        String[] app = acharApp(alvo);
        if (app == null) return null; // pode ser pedido composto: vai para o agente
        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(app[1]);
        if (i == null) return null;
        abrir(i);
        return "Abrindo " + app[0] + ".";
    }

    /** {nome visível, pacote} do app instalado cujo nome bate com o pedido. */
    public static String[] acharAppNoCelular(Context ctx, String nomePedido) {
        PackageManager pm = ctx.getPackageManager();
        for (String pacote : Entendedor.pacotesDe(nomePedido)) { // "bloco de notas" -> Samsung Notes etc.
            try {
                android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pacote, 0);
                if (pm.getLaunchIntentForPackage(pacote) != null) return new String[]{String.valueOf(pm.getApplicationLabel(ai)), pacote};
            } catch (PackageManager.NameNotFoundException ignorado) { }
        }
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> lista = pm.queryIntentActivities(i, 0);
        String alvo = normalizar(nomePedido);
        String compacto = alvo.replaceAll("[^a-z0-9]", "");
        String[] comeco = null, contem = null;
        for (ResolveInfo ri : lista) {
            String rotulo = String.valueOf(ri.loadLabel(pm));
            String pacote = ri.activityInfo.packageName;
            String n = normalizar(rotulo);
            String nc = n.replaceAll("[^a-z0-9]", "");
            if (n.equals(alvo) || nc.equals(compacto)) return new String[]{rotulo, pacote};
            if (comeco == null && n.startsWith(alvo + " ")) comeco = new String[]{rotulo, pacote};
            if (contem == null && compacto.length() >= 4 && nc.contains(compacto)) contem = new String[]{rotulo, pacote};
        }
        if (comeco != null) return comeco;
        if (contem != null) return contem;
        // erro de digitação: "whatsaap" -> WhatsApp (distância de edição pequena)
        if (compacto.length() < 4) return null;
        String[] melhor = null;
        int melhorDist = compacto.length() >= 7 ? 2 : 1;
        for (ResolveInfo ri : lista) {
            String rotulo = String.valueOf(ri.loadLabel(pm));
            String nc = normalizar(rotulo).replaceAll("[^a-z0-9]", "");
            int d = distancia(compacto, nc);
            if (d <= melhorDist) {
                melhorDist = d;
                melhor = new String[]{rotulo, ri.activityInfo.packageName};
            }
        }
        return melhor;
    }

    /** Distância de edição (Levenshtein) entre duas palavras. */
    static int distancia(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 3) return 99;
        int[] ant = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) ant[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int custo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, ant[j] + 1), ant[j - 1] + custo);
            }
            int[] t = ant; ant = cur; cur = t;
        }
        return ant[b.length()];
    }

    private String[] acharApp(String alvo) { return acharAppNoCelular(ctx, alvo); }

    // ================================================================ utilitários
    private boolean abrir(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            abriuAlgo = true;
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private boolean instalado(String pacote) {
        try {
            ctx.getPackageManager().getPackageInfo(pacote, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
