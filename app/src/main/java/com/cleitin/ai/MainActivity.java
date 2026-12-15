package com.cleitin.ai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/** Tela principal: conversa com o Cleitin por texto ou voz. */
public class MainActivity extends Activity {

    private static final int REQ_VOZ = 1;

    private static final int VERDE = Color.parseColor("#1D9E75");
    private static final int VERDE_ESCURO = Color.parseColor("#0F6E56");
    private static final int CINZA = Color.parseColor("#9A9A9A");

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout conversa;
    private ScrollView rolagem;
    private EditText campo;
    private TextView status;
    private Button botaoAcessibilidade, botaoParar, botaoEnviar, botaoPermissoes, botaoBolha;
    private TextToSpeech tts;
    private boolean ttsPronto = false;
    private Config config;
    private Regras regras;
    private Agente agenteAtual;
    private boolean ouvirAoAbrir = false;

    @Override
    protected void onCreate(Bundle salvo) {
        super.onCreate(salvo);
        config = new Config(this);
        regras = new Regras(this);
        montarTela();
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("pt", "BR"));
                ttsPronto = true;
            }
        });
        adicionar("cleitin", "Pois não, chefe? Diga um comando ou pergunte \"o que você sabe fazer?\".");
        tratarIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        tratarIntent(intent);
    }

    private void tratarIntent(Intent intent) {
        if (intent == null) return;
        String comando = intent.getStringExtra("comando");
        if (comando != null && !comando.trim().isEmpty()) {
            processar(comando);
        } else if (Intent.ACTION_ASSIST.equals(intent.getAction())
                || "android.intent.action.VOICE_COMMAND".equals(intent.getAction())) {
            ouvirAoAbrir = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarStatus();
        // depois de reiniciar o celular, religa a palavra de ativação ao abrir o app
        if (config.vigia() && !VigiaService.rodando()) ConfigActivity.aplicarVigia(this, config);
        if (ouvirAoAbrir) {
            ouvirAoAbrir = false;
            ouvir();
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    // ================================================================ interface
    private void montarTela() {
        int pad = dp(12);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);
        raiz.setBackgroundColor(Color.parseColor("#111413"));

        TextView titulo = new TextView(this);
        titulo.setText("CleitinAI");
        titulo.setTextSize(24);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(Color.parseColor("#9FE1CB"));
        raiz.addView(titulo);

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(CINZA);
        status.setPadding(0, dp(2), 0, dp(8));
        raiz.addView(status);

        LinearLayout linhaBotoes = new LinearLayout(this);
        linhaBotoes.setOrientation(LinearLayout.HORIZONTAL);
        botaoAcessibilidade = botao("Ativar acessibilidade", VERDE_ESCURO);
        botaoAcessibilidade.setOnClickListener(v -> explicarAcessibilidade());
        Button botaoConfig = botao("Configurações", Color.parseColor("#2C2C2C"));
        botaoConfig.setOnClickListener(v -> startActivity(new Intent(this, ConfigActivity.class)));
        linhaBotoes.addView(botaoAcessibilidade, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lpc = new LinearLayout.LayoutParams(0, -2, 1);
        lpc.leftMargin = dp(8);
        linhaBotoes.addView(botaoConfig, lpc);
        raiz.addView(linhaBotoes);

        LinearLayout linha2 = new LinearLayout(this);
        linha2.setOrientation(LinearLayout.HORIZONTAL);
        linha2.setPadding(0, dp(8), 0, 0);
        botaoPermissoes = botao("Dar permissões", VERDE_ESCURO);
        botaoPermissoes.setOnClickListener(v -> requestPermissions(PERMISSOES, 20));
        Button botaoNotas = botao("Notas", Color.parseColor("#2C2C2C"));
        botaoNotas.setOnClickListener(v -> startActivity(new Intent(this, NotasActivity.class)));
        botaoBolha = botao("Bolinha", Color.parseColor("#2C2C2C"));
        botaoBolha.setOnClickListener(v -> alternarBolha());
        linha2.addView(botaoPermissoes, new LinearLayout.LayoutParams(0, -2, 1.3f));
        LinearLayout.LayoutParams lpn = new LinearLayout.LayoutParams(0, -2, 1);
        lpn.leftMargin = dp(8);
        linha2.addView(botaoNotas, lpn);
        LinearLayout.LayoutParams lpbo = new LinearLayout.LayoutParams(0, -2, 1);
        lpbo.leftMargin = dp(8);
        linha2.addView(botaoBolha, lpbo);
        raiz.addView(linha2);

        rolagem = new ScrollView(this);
        conversa = new LinearLayout(this);
        conversa.setOrientation(LinearLayout.VERTICAL);
        conversa.setPadding(0, dp(8), 0, dp(8));
        rolagem.addView(conversa);
        raiz.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1));

        botaoParar = botao("Parar o agente", Color.parseColor("#A32D2D"));
        botaoParar.setVisibility(View.GONE);
        botaoParar.setOnClickListener(v -> {
            if (agenteAtual != null) agenteAtual.parar();
            adicionar("sistema", "Pedindo para o agente parar…");
        });
        raiz.addView(botaoParar);

        LinearLayout entrada = new LinearLayout(this);
        entrada.setOrientation(LinearLayout.HORIZONTAL);
        entrada.setGravity(Gravity.CENTER_VERTICAL);
        entrada.setPadding(0, dp(6), 0, 0);

        campo = new EditText(this);
        campo.setHint("Fale ou digite um comando");
        campo.setHintTextColor(CINZA);
        campo.setTextColor(Color.WHITE);
        campo.setSingleLine(true);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.setImeOptions(EditorInfo.IME_ACTION_SEND);
        campo.setOnEditorActionListener((v, acao, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (acao == EditorInfo.IME_ACTION_SEND || enter) {
                enviarCampo();
                return true;
            }
            return false;
        });
        entrada.addView(campo, new LinearLayout.LayoutParams(0, -2, 1));

        Button microfone = botao("🎤", VERDE_ESCURO);
        microfone.setOnClickListener(v -> ouvir());
        LinearLayout.LayoutParams lpm = new LinearLayout.LayoutParams(dp(52), -2);
        lpm.leftMargin = dp(6);
        entrada.addView(microfone, lpm);

        botaoEnviar = botao("Enviar", VERDE);
        botaoEnviar.setOnClickListener(v -> enviarCampo());
        LinearLayout.LayoutParams lpe = new LinearLayout.LayoutParams(-2, -2);
        lpe.leftMargin = dp(6);
        entrada.addView(botaoEnviar, lpe);

        raiz.addView(entrada);
        Telas.respeitarBarras(raiz, pad);
        setContentView(raiz);
    }

    private Button botao(String texto, int cor) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(cor);
        fundo.setCornerRadius(dp(10));
        b.setBackground(fundo);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        return b;
    }

    private void adicionar(String quem, String texto) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setTextSize(quem.equals("passo") ? 13 : 16);
        tv.setTextIsSelectable(true);
        GradientDrawable fundo = new GradientDrawable();
        fundo.setCornerRadius(dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(6);
        switch (quem) {
            case "voce":
                fundo.setColor(Color.parseColor("#0F6E56"));
                tv.setTextColor(Color.WHITE);
                lp.gravity = Gravity.END;
                lp.leftMargin = dp(48);
                break;
            case "cleitin":
                fundo.setColor(Color.parseColor("#232826"));
                tv.setTextColor(Color.parseColor("#E1F5EE"));
                lp.rightMargin = dp(48);
                break;
            default: // passo, sistema
                fundo.setColor(Color.TRANSPARENT);
                tv.setTextColor(CINZA);
        }
        tv.setBackground(fundo);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        conversa.addView(tv, lp);
        rolagem.post(() -> rolagem.fullScroll(View.FOCUS_DOWN));
    }

    private static final String[] PERMISSOES = {
            android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.READ_CONTACTS,
            android.Manifest.permission.READ_CALENDAR,
            android.Manifest.permission.WRITE_CALENDAR};

    private boolean faltaPermissao() {
        for (String p : PERMISSOES) {
            if (checkSelfPermission(p) != android.content.pm.PackageManager.PERMISSION_GRANTED) return true;
        }
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        atualizarStatus();
    }

    private void alternarBolha() {
        if (!CleitinService.ativo()) {
            adicionar("cleitin", "A bolinha aparece quando a acessibilidade está ativa.");
            explicarAcessibilidade();
            return;
        }
        boolean ligar = !config.bolha();
        config.bolha(ligar);
        CleitinService.get().mostrarBolha(ligar);
        adicionar("cleitin", ligar
                ? "Bolinha ligada! Toque nela em qualquer app para falar comigo. Arraste para mudar de lugar, segure para abrir o app."
                : "Bolinha desligada.");
        atualizarStatus();
    }

    private void atualizarStatus() {
        boolean acess = CleitinService.ativo();
        botaoPermissoes.setVisibility(faltaPermissao() ? View.VISIBLE : View.GONE);
        botaoBolha.setText(config.bolha() ? "Bolinha: on" : "Bolinha: off");
        Cerebro c = config.criarCerebro();
        status.setText("Acessibilidade: " + (acess ? "ativa ✓" : "desligada")
                + "   ·   Cérebro: " + (c == null ? "nenhum (só comandos rápidos)" : c.nome())
                + (VigiaService.rodando() ? "   ·   Ouvindo \"Cleitin\" ✓" : ""));
        botaoAcessibilidade.setVisibility(acess ? View.GONE : View.VISIBLE);
    }

    private void explicarAcessibilidade() {
        new AlertDialog.Builder(this)
                .setTitle("Ativar o CleitinAI")
                .setMessage("Para ler a tela e tocar por você, o Cleitin usa o serviço de acessibilidade.\n\n"
                        + "1. Na próxima tela, toque em \"Aplicativos instalados\" (ou \"Serviços instalados\").\n"
                        + "2. Toque em CleitinAI e ative.\n\n"
                        + "Se aparecer \"Configuração restrita\": abra Configurações → Aplicativos → CleitinAI, "
                        + "toque nos três pontinhos (⋮) no canto e em \"Permitir configurações restritas\". "
                        + "Depois volte aqui e tente de novo.")
                .setPositiveButton("Abrir acessibilidade", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton("Informações do app", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Agora não", null)
                .show();
    }

    // ================================================================ voz
    private void ouvir() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fala, chefe");
        try {
            startActivityForResult(i, REQ_VOZ);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Este celular não tem reconhecimento de voz instalado.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent dados) {
        super.onActivityResult(req, res, dados);
        if (req == REQ_VOZ && res == RESULT_OK && dados != null) {
            ArrayList<String> r = dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) processar(r.get(0));
        }
    }

    private void falar(String texto) {
        if (ttsPronto && config.falar()) {
            String limpo = texto.replaceAll("[•\"→💭]", " ");
            if (limpo.length() > 300) limpo = limpo.substring(0, 300);
            tts.speak(limpo, TextToSpeech.QUEUE_FLUSH, null, "cleitin");
        }
    }

    // ================================================================ comandos
    private void enviarCampo() {
        String t = campo.getText().toString().trim();
        if (t.isEmpty()) return;
        campo.setText("");
        processar(t);
    }

    private void processar(String comando) {
        adicionar("voce", comando);
        if (agenteAtual != null) {
            adicionar("cleitin", "Ainda estou fazendo o pedido anterior. Toque em \"Parar o agente\" se quiser cancelar.");
            return;
        }
        String resposta;
        try {
            resposta = regras.tentar(comando);
        } catch (Exception e) {
            resposta = "Deu um erro nesse comando: " + e.getMessage();
        }
        if (regras.acaoPendente != null) {
            confirmar(regras.perguntaPendente, regras.acaoPendente);
            return;
        }
        if (resposta != null) {
            adicionar("cleitin", resposta);
            falar(resposta);
            return;
        }
        Cerebro cerebro = config.criarCerebro();
        if (cerebro == null) {
            String msg = "Não conheço esse comando ainda. Ligue um cérebro em Configurações (Claude ou Ollama) para eu "
                    + "entender frases do seu jeito. Diga \"o que você sabe fazer?\" para ver os comandos rápidos.";
            adicionar("cleitin", msg);
            falar("Não conheço esse comando ainda.");
            return;
        }
        adicionar("sistema", "Pensando…");
        botaoEnviar.setEnabled(false);
        new Thread(() -> {
            String traduzido = Interprete.traduzir(config.criarCerebroRapido(), comando);
            ui.post(() -> {
                botaoEnviar.setEnabled(true);
                String resp = null;
                if (traduzido != null) {
                    try { resp = regras.tentar(traduzido); } catch (Exception ignorado) { }
                }
                if (regras.acaoPendente != null) {
                    adicionar("passo", "entendi: " + traduzido);
                    confirmar(regras.perguntaPendente, regras.acaoPendente);
                } else if (resp != null) {
                    adicionar("passo", "entendi: " + traduzido);
                    adicionar("cleitin", resp);
                    falar(resp);
                } else {
                    iniciarAgente(comando, cerebro);
                }
            });
        }, "cleitin-interprete").start();
    }

    private void iniciarAgente(String comando, Cerebro cerebro) {
        if (!CleitinService.ativo()) {
            adicionar("cleitin", "Para o modo agente, ative a acessibilidade primeiro.");
            explicarAcessibilidade();
            return;
        }
        adicionar("sistema", "Modo agente com " + cerebro.nome() + "…");
        botaoParar.setVisibility(View.VISIBLE);
        botaoEnviar.setEnabled(false);
        agenteAtual = new Agente(this, cerebro, config.maxPassos());
        agenteAtual.executar(comando, new Agente.Ouvinte() {
            @Override
            public void progresso(String linha) {
                ui.post(() -> {
                    adicionar("passo", linha);
                    if (linha.startsWith("→")) Toast.makeText(MainActivity.this, "Cleitin " + linha, Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void fim(String resposta, String uso) {
                ui.post(() -> {
                    agenteAtual = null;
                    botaoParar.setVisibility(View.GONE);
                    botaoEnviar.setEnabled(true);
                    adicionar("cleitin", "🤖 " + resposta);
                    if (uso != null && !uso.isEmpty()) adicionar("passo", "📊 " + uso);
                    Toast.makeText(MainActivity.this, "Cleitin: " + resposta, Toast.LENGTH_LONG).show();
                    falar(resposta);
                });
            }
        });
    }

    private void confirmar(String pergunta, Runnable acao) {
        adicionar("cleitin", pergunta);
        falar(pergunta);
        new AlertDialog.Builder(this)
                .setMessage(pergunta)
                .setPositiveButton("Sim", (d, w) -> acao.run())
                .setNegativeButton("Não", (d, w) -> adicionar("cleitin", "Ok, cancelei."))
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
