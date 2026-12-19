package com.cleitin.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Serviço de acessibilidade: são os "olhos e mãos" do Cleitin dentro do celular.
 * Ele lê a tela (árvore de elementos) e toca, digita e rola. Só age quando o app manda.
 */
public class CleitinService extends AccessibilityService {

    private static volatile CleitinService instancia;
    private Bolha bolha;

    public static CleitinService get() { return instancia; }

    public static boolean ativo() { return instancia != null; }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instancia = this;
        bolha = new Bolha(this);
        Config config = new Config(this);
        if (config.bolha()) bolha.mostrar();
        // o "Cleitin" funciona com a bolinha ligada ou não: o vigia liga junto com a acessibilidade
        if (config.vigia() && !VigiaService.rodando()
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                startForegroundService(new android.content.Intent(this, VigiaService.class));
            } catch (Exception ignorado) { } // o Android pode bloquear; o app tenta de novo quando for aberto
        }
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instancia = null;
        if (bolha != null) bolha.destruir();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instancia = null;
        if (bolha != null) bolha.destruir();
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { /* não precisa reagir a eventos */ }

    @Override
    public void onInterrupt() { }

    /** Chamado pelo VigiaService quando ouve "Cleitin": a bolinha começa a ouvir. */
    public void acordarBolha(Runnable aoTerminar) {
        if (bolha == null) bolha = new Bolha(this);
        bolha.acordar(aoTerminar);
    }

    /** Comando vindo da porta de teste (ADB): passa pelo mesmo caminho de quando você fala com a bolinha. */
    public void comandoDeTeste(String texto) {
        if (bolha == null) bolha = new Bolha(this);
        bolha.comandoDeTeste(texto);
    }

    /** Liga ou desliga a bolinha flutuante (chamado pela tela do app). */
    public void mostrarBolha(boolean ligar) {
        if (bolha == null) bolha = new Bolha(this);
        if (ligar) bolha.mostrar(); else bolha.esconder();
    }

    // ================================================================ leitura da tela
    /** Um item da tela que o agente pode usar. */
    public static class Elemento {
        public int numero;
        public String rotulo;
        public String classe;
        public boolean clicavel, editavel, rolavel, marcado, checavel, senha;
        public Rect caixa = new Rect();
        public AccessibilityNodeInfo no;

        public int cx() { return caixa.centerX(); }
        public int cy() { return caixa.centerY(); }
    }

    /** A tela atual: itens com número (tocáveis/digitáveis) e textos só de leitura. */
    public static class Tela {
        public String pacote = "";
        public List<Elemento> itens = new ArrayList<>();
        public List<String> textos = new ArrayList<>();
        public boolean rolavel = false;

        public String assinatura() {
            StringBuilder sb = new StringBuilder(pacote);
            for (Elemento e : itens) sb.append('|').append(e.rotulo);
            for (String t : textos) sb.append('|').append(t);
            return sb.toString();
        }
    }

    public String pacoteAtual() {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz == null || raiz.getPackageName() == null) return "";
        return raiz.getPackageName().toString();
    }

    public Tela lerTela() {
        Tela tela = new Tela();
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz == null) return tela;
        if (raiz.getPackageName() != null) tela.pacote = raiz.getPackageName().toString();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Rect telaToda = new Rect(0, 0, dm.widthPixels, dm.heightPixels);
        percorrer(raiz, tela, telaToda, 0);
        for (int i = 0; i < tela.itens.size(); i++) tela.itens.get(i).numero = i;
        return tela;
    }

    private void percorrer(AccessibilityNodeInfo no, Tela tela, Rect telaToda, int profundidade) {
        if (no == null || profundidade > 40 || tela.itens.size() > 80) return;
        if (!no.isVisibleToUser()) return;

        Rect caixa = new Rect();
        no.getBoundsInScreen(caixa);
        if (!Rect.intersects(caixa, telaToda) || caixa.width() <= 1 || caixa.height() <= 1) return;

        if (no.isScrollable()) tela.rolavel = true;

        boolean clicavel = no.isClickable() || no.isLongClickable();
        boolean editavel = no.isEditable();
        boolean checavel = no.isCheckable();

        if (clicavel || editavel || checavel) {
            String rotulo = rotuloCompleto(no);
            if (!rotulo.isEmpty() || editavel || checavel) {
                Elemento e = new Elemento();
                e.rotulo = rotulo.isEmpty() ? (editavel ? "(campo de texto)" : "(sem texto)") : rotulo;
                e.classe = no.getClassName() == null ? "" : simples(no.getClassName().toString());
                e.clicavel = clicavel;
                e.editavel = editavel;
                e.checavel = checavel;
                e.marcado = no.isChecked();
                e.senha = no.isPassword();
                e.rolavel = no.isScrollable();
                e.caixa = caixa;
                e.no = no;
                // contêiner gigante sem texto próprio (lista inteira) não entra
                boolean gigante = caixa.width() * caixa.height() > telaToda.width() * telaToda.height() / 2;
                if (!(gigante && textoProprio(no).isEmpty() && !editavel)) {
                    tela.itens.add(e);
                    // os filhos já foram resumidos no rótulo
                    if (!rotulo.isEmpty()) return;
                }
            }
        } else {
            String t = textoProprio(no);
            if (!t.isEmpty() && no.getChildCount() == 0 && tela.textos.size() < 40) {
                if (!tela.textos.contains(t)) tela.textos.add(t);
            }
        }

        for (int i = 0; i < no.getChildCount(); i++) {
            percorrer(no.getChild(i), tela, telaToda, profundidade + 1);
        }
    }

    /** Texto do próprio nó: text ou content-desc, o mais curto quando um contém o outro. */
    static String textoProprio(AccessibilityNodeInfo no) {
        String t = no.getText() == null ? "" : no.getText().toString().trim();
        String d = no.getContentDescription() == null ? "" : no.getContentDescription().toString().trim();
        t = t.replaceAll("\\s+", " ");
        d = d.replaceAll("\\s+", " ");
        if (t.isEmpty()) return d;
        if (d.isEmpty()) return t;
        if (t.contains(d)) return d;
        if (d.contains(t)) return t;
        return t + " / " + d;
    }

    /** Texto do nó + textos dos filhos que não são clicáveis (ex.: "Conexões / Wi-Fi • Bluetooth"). */
    static String rotuloCompleto(AccessibilityNodeInfo no) {
        List<String> partes = new ArrayList<>();
        String proprio = textoProprio(no);
        if (!proprio.isEmpty()) partes.add(proprio);
        juntarFilhos(no, partes, 0);
        String r = String.join(" / ", partes);
        return r.length() > 120 ? r.substring(0, 120) + "…" : r;
    }

    private static void juntarFilhos(AccessibilityNodeInfo no, List<String> partes, int prof) {
        if (prof > 6 || partes.size() >= 4) return;
        for (int i = 0; i < no.getChildCount(); i++) {
            AccessibilityNodeInfo f = no.getChild(i);
            if (f == null || !f.isVisibleToUser()) continue;
            if (f.isClickable() || f.isEditable()) continue;
            String t = textoProprio(f);
            if (!t.isEmpty() && !partes.contains(t)) partes.add(t);
            juntarFilhos(f, partes, prof + 1);
        }
    }

    private static String simples(String classe) {
        int i = classe.lastIndexOf('.');
        return i >= 0 ? classe.substring(i + 1) : classe;
    }

    // ================================================================ ações
    public boolean tocar(Elemento e) {
        AccessibilityNodeInfo alvo = e.no;
        while (alvo != null && !alvo.isClickable()) alvo = alvo.getParent();
        if (alvo != null && alvo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        return tocarEm(e.cx(), e.cy());
    }

    public boolean tocarEm(int x, int y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60))
                .build();
        return dispatchGesture(g, null, null);
    }

    /** Escreve no campo (aceita acentos e emoji). Se `e` for null, usa o campo em foco. */
    public boolean digitar(Elemento e, String texto) {
        AccessibilityNodeInfo campo = e != null ? e.no : null;
        if (campo == null || !campo.isEditable()) {
            AccessibilityNodeInfo raiz = getRootInActiveWindow();
            campo = raiz == null ? null : raiz.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        }
        if (campo == null) return false;
        if (!campo.isFocused()) campo.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto);
        return campo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    /** Aperta o "Enter"/"Pesquisar" do teclado no campo em foco (Android 11+). */
    public boolean enter() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        AccessibilityNodeInfo campo = raiz == null ? null : raiz.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (campo == null) return false;
        return campo.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }

    /** Primeiro item da tela (fora o Cleitin) cujo texto ou descrição normalizado bate com `bate`. */
    public AccessibilityNodeInfo acharNo(java.util.function.Predicate<String> bate) {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        return raiz == null ? null : acharNo(raiz, bate, 0);
    }

    private AccessibilityNodeInfo acharNo(AccessibilityNodeInfo n, java.util.function.Predicate<String> bate, int prof) {
        if (n == null || prof > 40) return null;
        for (CharSequence cs : new CharSequence[]{n.getText(), n.getContentDescription()}) {
            if (cs != null && bate.test(Regras.normalizar(cs.toString()).trim())) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = acharNo(n.getChild(i), bate, prof + 1);
            if (r != null) return r;
        }
        return null;
    }

    /** Como acharNo, mas só aceita itens que passam em `filtro` (ex.: que não são campo de texto). */
    public AccessibilityNodeInfo acharNoQue(java.util.function.Predicate<AccessibilityNodeInfo> filtro,
                                            java.util.function.Predicate<String> bate) {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        return raiz == null ? null : acharNoQue(raiz, filtro, bate, 0);
    }

    private AccessibilityNodeInfo acharNoQue(AccessibilityNodeInfo n, java.util.function.Predicate<AccessibilityNodeInfo> filtro,
                                             java.util.function.Predicate<String> bate, int prof) {
        if (n == null || prof > 40) return null;
        if (filtro.test(n)) {
            for (CharSequence cs : new CharSequence[]{n.getText(), n.getContentDescription()}) {
                if (cs != null && bate.test(Regras.normalizar(cs.toString()).trim())) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = acharNoQue(n.getChild(i), filtro, bate, prof + 1);
            if (r != null) return r;
        }
        return null;
    }

    /** Primeiro item da tela cujo id interno (ex.: "com.spotify.music:id/play_button") bate com `bate`. */
    public AccessibilityNodeInfo acharNoPorId(java.util.function.Predicate<String> bate) {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        return raiz == null ? null : porId(raiz, bate, 0);
    }

    private AccessibilityNodeInfo porId(AccessibilityNodeInfo n, java.util.function.Predicate<String> bate, int prof) {
        if (n == null || prof > 40) return null;
        String id = n.getViewIdResourceName();
        if (id != null && n.isVisibleToUser() && bate.test(id.toLowerCase(java.util.Locale.ROOT))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = porId(n.getChild(i), bate, prof + 1);
            if (r != null) return r;
        }
        return null;
    }

    /** A lista principal da tela (a maior área que rola). */
    public AccessibilityNodeInfo listaPrincipal() {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        return raiz == null ? null : maiorRolavel(raiz, null, 0);
    }

    /** Assinatura da tela atual (muda quando a tela muda). */
    public String assinaturaTela() {
        try { return lerTela().assinatura(); } catch (Exception e) { return ""; }
    }

    /**
     * Espera a tela reagir a um toque: olha a cada 0,15 s; volta assim que a tela mudou e parou de mudar
     * (ou quando o tempo acaba). Bem mais rápido que esperar um tempo fixo.
     */
    public void esperarTelaAssentar(String antes, long maxMs) {
        long fim = android.os.SystemClock.uptimeMillis() + maxMs;
        String ultima = antes;
        boolean mudou = false;
        while (android.os.SystemClock.uptimeMillis() < fim) {
            android.os.SystemClock.sleep(150);
            String agora = assinaturaTela();
            if (!agora.equals(antes)) {
                if (mudou && agora.equals(ultima)) return; // mudou e ficou igual por 0,15 s: assentou
                mudou = true;
            }
            ultima = agora;
        }
    }

    /** Toca no item (ou no primeiro "pai" dele que aceita toque; senão, toca no meio dele). */
    public boolean clicar(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        while (c != null && !c.isClickable()) c = c.getParent();
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return tocarEm(r.centerX(), r.centerY());
    }

    /** O campo de texto da tela (o que tem foco, ou o primeiro editável). */
    public AccessibilityNodeInfo campoDeTexto() {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz == null) return null;
        AccessibilityNodeInfo f = raiz.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f != null && f.isEditable()) return f;
        return editavel(raiz, 0);
    }

    private AccessibilityNodeInfo editavel(AccessibilityNodeInfo n, int prof) {
        if (n == null || prof > 40) return null;
        if (n.isEditable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = editavel(n.getChild(i), prof + 1);
            if (r != null) return r;
        }
        return null;
    }

    public boolean enviarTeclado() { return enter(); }

    /** "baixo" = ver mais itens abaixo; "cima" = voltar para cima. */
    public boolean rolar(String direcao) {
        boolean paraBaixo = !"cima".equals(direcao);
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        AccessibilityNodeInfo lista = raiz == null ? null : maiorRolavel(raiz, null, 0);
        if (lista != null) {
            int acao = paraBaixo ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                 : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
            if (lista.performAction(acao)) return true;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int x = dm.widthPixels / 2;
        int alto = (int) (dm.heightPixels * 0.75), baixo = (int) (dm.heightPixels * 0.30);
        Path p = new Path();
        p.moveTo(x, paraBaixo ? alto : baixo);
        p.lineTo(x, paraBaixo ? baixo : alto);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 350))
                .build();
        return dispatchGesture(g, null, null);
    }

    /**
     * Rola a lista da tela até aparecer um item cujo texto principal bate com `bate` (texto já normalizado).
     * Procura para baixo; se chegar ao fim sem achar, procura para cima. Chame fora da thread principal.
     */
    public String rolarAte(java.util.function.Predicate<String> bate, String descricao) {
        for (int volta = 0; volta < 2; volta++) {
            int acao = volta == 0 ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
            for (int i = 0; i < 80; i++) {
                AccessibilityNodeInfo raiz = getRootInActiveWindow();
                if (raiz == null) { android.os.SystemClock.sleep(300); continue; }
                AccessibilityNodeInfo lista = maiorRolavel(raiz, null, 0);
                if (lista == null) return "Não achei uma lista para rolar nesta tela.";
                for (int c = 0; c < lista.getChildCount(); c++) {
                    AccessibilityNodeInfo item = lista.getChild(c);
                    String t = primeiroTexto(item, 0);
                    if (t != null && bate.test(Regras.normalizar(t).replaceFirst("^[^a-z0-9]+", ""))) {
                        if (volta == 0 && c > lista.getChildCount() - 3) lista.performAction(acao); // traz para o meio
                        return "Cheguei " + descricao + ": \"" + t + "\".";
                    }
                }
                if (!lista.performAction(acao)) break; // fim da lista
                android.os.SystemClock.sleep(300);
            }
        }
        return "Rolei a lista toda e não achei " + descricao + ".";
    }

    /** Vai até o começo ("cima") ou o fim ("baixo") da lista. */
    public boolean rolarTudo(String direcao) {
        int acao = "cima".equals(direcao) ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        boolean mexeu = false;
        for (int i = 0; i < 120; i++) {
            AccessibilityNodeInfo raiz = getRootInActiveWindow();
            AccessibilityNodeInfo lista = raiz == null ? null : maiorRolavel(raiz, null, 0);
            if (lista == null || !lista.performAction(acao)) break;
            mexeu = true;
            android.os.SystemClock.sleep(250);
        }
        return mexeu;
    }

    /** O primeiro texto de um item da lista (numa linha de música, é o nome da música). */
    private static String primeiroTexto(AccessibilityNodeInfo n, int prof) {
        if (n == null || prof > 12) return null;
        CharSequence t = n.getText();
        if (t != null && t.toString().trim().length() >= 1) return t.toString().trim();
        for (int i = 0; i < n.getChildCount(); i++) {
            String r = primeiroTexto(n.getChild(i), prof + 1);
            if (r != null) return r;
        }
        CharSequence d = n.getContentDescription();
        return d != null && d.length() > 0 ? d.toString() : null;
    }

    private AccessibilityNodeInfo maiorRolavel(AccessibilityNodeInfo no, AccessibilityNodeInfo melhor, int prof) {
        if (no == null || prof > 40) return melhor;
        if (no.isScrollable() && no.isVisibleToUser()) {
            if (melhor == null || area(no) > area(melhor)) melhor = no;
        }
        for (int i = 0; i < no.getChildCount(); i++) melhor = maiorRolavel(no.getChild(i), melhor, prof + 1);
        return melhor;
    }

    private static int area(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return r.width() * r.height();
    }

    /** Abre os recentes e toca em "Fechar tudo". */
    public boolean fecharTudo() {
        recentes();
        for (int tentativa = 0; tentativa < 6; tentativa++) {
            android.os.SystemClock.sleep(400);
            AccessibilityNodeInfo raiz = getRootInActiveWindow();
            if (raiz == null) continue;
            for (String rotulo : new String[]{"Fechar tudo", "Fechar todos", "Limpar tudo", "Close all", "Clear all"}) {
                List<AccessibilityNodeInfo> achados = raiz.findAccessibilityNodeInfosByText(rotulo);
                for (AccessibilityNodeInfo n : achados) {
                    AccessibilityNodeInfo alvo = n;
                    while (alvo != null && !alvo.isClickable()) alvo = alvo.getParent();
                    if (alvo != null && alvo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                }
            }
        }
        inicio();
        return false;
    }

    public boolean voltar() { return performGlobalAction(GLOBAL_ACTION_BACK); }
    public boolean inicio() { return performGlobalAction(GLOBAL_ACTION_HOME); }
    public boolean recentes() { return performGlobalAction(GLOBAL_ACTION_RECENTS); }
    public boolean notificacoes() { return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); }
    public boolean ajustesRapidos() { return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); }

    public boolean bloquearTela() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    public boolean tirarPrint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        return performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
    }

    // ================================================================ ligações
    /** Tem uma ligação acontecendo (normal ou do WhatsApp/Telegram)? */
    public static boolean emLigacao(android.content.Context c) {
        android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(AUDIO_SERVICE);
        if (am == null) return false;
        int m = am.getMode();
        return m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION;
    }

    private static final java.util.regex.Pattern BOTAO_ENCERRAR = java.util.regex.Pattern.compile(
            "^(encerrar|finalizar|terminar|desligar)( a)?( chamada( de video| de voz)?| ligacao| videochamada)?$"
            + "|^end( video| voice)? call$|^hang ?up$|^sair da chamada$");

    /**
     * Encerra a ligação: primeiro pelo Android (ligação normal), depois tocando no botão vermelho na tela
     * (WhatsApp e outros) e, se a tela da ligação estiver escondida, pelo botão "Desligar" da notificação.
     * Chame fora da thread principal: pode esperar a cortina de notificações abrir.
     */
    public String encerrarChamada() {
        if (Build.VERSION.SDK_INT >= 28 && checkSelfPermission(android.Manifest.permission.ANSWER_PHONE_CALLS)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                android.telecom.TelecomManager tm = getSystemService(android.telecom.TelecomManager.class);
                if (tm != null && tm.endCall()) return "Encerrei a ligação.";
            } catch (Exception ignorado) { }
        }
        if (tocarBotaoEncerrar()) return "Encerrei a chamada.";
        notificacoes();
        android.os.SystemClock.sleep(900);
        boolean ok = tocarBotaoEncerrar();
        android.os.SystemClock.sleep(400);
        voltar(); // fecha a cortina
        if (ok) return "Encerrei a chamada.";
        return "Não achei o botão de encerrar. Abra a tela da ligação e peça de novo.";
    }

    private boolean tocarBotaoEncerrar() {
        List<AccessibilityNodeInfo> raizes = new ArrayList<>();
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) raizes.add(r);
            }
        } catch (Exception ignorado) { }
        AccessibilityNodeInfo ativa = getRootInActiveWindow();
        if (ativa != null) raizes.add(ativa);
        for (AccessibilityNodeInfo r : raizes) {
            if (r.getPackageName() != null && getPackageName().contentEquals(r.getPackageName())) continue;
            AccessibilityNodeInfo botao = acharEncerrar(r, 0);
            if (botao == null) continue;
            AccessibilityNodeInfo n = botao;
            while (n != null && !n.isClickable()) n = n.getParent();
            if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return false;
    }

    private AccessibilityNodeInfo acharEncerrar(AccessibilityNodeInfo n, int prof) {
        if (n == null || prof > 40) return null;
        CharSequence d = n.getContentDescription(), t = n.getText();
        for (CharSequence cs : new CharSequence[]{d, t}) {
            if (cs == null) continue;
            String norm = Regras.normalizar(cs.toString()).replaceAll("[^a-z ]", "").trim();
            if (BOTAO_ENCERRAR.matcher(norm).matches()) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo achado = acharEncerrar(n.getChild(i), prof + 1);
            if (achado != null) return achado;
        }
        return null;
    }
}
