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
                Voz.aplicar(tts, config);
                ttsPronto = true;
            }
        });
        adicionar("cleitin", "Pois não, " + Voz.tratamento(config) + "? Fale, digite ou toque numa ideia:");
        mostrarSugestoes();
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
    private LinearLayout etiquetas;
    private BolaView logo;

    private void montarTela() {
        int pad = dp(16);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);
        raiz.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#1A1440"), Tema.FUNDO, Tema.FUNDO}));
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Tema.FUNDO);

        // cabeçalho: logo + nome + engrenagem
        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        logo = new BolaView(this);
        topo.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout nomes = new LinearLayout(this);
        nomes.setOrientation(LinearLayout.VERTICAL);
        nomes.setPadding(dp(12), 0, 0, 0);
        TextView titulo = new TextView(this);
        titulo.setText("CleitinAI");
        titulo.setTextSize(22);
        titulo.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titulo.setTextColor(Tema.TEXTO);
        nomes.addView(titulo);
        TextView sub = new TextView(this);
        String versao = "";
        try { versao = " · v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignorado) { }
        sub.setText("Seu assistente no celular" + versao);
        sub.setTextSize(13);
        sub.setTextColor(Tema.TEXTO_2);
        nomes.addView(sub);
        topo.addView(nomes, new LinearLayout.LayoutParams(0, -2, 1));
        Button engrenagem = Tema.redondo(this, "⚙", Tema.CARTAO, Tema.CREME, 44);
        engrenagem.setContentDescription("Configurações");
        engrenagem.setOnClickListener(v -> startActivity(new Intent(this, ConfigActivity.class)));
        topo.addView(engrenagem, new LinearLayout.LayoutParams(dp(44), dp(44)));
        raiz.addView(topo);

        // etiquetas de estado
        android.widget.HorizontalScrollView rolaEtiquetas = new android.widget.HorizontalScrollView(this);
        rolaEtiquetas.setHorizontalScrollBarEnabled(false);
        etiquetas = new LinearLayout(this);
        etiquetas.setOrientation(LinearLayout.HORIZONTAL);
        rolaEtiquetas.addView(etiquetas);
        LinearLayout.LayoutParams lpe0 = new LinearLayout.LayoutParams(-1, -2);
        lpe0.topMargin = dp(14);
        raiz.addView(rolaEtiquetas, lpe0);

        // botões de configuração rápida
        botaoAcessibilidade = Tema.pilula(this, "Ativar acessibilidade", Tema.DOURADO, Tema.TINTA);
        botaoAcessibilidade.setOnClickListener(v -> explicarAcessibilidade());
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(-1, -2);
        lpa.topMargin = dp(12);
        raiz.addView(botaoAcessibilidade, lpa);

        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        botaoPermissoes = Tema.pilula(this, "Dar permissões", Tema.DOURADO, Tema.TINTA);
        botaoPermissoes.setOnClickListener(v -> requestPermissions(PERMISSOES, 20));
        Button botaoNotas = Tema.pilula(this, "📝  Notas", Tema.CARTAO, Tema.TEXTO);
        botaoNotas.setOnClickListener(v -> startActivity(new Intent(this, NotasActivity.class)));
        botaoBolha = Tema.pilula(this, "Bolinha", Tema.CARTAO, Tema.TEXTO);
        botaoBolha.setOnClickListener(v -> alternarBolha());
        linha.addView(botaoPermissoes, new LinearLayout.LayoutParams(0, -2, 1.2f));
        LinearLayout.LayoutParams lpn = new LinearLayout.LayoutParams(0, -2, 1);
        lpn.leftMargin = dp(8);
        linha.addView(botaoNotas, lpn);
        LinearLayout.LayoutParams lpbo = new LinearLayout.LayoutParams(0, -2, 1.2f);
        lpbo.leftMargin = dp(8);
        linha.addView(botaoBolha, lpbo);
        LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(-1, -2);
        lpl.topMargin = dp(10);
        raiz.addView(linha, lpl);

        // conversa
        rolagem = new ScrollView(this);
        rolagem.setVerticalScrollBarEnabled(false);
        rolagem.setFillViewport(true);
        conversa = new LinearLayout(this);
        conversa.setOrientation(LinearLayout.VERTICAL);
        conversa.setPadding(0, dp(12), 0, dp(8));
        rolagem.addView(conversa);
        raiz.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1));

        botaoParar = Tema.pilula(this, "■  Parar o agente", Tema.VERMELHO, Color.WHITE);
        botaoParar.setVisibility(View.GONE);
        botaoParar.setOnClickListener(v -> {
            if (agenteAtual != null) agenteAtual.parar();
            adicionar("sistema", "Pedindo para o agente parar…");
        });
        raiz.addView(botaoParar, new LinearLayout.LayoutParams(-1, -2));

        // barra de digitar: campo arredondado + microfone + enviar
        LinearLayout entrada = new LinearLayout(this);
        entrada.setOrientation(LinearLayout.HORIZONTAL);
        entrada.setGravity(Gravity.CENTER_VERTICAL);
        entrada.setPadding(dp(16), dp(4), dp(6), dp(4));
        entrada.setBackground(Tema.arredondado(Tema.CARTAO, dp(28), Tema.BORDA, dp(1)));

        campo = new EditText(this);
        campo.setHint("Fale ou digite um comando");
        campo.setHintTextColor(Tema.TEXTO_2);
        campo.setTextColor(Tema.TEXTO);
        campo.setTextSize(16);
        campo.setBackground(null);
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

        Button microfone = Tema.redondo(this, "🎤", Tema.CARTAO_2, Tema.TEXTO, 44);
        microfone.setContentDescription("Falar");
        microfone.setOnClickListener(v -> ouvir());
        LinearLayout.LayoutParams lpm = new LinearLayout.LayoutParams(dp(44), dp(44));
        lpm.leftMargin = dp(4);
        entrada.addView(microfone, lpm);

        botaoEnviar = Tema.redondo(this, "➤", Tema.DOURADO, Tema.TINTA, 44);
        botaoEnviar.setContentDescription("Enviar");
        botaoEnviar.setOnClickListener(v -> enviarCampo());
        LinearLayout.LayoutParams lpe = new LinearLayout.LayoutParams(dp(44), dp(44));
        lpe.leftMargin = dp(6);
        entrada.addView(botaoEnviar, lpe);

        LinearLayout.LayoutParams lpen = new LinearLayout.LayoutParams(-1, -2);
        lpen.topMargin = dp(8);
        raiz.addView(entrada, lpen);
        Telas.respeitarBarras(raiz, pad);
        setContentView(raiz);
    }

    /** Sugestões que dá para tocar, logo depois da saudação. */
    private void mostrarSugestoes() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        String[] ideias = {"o que você sabe fazer?", "liga a lanterna", "anota comprar pão", "o que eu tenho amanhã?",
                "toca lofi no Spotify"};
        for (String ideia : ideias) {
            TextView t = new TextView(this);
            t.setText(ideia);
            t.setTextSize(13);
            t.setTextColor(Tema.CREME);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            t.setBackground(Tema.arredondado(Color.TRANSPARENT, dp(18), Tema.BORDA, dp(1)));
            t.setOnClickListener(v -> processar(ideia));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            l.addView(t, lp);
        }
        hs.addView(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        conversa.addView(hs, lp);
    }

    private void adicionar(String quem, String texto) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setTextSize(quem.equals("passo") || quem.equals("sistema") ? 13 : 16);
        tv.setLineSpacing(dp(2), 1f);
        tv.setTextIsSelectable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(8);
        float r = dp(18);
        GradientDrawable fundo = new GradientDrawable();
        switch (quem) {
            case "voce":
                fundo.setColor(Tema.DOURADO);
                fundo.setCornerRadii(new float[]{r, r, dp(4), dp(4), r, r, r, r});
                tv.setTextColor(Tema.TINTA);
                lp.gravity = Gravity.END;
                lp.leftMargin = dp(56);
                tv.setPadding(dp(14), dp(10), dp(14), dp(10));
                break;
            case "cleitin":
                fundo.setColor(Tema.CARTAO);
                fundo.setStroke(dp(1), Tema.BORDA);
                fundo.setCornerRadii(new float[]{dp(4), dp(4), r, r, r, r, r, r});
                tv.setTextColor(Tema.TEXTO);
                lp.rightMargin = dp(40);
                tv.setPadding(dp(14), dp(10), dp(14), dp(10));
                break;
            default: // passo, sistema
                fundo.setColor(Color.TRANSPARENT);
                tv.setTextColor(Tema.TEXTO_2);
                tv.setPadding(dp(6), dp(2), dp(6), dp(2));
        }
        tv.setBackground(fundo);
        conversa.addView(tv, lp);
        rolagem.post(() -> rolagem.fullScroll(View.FOCUS_DOWN));
    }

    private static final String[] PERMISSOES = {
            android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.READ_CONTACTS,
            android.Manifest.permission.READ_CALENDAR,
            android.Manifest.permission.WRITE_CALENDAR,
            android.Manifest.permission.ANSWER_PHONE_CALLS};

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
                ? "Bolinha ligada! Em qualquer app: toque nela para falar, segure para digitar. Arraste para mudar de lugar."
                : "Bolinha desligada.");
        atualizarStatus();
    }

    private void atualizarStatus() {
        boolean acess = CleitinService.ativo();
        botaoPermissoes.setVisibility(faltaPermissao() ? View.VISIBLE : View.GONE);
        botaoBolha.setText(config.bolha() ? "◉  Bolinha: on" : "○  Bolinha: off");
        Cerebro c = config.criarCerebro();
        etiquetas.removeAllViews();
        etiqueta(acess ? "Acessibilidade ✓" : "Acessibilidade desligada", acess);
        etiqueta(c == null ? "Só comandos rápidos" : (c instanceof CerebroFila ? "IA automática ✓" : "IA: " + c.nome()), c != null);
        if (VigiaService.rodando()) etiqueta("Ouvindo \"Cleitin\" ✓", true);
        botaoAcessibilidade.setVisibility(acess ? View.GONE : View.VISIBLE);
    }

    private void etiqueta(String texto, boolean ok) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(6);
        etiquetas.addView(Tema.etiqueta(this, texto, ok), lp);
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
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Pois não, " + Voz.tratamento(config) + "?");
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
            Voz.aplicar(tts, config); // pega a voz escolhida nas Configurações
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
            // pedido de várias etapas vai direto para o agente (pula uma consulta à IA: ~1 a 2 s mais rápido)
            String traduzido = Interprete.ehTarefa(comando) ? null : Interprete.traduzir(config.criarCerebroRapido(), comando);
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
