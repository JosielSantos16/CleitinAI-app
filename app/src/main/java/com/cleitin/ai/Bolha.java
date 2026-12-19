package com.cleitin.ai;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Bolinha flutuante do Cleitin, por cima de qualquer app.
 * Toque: ouve um comando (sem sair do app atual). Arrastar: muda de lugar. Segurar: abre o app.
 * Durante o modo agente, tocar na bolinha para o agente.
 */
public class Bolha {

    private static final int VERDE = Color.parseColor("#0F6E56");
    private static final int VERMELHO = Color.parseColor("#A32D2D");
    private static final int AMBAR = Color.parseColor("#BA7517");

    private final CleitinService servico;
    private final WindowManager wm;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Config config;

    private LinearLayout raiz;
    private BolaView bola;
    private TextView balao;
    private WindowManager.LayoutParams lp;
    private boolean visivel = false;

    // alvo "✕" que aparece embaixo enquanto arrasta: soltar em cima esconde a bolinha
    private TextView alvo;
    private boolean alvoVisivel = false;
    private boolean sobreOAlvo = false;

    // caixinha de texto (segurar a bolinha)
    private LinearLayout painel;
    private EditText campoTexto;
    private boolean digitando = false;
    private boolean direita = false; // bolinha grudada na borda direita (balão abre para a esquerda)

    private SpeechRecognizer reconhecedor;
    private boolean ouvindo = false;
    /** Modo conversa: depois de responder, volta a ouvir sozinho até um silêncio ou "obrigado". */
    private boolean conversando = false;
    private boolean ouvirDepoisDeFalar = false;
    /** Avisa o VigiaService quando a conversa termina, para ele voltar a esperar o "Cleitin". */
    private Runnable aoFicarOcioso;
    private final Runnable garantirRetorno = this::garantir;

    /** Segurança: se algo travar, devolve o microfone ao vigia (checa a cada 2 minutos / 30 s). */
    private void garantir() {
        if (atento && atentoExpirou()) encerrarAtento(null);
        if (aoFicarOcioso != null && !ouvindo && agente == null && !atento) {
            Runnable r = aoFicarOcioso;
            aoFicarOcioso = null;
            r.run();
        } else if (aoFicarOcioso != null) {
            ui.postDelayed(garantirRetorno, 30000);
        }
    }

    /** Acordada pela palavra de ativação: começa a ouvir no modo conversa. */
    public void acordar(Runnable aoTerminar) {
        if (!visivel) mostrar(); // se estava escondida, aparece só durante a conversa
        if (raiz == null) montar();
        aoFicarOcioso = aoTerminar;
        ui.removeCallbacks(garantirRetorno);
        ui.postDelayed(garantirRetorno, 120000);
        if (ouvindo || agente != null) return;
        conversando = true;
        atento = true; // fica atento aos próximos pedidos até "encerrar Cleitin"
        confirmado = false;
        ignorados = 0;
        ultimoPedido = System.currentTimeMillis();
        if (ttsPronto) tts.stop();
        bipar = true; // chamado pelo nome: um bip avisa que já pode falar o pedido
        ouvir();
        verificarOcioso();
    }

    /** Porta de teste (ADB): processa o texto como se tivesse sido falado. */
    public void comandoDeTeste(String texto) {
        ui.post(() -> {
            if (raiz == null) montar();
            conversando = false;
            if (pendente != null) {
                Runnable acao = pendente;
                pendente = null;
                if (SIM.matcher(Regras.normalizar(texto)).matches()) acao.run();
                dizer("“" + texto + "”\n" + (SIM.matcher(Regras.normalizar(texto)).matches() ? "Certo!" : "Ok, cancelei."), false);
                return;
            }
            processar(texto);
        });
    }

    /** Se não está ouvindo, conversando nem rodando o agente, devolve o microfone ao vigia. */
    private void verificarOcioso() {
        if (aoFicarOcioso == null) return;
        if (ouvindo || conversando || atento || agente != null || pendente != null) return;
        if (ttsPronto && tts.isSpeaking()) return; // espera terminar de falar
        Runnable r = aoFicarOcioso;
        aoFicarOcioso = null;
        ui.removeCallbacks(garantirRetorno);
        if (!config.bolha()) ui.postDelayed(this::esconder, 3000); // estava escondida: some de novo
        ui.postDelayed(r, 500);
    }

    /** Ação esperando um "sim" (ex.: ligar no WhatsApp). */
    private Runnable pendente;
    private boolean bipar = false;
    private String ultimoParcial = "";
    private Button botaoEncerrar;
    private static final java.util.regex.Pattern SIM = java.util.regex.Pattern.compile(
            "^(sim|pode|pode sim|pode ligar|liga|ligar|isso|confirma|confirmo|claro|com certeza|ok|beleza|manda|vai|faz)\\b.*");
    private TextToSpeech tts;
    private boolean ttsPronto = false;
    private Agente agente;
    private final Runnable esconderBalao = () -> { if (balao != null) balao.setVisibility(View.GONE); };

    public Bolha(CleitinService servico) {
        this.servico = servico;
        this.wm = (WindowManager) servico.getSystemService(android.content.Context.WINDOW_SERVICE);
        this.config = new Config(servico);
        tts = new TextToSpeech(servico, st -> {
            if (st == TextToSpeech.SUCCESS) {
                Voz.aplicar(tts, config);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { ui.post(Bolha.this::continuarConversa); }
                    @Override public void onError(String id) { ui.post(Bolha.this::continuarConversa); }
                });
                ttsPronto = true;
            }
        });
    }

    /** Chamado quando termina de falar a resposta: se a conversa continua, volta a ouvir. */
    private void continuarConversa() {
        if (!ouvirDepoisDeFalar) {
            verificarOcioso();
            return;
        }
        ouvirDepoisDeFalar = false;
        if ((conversando || atento) && agente == null && !ouvindo) ui.postDelayed(this::ouvir, 350);
        else verificarOcioso();
    }

    private static final java.util.regex.Pattern DESPEDIDA = java.util.regex.Pattern.compile(
            "^(obrigad[oa]|valeu|vlw|tchau|ate mais|pode parar|para de ouvir|chega|so isso|e so isso|"
            + "nada|nao|nao obrigad[oa]|tudo certo|beleza obrigad[oa])( (cleitin|cleitinho|cleiton))?$");

    // ================================================================ mostrar / esconder
    public void mostrar() {
        if (visivel) return;
        if (raiz == null) montar();
        try {
            wm.addView(raiz, lp);
            visivel = true;
        } catch (Exception ignorado) { }
    }

    public void esconder() {
        fecharTeclado();
        esconderAlvo();
        if (!visivel) return;
        try { wm.removeView(raiz); } catch (Exception ignorado) { }
        visivel = false;
    }

    public boolean visivel() { return visivel; }

    public void destruir() {
        esconder();
        if (reconhecedor != null) reconhecedor.destroy();
        if (tts != null) tts.shutdown();
        if (agente != null) agente.parar();
    }

    private void montar() {
        raiz = new LinearLayout(servico);
        raiz.setOrientation(LinearLayout.HORIZONTAL);
        raiz.setGravity(Gravity.CENTER_VERTICAL);

        bola = new BolaView(servico);
        bola.setElevation(dp(6));
        bola.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        GradientDrawable sombra = new GradientDrawable();
        sombra.setShape(GradientDrawable.OVAL);
        sombra.setColor(Color.parseColor("#3A3070"));
        bola.setBackground(sombra);
        raiz.addView(bola, new LinearLayout.LayoutParams(dp(58), dp(58)));

        balao = new TextView(servico);
        balao.setTextSize(14);
        balao.setTextColor(Tema.TEXTO);
        balao.setMaxWidth(dp(240));
        balao.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(Color.parseColor("#F21B1638"));
        fundo.setCornerRadius(dp(16));
        fundo.setStroke(dp(1), Tema.BORDA);
        balao.setBackground(fundo);
        balao.setVisibility(View.GONE);
        LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(-2, -2);
        lpb.setMarginStart(dp(8));
        raiz.addView(balao, lpb);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = servico.getResources().getDisplayMetrics().heightPixels / 3;

        bola.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            int lx0, ly0;
            long t0;
            boolean arrastou;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = ev.getRawX(); y0 = ev.getRawY();
                        lx0 = lp.x; ly0 = lp.y;
                        t0 = SystemClock.uptimeMillis();
                        arrastou = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = ev.getRawX() - x0, dy = ev.getRawY() - y0;
                        if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) arrastou = true;
                        if (arrastou) {
                            lp.x = direita ? lx0 - (int) dx : lx0 + (int) dx;
                            lp.y = Math.max(0, ly0 + (int) dy);
                            atualizar();
                            mostrarAlvo();
                            marcarAlvo(pertoDoAlvo(ev.getRawX(), ev.getRawY()));
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (arrastou) {
                            boolean fechar = pertoDoAlvo(ev.getRawX(), ev.getRawY());
                            esconderAlvo();
                            if (fechar) {
                                esconderPeloUsuario();
                            } else {
                                grudarNaBorda();
                            }
                        } else if (SystemClock.uptimeMillis() - t0 > 500) {
                            abrirTeclado();
                        } else {
                            tocou();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private boolean pertoDoAlvo(float x, float y) {
        DisplayMetrics dm = servico.getResources().getDisplayMetrics();
        float ax = dm.widthPixels / 2f, ay = dm.heightPixels - dp(110);
        float dx = x - ax, dy = y - ay;
        return dx * dx + dy * dy < dp(80) * dp(80);
    }

    private void mostrarAlvo() {
        if (alvoVisivel) return;
        if (alvo == null) {
            alvo = new TextView(servico);
            alvo.setText("✕");
            alvo.setTextSize(24);
            alvo.setTextColor(Color.WHITE);
            alvo.setGravity(Gravity.CENTER);
        }
        marcarAlvo(false);
        WindowManager.LayoutParams la = new WindowManager.LayoutParams(dp(64), dp(64),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        la.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        la.y = dp(110) - dp(32);
        try {
            wm.addView(alvo, la);
            alvoVisivel = true;
        } catch (Exception ignorado) { }
    }

    private void marcarAlvo(boolean perto) {
        if (alvo == null) return;
        if (alvoVisivel && perto == sobreOAlvo) return;
        sobreOAlvo = perto;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(perto ? VERMELHO : Color.parseColor("#99000000"));
        g.setStroke(dp(2), Color.WHITE);
        alvo.setBackground(g);
        alvo.setScaleX(perto ? 1.25f : 1f);
        alvo.setScaleY(perto ? 1.25f : 1f);
    }

    private void esconderAlvo() {
        if (!alvoVisivel) return;
        try { wm.removeView(alvo); } catch (Exception ignorado) { }
        alvoVisivel = false;
        sobreOAlvo = false;
    }

    /** Arrastou até o ✕: esconde e lembra a escolha. Volta pelo app (botão Bolinha) ou dizendo "Cleitin". */
    private void esconderPeloUsuario() {
        if (agente != null) agente.parar();
        if (ouvindo && reconhecedor != null) { reconhecedor.cancel(); pararDeOuvir(); }
        conversando = false;
        atento = false;
        config.bolha(false);
        esconder();
        android.widget.Toast.makeText(servico, "Bolinha escondida. Para voltar: abra o Cleitin e toque em \"Bolinha\""
                + (VigiaService.rodando() ? ", ou diga \"Cleitin\"." : "."), android.widget.Toast.LENGTH_LONG).show();
        verificarOcioso();
    }

    private void atualizar() {
        if (visivel) {
            try { wm.updateViewLayout(raiz, lp); } catch (Exception ignorado) { }
        }
    }

    private void grudarNaBorda() {
        DisplayMetrics dm = servico.getResources().getDisplayMetrics();
        int esquerdaDaBola = direita ? dm.widthPixels - lp.x - dp(54) : lp.x;
        direita = esquerdaDaBola + dp(27) >= dm.widthPixels / 2;
        lp.gravity = Gravity.TOP | (direita ? Gravity.END : Gravity.START);
        lp.x = 0;
        raiz.setLayoutDirection(direita ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        atualizar();
    }

    // ================================================================ digitar
    /** Caixa que fecha com o botão voltar. */
    private class PainelLayout extends LinearLayout {
        PainelLayout() { super(servico); }

        @Override
        public boolean dispatchKeyEvent(KeyEvent ev) {
            if (ev.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if (ev.getAction() == KeyEvent.ACTION_UP) fecharTeclado();
                return true;
            }
            return super.dispatchKeyEvent(ev);
        }
    }

    private void montarPainel() {
        painel = new PainelLayout();
        painel.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE) { fecharTeclado(); return true; }
            return false;
        });
        painel.setOrientation(LinearLayout.HORIZONTAL);
        painel.setGravity(Gravity.CENTER_VERTICAL);
        painel.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(Color.parseColor("#F21B1638"));
        fundo.setCornerRadius(dp(16));
        fundo.setStroke(dp(1), Tema.BORDA);
        painel.setBackground(fundo);

        campoTexto = new EditText(servico);
        campoTexto.setHint("Digite para o Cleitin");
        campoTexto.setHintTextColor(Tema.TEXTO_2);
        campoTexto.setTextColor(Tema.TEXTO);
        campoTexto.setBackground(null);
        campoTexto.setPadding(dp(6), dp(8), dp(6), dp(8));
        campoTexto.setSingleLine(true);
        campoTexto.setImeOptions(EditorInfo.IME_ACTION_SEND);
        campoTexto.setOnEditorActionListener((v, acao, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (acao == EditorInfo.IME_ACTION_SEND || enter) { enviarTexto(); return true; }
            return false;
        });
        campoTexto.setOnKeyListener((v, codigo, ev) -> {
            if (codigo == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) { fecharTeclado(); return true; }
            return false;
        });
        painel.addView(campoTexto, new LinearLayout.LayoutParams(0, -2, 1));

        Button enviar = botaoPainel("Enviar", Tema.DOURADO);
        enviar.setOnClickListener(v -> enviarTexto());
        painel.addView(enviar);
        botaoEncerrar = botaoPainel("📞 Encerrar", Tema.VERMELHO);
        botaoEncerrar.setOnClickListener(v -> { fecharTeclado(); processar("encerra a chamada"); });
        painel.addView(botaoEncerrar);
        Button app = botaoPainel("App", Tema.CARTAO_2);
        app.setOnClickListener(v -> { fecharTeclado(); abrirApp(); });
        painel.addView(app);
        Button fechar = botaoPainel("✕", Tema.CARTAO_2);
        fechar.setOnClickListener(v -> fecharTeclado());
        painel.addView(fechar);
    }

    private Button botaoPainel(String texto, int cor) {
        Button b = new Button(servico);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(cor == Tema.DOURADO ? Tema.TINTA : cor == Tema.VERMELHO ? Color.WHITE : Tema.TEXTO);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        b.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(20));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40));
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void abrirTeclado() {
        if (digitando) return;
        if (ouvindo && reconhecedor != null) { reconhecedor.cancel(); pararDeOuvir(); }
        conversando = false;
        if (painel == null) montarPainel();
        WindowManager.LayoutParams lpp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT);
        // no topo da tela: o teclado (que sobe de baixo) nunca cobre o que você digita
        lpp.gravity = Gravity.TOP;
        lpp.y = dp(40);
        lpp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE;
        try {
            wm.addView(painel, lpp);
            digitando = true;
        } catch (Exception e) {
            dizer("Não consegui abrir a caixa de texto: " + e.getMessage(), false);
            return;
        }
        botaoEncerrar.setVisibility(CleitinService.emLigacao(servico) ? View.VISIBLE : View.GONE);
        campoTexto.setText("");
        campoTexto.requestFocus();
        ui.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) servico.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(campoTexto, InputMethodManager.SHOW_IMPLICIT);
        }, 250);
    }

    private void fecharTeclado() {
        if (!digitando) return;
        InputMethodManager imm = (InputMethodManager) servico.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(campoTexto.getWindowToken(), 0);
        try { wm.removeView(painel); } catch (Exception ignorado) { }
        digitando = false;
    }

    private void enviarTexto() {
        String t = campoTexto.getText().toString().trim();
        fecharTeclado();
        if (t.isEmpty()) return;
        conversando = false;
        processar(t);
    }

    private void abrirApp() {
        Intent i = new Intent(servico, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        servico.startActivity(i);
    }

    // ================================================================ toque
    private void tocou() {
        if (pendente != null) {
            pendente = null;
            dizer("Ok, cancelei.", false);
            return;
        }
        if (agente != null) {
            agente.parar();
            dizer("Parando o agente…", false);
            return;
        }
        if (ouvindo) {
            conversando = false;
            atento = false;
            if (reconhecedor != null) reconhecedor.cancel();
            pararDeOuvir();
            dizer("Ok, parei de ouvir.", false);
            verificarOcioso();
            return;
        }
        conversando = config.conversa();
        ouvir();
    }

    private void ouvir() {
        if (CleitinService.emLigacao(servico)) {
            // durante uma ligação o Android dá o microfone só para a ligação: eu receberia silêncio
            conversando = false;
            pendente = null;
            dizer("Durante a ligação o Android não me deixa ouvir você. Digite aqui, ou toque em 📞 Encerrar.", false);
            abrirTeclado();
            verificarOcioso();
            return;
        }
        if (servico.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            conversando = false;
            dizer("Preciso do microfone. Abra o CleitinAI e toque em \"Dar permissões\".", true);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(servico)) {
            dizer("Este celular não tem reconhecimento de voz disponível.", true);
            return;
        }
        if (reconhecedor == null) {
            reconhecedor = SpeechRecognizer.createSpeechRecognizer(servico);
            reconhecedor.setRecognitionListener(new Ouvinte());
        }
        if (ttsPronto) tts.stop();
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                ;
        ultimoParcial = "";
        ouvindo = true;
        bola.estado(BolaView.OUVINDO);
        if (bipar) {
            bipar = false;
            try {
                android.media.ToneGenerator tom = new android.media.ToneGenerator(
                        android.media.AudioManager.STREAM_NOTIFICATION, 70);
                tom.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120);
                ui.postDelayed(tom::release, 400);
            } catch (Exception ignorado) { }
        }
        dizer("Ouvindo…", false);
        reconhecedor.startListening(i);
    }

    private class Ouvinte implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle b) {
            ArrayList<String> p = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (p != null && !p.isEmpty() && p.get(0) != null && !p.get(0).trim().isEmpty()) {
                ultimoParcial = p.get(0).trim();
                mostrarBalao("🎤 " + ultimoParcial, 0); // mostra o que está ouvindo
            }
        }
        @Override public void onEvent(int t, Bundle b) { }

        @Override
        public void onError(int erro) {
            pararDeOuvir();
            boolean silencio = erro == SpeechRecognizer.ERROR_NO_MATCH || erro == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
            // "surdo": às vezes o Google entende a frase pela metade e depois diz "não entendi".
            // Se já tinha ouvido um pedaço, usa esse pedaço em vez de jogar fora.
            if (silencio && ultimoParcial.split("\\s+").length >= 2) {
                Bundle b = new Bundle();
                b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(java.util.Collections.singletonList(ultimoParcial)));
                ultimoParcial = "";
                onResults(b);
                return;
            }
            if (pendente != null) {
                pendente = null;
                conversando = false;
                dizer("Não ouvi resposta, então cancelei.", false);
                verificarOcioso();
                return;
            }
            if (atento) {
                if (atentoExpirou()) { encerrarAtento("Vou ficar quieto agora. É só chamar, " + Voz.tratamento(config) + "."); return; }
                if (!confirmado && silencio && ++ignorados >= 3) { encerrarAtento(null); return; } // acordou por engano
                errosSeguidos = silencio ? 0 : errosSeguidos + 1;
                if (errosSeguidos > 4) { encerrarAtento("Estou com problema no microfone (" + erro + ")."); return; }
                ui.postDelayed(Bolha.this::ouvirSeAtento, silencio ? 250 : 1200); // silêncio: continua ouvindo
                return;
            }
            if (silencio && conversando) {
                conversando = false;
                dizer(aoFicarOcioso != null ? "Fim da conversa. Diga \"Cleitin\" quando precisar."
                        : "Fim da conversa. Toque para falar de novo.", false);
                verificarOcioso();
                return;
            }
            conversando = false;
            verificarOcioso();
            dizer(silencio ? "Não entendi. Toque e fale de novo." : "Erro no microfone (" + erro + "). Tente de novo.", false);
        }

        @Override
        public void onResults(Bundle b) {
            pararDeOuvir();
            ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (r != null) r.removeIf(x -> x == null || x.trim().isEmpty());
            if ((r == null || r.isEmpty()) && !ultimoParcial.isEmpty()) {
                // alguns celulares mandam o texto só nos "pedaços" e o resultado final vem vazio
                r = new ArrayList<>(java.util.Collections.singletonList(ultimoParcial));
            }
            ultimoParcial = "";
            if (r == null || r.isEmpty()) {
                dizer("Não entendi. Toque e fale de novo.", false);
                return;
            }
            String falado = r.get(0);
            if (pendente != null) {
                Runnable acao = pendente;
                pendente = null;
                conversando = false;
                if (SIM.matcher(Regras.normalizar(falado)).matches()) {
                    dizer("“" + falado + "”\nCerto!", true);
                    acao.run();
                } else {
                    dizer("“" + falado + "”\nOk, cancelei.", true);
                }
                ui.postDelayed(Bolha.this::verificarOcioso, 1500);
                return;
            }
            errosSeguidos = 0;
            String norm = Regras.normalizar(falado);
            if (atento) {
                if (Atento.encerrarCleitin(norm)) {
                    encerrarAtento("Até logo, " + Voz.tratamento(config) + ". É só chamar.");
                    return;
                }
                boolean chamou = Atento.CHAMOU.matcher(norm).find();
                if (!chamou && musicaTocando()) { ignorar(falado); return; } // letra da música não é pedido
                if (DESPEDIDA.matcher(norm).matches()) {
                    dizer("Às ordens, " + Voz.tratamento(config) + ".", false);
                    ui.postDelayed(Bolha.this::ouvirSeAtento, 600);
                    return;
                }
                // logo depois do "Cleitin" (ou de um pedido) é com ele, com certeza: não filtra nada por 30 s
                boolean recente = System.currentTimeMillis() - ultimoPedido < 30_000;
                processar(falado, !chamou && !recente);
                return;
            }
            if (DESPEDIDA.matcher(Regras.normalizar(falado)).matches()) {
                conversando = false;
                dizer("Às ordens, " + Voz.tratamento(config) + ".", true);
                ui.postDelayed(Bolha.this::verificarOcioso, 1500);
                return;
            }
            processar(falado);
        }
    }

    // ================================================================ modo atento
    private boolean atento = false, confirmado = false;
    private int ignorados = 0, errosSeguidos = 0;
    private long ultimoPedido = 0;

    private boolean musicaTocando() {
        android.media.AudioManager am = (android.media.AudioManager) servico.getSystemService(android.content.Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    private boolean atentoExpirou() {
        int min = config.minutosAtento();
        android.os.PowerManager pm = (android.os.PowerManager) servico.getSystemService(android.content.Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return true; // tela apagou
        return min > 0 && System.currentTimeMillis() - ultimoPedido > min * 60_000L;
    }

    private void ouvirSeAtento() {
        if (atento && !ouvindo && agente == null && pendente == null && !digitando) ouvir();
    }

    /** Ouviu algo que não era para ele: mostra discretamente e continua atento. */
    private void ignorar(String falado) {
        mostrarBalao("(não era comigo: “" + falado + "”. Se era, comece com \"Cleitin\")", 3000);
        ui.postDelayed(this::ouvirSeAtento, 300);
    }

    private void encerrarAtento(String despedida) {
        atento = false;
        conversando = false;
        if (despedida != null) dizer(despedida, true);
        ui.postDelayed(this::verificarOcioso, despedida != null ? 1500 : 200);
    }

    private void pararDeOuvir() {
        ouvindo = false;
        bola.estado(BolaView.PRONTO);
    }

    // ================================================================ comando
    private void processar(String comando) { processar(comando, false); }

    /** @param filtrar modo atento sem dizer o nome: se não parecer um pedido, ignora (era conversa com outra pessoa). */
    private void processar(String comando, boolean filtrar) {
        String resposta;
        Regras regras = new Regras(servico, null);
        try {
            resposta = regras.tentar(comando);
        } catch (Exception e) {
            resposta = "Deu um erro: " + e.getMessage();
        }
        if (resposta == null && filtrar && !Atento.pareceComando(Regras.normalizar(Regras.corrigirVoz(comando)))) {
            ignorar(comando);
            return;
        }
        confirmado = true;
        ignorados = 0;
        ultimoPedido = System.currentTimeMillis();
        if (regras.acaoPendente != null) {
            perguntar("“" + comando + "”\n" + resposta, regras.acaoPendente);
            return;
        }
        if (regras.abriuAlgo) conversando = false; // abriu um app: fora do modo atento, não fica ouvindo por cima dele
        if (resposta != null) {
            responder("“" + comando + "”\n" + resposta);
            return;
        }
        Cerebro cerebro = config.criarCerebro();
        if (cerebro == null) {
            responder("“" + comando + "”\nNão conheço esse comando. Ligue um cérebro nas Configurações para eu entender "
                    + "frases do seu jeito.");
            return;
        }
        // 1) pergunta ao cérebro qual comando conhecido a pessoa quis dizer
        bola.estado(BolaView.PENSANDO);
        dizer("“" + comando + "”\nPensando…", false);
        new Thread(() -> {
            // pedido de várias etapas vai direto para o agente (pula uma consulta à IA: ~1 a 2 s mais rápido)
            String traduzido = Interprete.ehTarefa(comando) ? null : Interprete.traduzir(config.criarCerebroRapido(), comando);
            ui.post(() -> {
                String resp = null;
                Regras r2 = new Regras(servico, null);
                if (traduzido != null) {
                    try { resp = r2.tentar(traduzido); } catch (Exception ignorado) { }
                }
                if (r2.acaoPendente != null) {
                    bola.estado(BolaView.PRONTO);
                    perguntar("“" + comando + "”\n(entendi: " + traduzido + ")\n" + resp, r2.acaoPendente);
                } else if (resp != null) {
                    if (r2.abriuAlgo) conversando = false;
                    bola.estado(BolaView.PRONTO);
                    responder("“" + comando + "”\n(entendi: " + traduzido + ")\n" + resp);
                } else {
                    // 2) não há comando pronto: modo agente
                    iniciarAgente(comando, cerebro);
                }
            });
        }, "cleitin-interprete").start();
    }

    private void iniciarAgente(String comando, Cerebro cerebro) {
        conversando = false; // o agente mexe nos apps: depois dele, não volta a ouvir sozinho
        bola.estado(BolaView.AGENTE);
        dizer("“" + comando + "”\nModo agente… (toque na bolinha para parar)", false);
        agente = new Agente(servico, cerebro, config.maxPassos());
        agente.executar(comando, new Agente.Ouvinte() {
            @Override
            public void progresso(String linha) {
                Teste.log("AGENTE", linha);
                ui.post(() -> { if (linha.startsWith("→")) mostrarBalao(linha, 0); });
            }

            @Override
            public void fim(String resposta, String uso) {
                ui.post(() -> {
                    agente = null;
                    bola.estado(BolaView.PRONTO);
                    responder("🤖 " + resposta);
                });
            }
        });
    }

    /** Faz uma pergunta de sim/não e ouve a resposta (mesmo com o modo conversa desligado). */
    private void perguntar(String texto, Runnable acao) {
        pendente = acao;
        ouvirDepoisDeFalar = true;
        if (!conversando) conversando = true;
        boolean vaiFalar = ttsPronto && config.falar();
        dizer(texto, true);
        if (!vaiFalar) ui.postDelayed(this::continuarConversa, 1500);
    }

    /** Resposta a um comando: fala e, no modo conversa, volta a ouvir quando terminar de falar. */
    private void responder(String texto) {
        ouvirDepoisDeFalar = conversando || atento;
        boolean vaiFalar = ttsPronto && config.falar();
        dizer(texto, true);
        if (!vaiFalar) ui.postDelayed(this::continuarConversa, 1500);
    }

    /** Mostra no balão e, se `falar`, diz em voz alta. */
    private void dizer(String texto, boolean falar) {
        Teste.log("DIZ", texto);
        mostrarBalao(texto, falar ? 8000 : 4000);
        if (falar && ttsPronto && config.falar() && !CleitinService.emLigacao(servico)) {
            String fala = texto.contains("\n") ? texto.substring(texto.indexOf('\n') + 1) : texto;
            fala = fala.replaceAll("[•“”\"→🤖📝💡📅]", " ");
            if (fala.length() > 300) fala = fala.substring(0, 300);
            Voz.aplicar(tts, config);
            tts.speak(fala, TextToSpeech.QUEUE_FLUSH, null, "bolha");
        }
    }

    private void mostrarBalao(String texto, long ms) {
        if (balao == null) return;
        ui.removeCallbacks(esconderBalao);
        balao.setText(texto);
        balao.setVisibility(View.VISIBLE);
        if (ms > 0) ui.postDelayed(esconderBalao, ms);
    }

    // ================================================================ util
    private GradientDrawable circulo(int cor) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(cor);
        g.setStroke(dp(2), Color.parseColor("#9FE1CB"));
        return g;
    }

    private int dp(int v) {
        return Math.round(v * servico.getResources().getDisplayMetrics().density);
    }
}
