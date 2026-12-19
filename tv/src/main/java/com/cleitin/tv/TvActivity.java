package com.cleitin.tv;

import android.app.Activity;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tela do Cleitin TV. Ao abrir, já começa a ouvir (pelo microfone do controle). Para pedir de novo, aperte OK
 * no controle (o botão "Falar" fica com o foco). Feita para o controle remoto: botões grandes e com foco.
 */
public class TvActivity extends Activity {
    private static final int OUVIR = 1;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private boolean ttsPronto = false;
    private LinearLayout conversa;
    private ScrollView rolagem;
    private BolaView logo;
    private TextView estado;
    private Button falar;
    private boolean ouvirAoAbrir = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        montarTela();
        tts = new TextToSpeech(this, st -> {
            ttsPronto = st == TextToSpeech.SUCCESS;
            if (ttsPronto) {
                tts.setLanguage(new Locale("pt", "BR"));
                tts.setPitch(0.85f);
            }
        });
        adicionar("cleitin", "Pois não, senhor? Aperte OK no controle (ou o botão Falar) e diga o que quer.");
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarEstado();
        if (ouvirAoAbrir) {
            ouvirAoAbrir = false;
            ui.postDelayed(this::ouvir, 600); // abriu o Cleitin: já escuta
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        ouvirAoAbrir = true; // aberto de novo pelo menu da TV ou pelo Google: escuta de novo
    }

    @Override
    protected void onDestroy() {
        if (reconhecedor != null) reconhecedor.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    // ================================================================ tela
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void montarTela() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.HORIZONTAL);
        raiz.setPadding(dp(48), dp(32), dp(48), dp(32));
        raiz.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#1E1748"), Tema.FUNDO}));

        // esquerda: logo, nome, estado, botões
        LinearLayout esq = new LinearLayout(this);
        esq.setOrientation(LinearLayout.VERTICAL);
        esq.setGravity(Gravity.CENTER_HORIZONTAL);
        logo = new BolaView(this);
        esq.addView(logo, new LinearLayout.LayoutParams(dp(140), dp(140)));
        TextView nome = new TextView(this);
        nome.setText("Cleitin TV");
        nome.setTextSize(30);
        nome.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nome.setTextColor(Tema.TEXTO);
        nome.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpn = new LinearLayout.LayoutParams(-1, -2);
        lpn.topMargin = dp(12);
        esq.addView(nome, lpn);
        estado = new TextView(this);
        estado.setTextSize(15);
        estado.setTextColor(Tema.TEXTO_2);
        estado.setGravity(Gravity.CENTER);
        esq.addView(estado, new LinearLayout.LayoutParams(-1, -2));

        falar = botao("🎤  Falar", true);
        falar.setOnClickListener(v -> ouvir());
        esq.addView(falar, margem(24));
        Button ajuda = botao("O que eu sei fazer", false);
        ajuda.setOnClickListener(v -> executar(Comandos.a(Comandos.Tipo.AJUDA), "o que você sabe fazer"));
        esq.addView(ajuda, margem(12));
        Button acess = botao("Ativar acessibilidade", false);
        acess.setOnClickListener(v -> abrirAcessibilidade());
        esq.addView(acess, margem(12));
        Button mic = botao("Testar microfone", false);
        mic.setOnClickListener(v -> testarMicrofone());
        esq.addView(mic, margem(12));
        Button claude = botao("Chave do Claude", false);
        claude.setOnClickListener(v -> pedirChave());
        esq.addView(claude, margem(12));
        raiz.addView(esq, new LinearLayout.LayoutParams(dp(300), -1));

        // direita: conversa
        rolagem = new ScrollView(this);
        rolagem.setFocusable(false);
        conversa = new LinearLayout(this);
        conversa.setOrientation(LinearLayout.VERTICAL);
        conversa.setPadding(dp(40), 0, 0, 0);
        rolagem.addView(conversa);
        raiz.addView(rolagem, new LinearLayout.LayoutParams(0, -1, 1));

        setContentView(raiz);
        falar.requestFocus();
    }

    private LinearLayout.LayoutParams margem(int topo) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(260), -2);
        lp.topMargin = dp(topo);
        return lp;
    }

    /** Botão grande que mostra claramente quando está com o foco do controle. */
    private Button botao(String texto, boolean principal) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setFocusable(true);
        b.setStateListAnimator(null);
        b.setPadding(dp(20), dp(14), dp(20), dp(14));
        android.graphics.drawable.StateListDrawable fundo = new android.graphics.drawable.StateListDrawable();
        fundo.addState(new int[]{android.R.attr.state_focused}, Tema.arredondado(Tema.DOURADO, dp(28), Tema.CREME, dp(3)));
        fundo.addState(new int[]{}, Tema.arredondado(principal ? Tema.DOURADO_ESCURO : Tema.CARTAO_2, dp(28)));
        b.setBackground(fundo);
        b.setTextColor(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {}},
                new int[]{Tema.TINTA, principal ? Tema.TINTA : Tema.TEXTO}));
        return b;
    }

    private void adicionar(String quem, String texto) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setTextSize(quem.equals("voce") ? 22 : 20);
        tv.setTextColor(quem.equals("voce") ? Tema.TINTA : Tema.TEXTO);
        tv.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable g = Tema.arredondado(quem.equals("voce") ? Tema.DOURADO : Tema.CARTAO, dp(20));
        tv.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(12);
        lp.gravity = quem.equals("voce") ? Gravity.END : Gravity.START;
        conversa.addView(tv, lp);
        while (conversa.getChildCount() > 30) conversa.removeViewAt(0);
        rolagem.post(() -> rolagem.fullScroll(View.FOCUS_DOWN));
    }

    private void atualizarEstado() {
        String a = TvService.get() != null ? "Acessibilidade ✓" : "Acessibilidade desligada";
        String c = TvIA.chave(this).isEmpty() ? "Claude: sem chave" : "Claude ✓";
        String v = "";
        try { v = "  ·  v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignorado) { }
        estado.setText(a + "\n" + c + v);
    }

    private void dizer(String texto) {
        adicionar("cleitin", texto);
        if (ttsPronto) {
            String fala = texto.replaceAll("[•✓🎤]", "").replace("\n", ". ");
            tts.speak(fala, TextToSpeech.QUEUE_FLUSH, null, "tv");
        }
    }

    // ================================================================ ouvir
    @Override
    public boolean onKeyDown(int codigo, KeyEvent e) {
        // botão de busca/microfone do controle, quando a TV deixa o app receber
        if (codigo == KeyEvent.KEYCODE_SEARCH || codigo == KeyEvent.KEYCODE_VOICE_ASSIST) {
            ouvir();
            return true;
        }
        return super.onKeyDown(codigo, e);
    }

    private android.speech.SpeechRecognizer reconhecedor;
    private boolean ouvindo = false;

    private void ouvir() {
        if (ttsPronto) tts.stop();
        if (ouvindo) return;
        // 1º jeito: ouvir aqui dentro (mostra o que aconteceu, inclusive quando não chega som)
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                && android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            ouvirAqui();
            return;
        }
        ouvirPeloGoogle();
    }

    private void ouvirAqui() {
        if (reconhecedor == null) {
            reconhecedor = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
            reconhecedor.setRecognitionListener(new android.speech.RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle p) { estado.setText("🎤 Ouvindo… pode falar"); }
                @Override public void onBeginningOfSpeech() { estado.setText("🎤 Ouvindo você…"); }
                @Override public void onRmsChanged(float db) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { estado.setText("Entendendo…"); }
                @Override public void onPartialResults(Bundle p) { }
                @Override public void onEvent(int t, Bundle p) { }
                @Override public void onError(int erro) {
                    ouvindo = false;
                    logo.estado(BolaView.PRONTO);
                    atualizarEstado();
                    if (erro == android.speech.SpeechRecognizer.ERROR_NO_MATCH || erro == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        dizer("Não ouvi nada, senhor. Se você falou, o microfone do controle pode não estar chegando até mim: "
                                + "toque em \"Testar microfone\".");
                    } else if (erro == android.speech.SpeechRecognizer.ERROR_AUDIO || erro == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        dizer("Não consegui usar o microfone (erro " + erro + "). Vou tentar pelo Google.");
                        ouvirPeloGoogle();
                    } else {
                        dizer("O reconhecimento de voz deu erro " + erro + ". Vou tentar pelo Google.");
                        ouvirPeloGoogle();
                    }
                }
                @Override public void onResults(Bundle r) {
                    ouvindo = false;
                    logo.estado(BolaView.PRONTO);
                    atualizarEstado();
                    ArrayList<String> l = r.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                    if (l == null || l.isEmpty()) { dizer("Não entendi, senhor."); return; }
                    receber(l.get(0));
                }
            });
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        ouvindo = true;
        logo.estado(BolaView.OUVINDO);
        estado.setText("Preparando o microfone…");
        try {
            reconhecedor.startListening(i);
        } catch (Exception e) {
            ouvindo = false;
            ouvirPeloGoogle();
        }
    }

    private void receber(String falado) {
        adicionar("voce", falado);
        executar(Comandos.interpretar(falado, this::appInstalado), falado);
    }

    private void ouvirPeloGoogle() {
        if (ouvindo) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Pois não, senhor?");
        logo.estado(BolaView.OUVINDO);
        try {
            startActivityForResult(i, OUVIR);
        } catch (ActivityNotFoundException e) {
            logo.estado(BolaView.PRONTO);
            dizer("Esta TV não tem o reconhecimento de voz do Google. Atualize o app \"Google\" pela Play Store da TV.");
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != OUVIR) return;
        logo.estado(BolaView.PRONTO);
        if (resultado != RESULT_OK || dados == null) {
            dizer("Não ouvi nada, senhor. Toque em \"Testar microfone\" para ver se o som do controle chega até mim.");
            return;
        }
        ArrayList<String> r = dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty()) { dizer("Não entendi, senhor."); return; }
        receber(r.get(0));
    }

    // ================================================================ fazer
    private void executar(Comandos.Acao a, String falado) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        TvService s = TvService.get();
        switch (a.tipo) {
            case AJUDA: dizer(Comandos.AJUDA_TEXTO); break;
            case RESPOSTA: dizer(a.arg); break;
            case ABRIR: {
                String nome = abrirApp(a.arg);
                dizer(nome != null ? "Abrindo " + nome + "." : "Não achei o app \"" + a.arg + "\" nesta TV.");
                break;
            }
            case YOUTUBE: dizer(procurarNoYoutube(a.arg) ? "Procurando \"" + a.arg + "\" no YouTube." : "Não consegui abrir o YouTube."); break;
            case NETFLIX: dizer(procurarNaNetflix(a.arg) ? "Procurando \"" + a.arg + "\" na Netflix." : "Não consegui abrir a Netflix."); break;
            case VOLUME_MAIS: case VOLUME_MENOS: {
                int dir = a.tipo == Comandos.Tipo.VOLUME_MAIS ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
                for (int k = 0; k < Math.max(1, a.n); k++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
                adicionar("cleitin", a.tipo == Comandos.Tipo.VOLUME_MAIS ? "Aumentei o volume." : "Diminuí o volume.");
                break;
            }
            case VOLUME_EM: {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int v = Math.min(max, Math.round(max * Math.min(100, a.n) / 100f)); // "volume 20" = 20% do máximo
                am.setStreamVolume(AudioManager.STREAM_MUSIC, v, AudioManager.FLAG_SHOW_UI);
                adicionar("cleitin", "Volume em " + a.n + ".");
                break;
            }
            case MUDO: am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); adicionar("cleitin", "Mudo."); break;
            case SEM_MUDO: am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI); dizer("Som de volta."); break;
            case PAUSA: tecla(am, KeyEvent.KEYCODE_MEDIA_PAUSE); adicionar("cleitin", "Pausei."); break;
            case CONTINUA: tecla(am, KeyEvent.KEYCODE_MEDIA_PLAY); adicionar("cleitin", "Continuando."); break;
            case PLAY_PAUSE: tecla(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case PROXIMO: tecla(am, KeyEvent.KEYCODE_MEDIA_NEXT); adicionar("cleitin", "Próximo."); break;
            case ANTERIOR: tecla(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS); adicionar("cleitin", "Anterior."); break;
            case AVANCAR: case RETROCEDER: {
                // a maioria dos apps pula 10 s por toque
                int vezes = Math.max(1, Math.round(a.n / 10f));
                int k = a.tipo == Comandos.Tipo.AVANCAR ? KeyEvent.KEYCODE_MEDIA_FAST_FORWARD : KeyEvent.KEYCODE_MEDIA_REWIND;
                for (int j = 0; j < vezes; j++) tecla(am, k);
                adicionar("cleitin", (a.tipo == Comandos.Tipo.AVANCAR ? "Avancei " : "Voltei ") + a.n + " segundos.");
                break;
            }
            case VOLTAR: if (s != null && s.voltar()) adicionar("cleitin", "Voltei."); else semAcessibilidade(); break;
            case INICIO: if (s != null && s.inicio()) adicionar("cleitin", "Tela inicial."); else { irParaInicio(); } break;
            case DESCER: case SUBIR:
                if (s == null) semAcessibilidade();
                else adicionar("cleitin", s.rolar(a.tipo == Comandos.Tipo.DESCER) ? "Pronto." : "Não achei uma lista para rolar.");
                break;
            case CLICAR:
                if (s == null) semAcessibilidade();
                else dizer(s.clicar(a.arg) ? "Cliquei em \"" + a.arg + "\"." : "Não achei \"" + a.arg + "\" na tela.");
                break;
            case DESLIGAR:
                dizer("Boa noite, senhor.");
                ui.postDelayed(() -> {
                    if (s == null || !s.desligarTela()) dizer("Não consegui desligar por aqui. Use o botão do controle.");
                }, 1500);
                break;
            case CONFIGURACOES: abrir(new Intent(Settings.ACTION_SETTINGS)); dizer("Abrindo as configurações."); break;
            default: perguntarAoClaude(falado);
        }
    }

    /** Frase fora da lista: o Claude traduz para um comando da TV ou responde a pergunta. */
    private void perguntarAoClaude(String falado) {
        if (TvIA.chave(this).isEmpty()) {
            dizer("Ainda não sei fazer isso: \"" + falado + "\". Diga \"o que você sabe fazer\", ou coloque a chave do Claude "
                    + "para eu entender mais coisas.");
            return;
        }
        logo.estado(BolaView.PENSANDO);
        StringBuilder apps = new StringBuilder();
        for (String[] a : appsDaTv()) if (!a[1].equals(getPackageName())) apps.append(a[2]).append(", ");
        new Thread(() -> {
            String[] r;
            try {
                r = TvIA.pensar(this, falado, apps.toString());
            } catch (Exception e) {
                r = new String[]{null, "Não consegui falar com o Claude: " + e.getMessage()};
            }
            String[] fr = r;
            ui.post(() -> {
                logo.estado(BolaView.PRONTO);
                if (fr[0] != null) {
                    Comandos.Acao a = Comandos.interpretar(fr[0], this::appInstalado);
                    if (a.tipo != Comandos.Tipo.NADA) {
                        if (!fr[1].isEmpty()) adicionar("cleitin", "🤖 " + fr[1]);
                        executar(a, fr[0]);
                        return;
                    }
                }
                dizer(fr[1].isEmpty() ? "Não sei fazer isso na TV, senhor." : fr[1]);
            });
        }, "cleitin-tv-claude").start();
    }

    /** Grava 3 segundos e diz se chegou som (para saber se o microfone do controle funciona com o app). */
    private void testarMicrofone() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7);
            dizer("Permita o microfone e toque em Testar de novo.");
            return;
        }
        dizer("Fale alguma coisa por 3 segundos…");
        new Thread(() -> {
            int pico = -1;
            String erro = null;
            android.media.AudioRecord ar = null;
            try {
                int min = android.media.AudioRecord.getMinBufferSize(16000, android.media.AudioFormat.CHANNEL_IN_MONO,
                        android.media.AudioFormat.ENCODING_PCM_16BIT);
                ar = new android.media.AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                        android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 16000));
                ar.startRecording();
                short[] buf = new short[1600];
                long fim = System.currentTimeMillis() + 3500;
                pico = 0;
                while (System.currentTimeMillis() < fim) {
                    int n = ar.read(buf, 0, buf.length);
                    for (int k = 0; k < n; k++) pico = Math.max(pico, Math.abs(buf[k]));
                }
            } catch (Exception e) {
                erro = e.getMessage();
            } finally {
                if (ar != null) { try { ar.stop(); } catch (Exception ignorado) { } ar.release(); }
            }
            int p = pico;
            String er = erro;
            ui.post(() -> {
                if (er != null || p < 0) dizer("Esta TV não deixou o app usar o microfone (" + er + ").");
                else if (p < 300) dizer("Não chegou som nenhum (nível " + p + "). O microfone do controle provavelmente só liga "
                        + "quando você segura o botão do microfone ou do Assistente.");
                else dizer("O microfone funciona (nível " + p + "). ✓");
            });
        }, "cleitin-tv-mic").start();
    }

    /** Digitar a chave com o controle (ou usar o comando ADB que aparece na tela). */
    private void pedirChave() {
        android.widget.EditText campo = new android.widget.EditText(this);
        campo.setHint("sk-ant-...");
        campo.setText(TvIA.chave(this));
        campo.setSingleLine(true);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Chave do Claude")
                .setMessage("Digite a chave, ou mais fácil: no notebook, com o ADB conectado na TV, rode:\n"
                        + "adb shell am broadcast -n com.cleitin.tv/.TvChave -a com.cleitin.tv.CHAVE --es chave \"SUA_CHAVE\"")
                .setView(campo)
                .setPositiveButton("Salvar", (d, w) -> {
                    TvIA.salvar(this, campo.getText().toString(), null);
                    atualizarEstado();
                    dizer(TvIA.chave(this).isEmpty() ? "Chave apagada." : "Chave do Claude salva. ✓");
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void semAcessibilidade() {
        dizer("Para isso preciso da acessibilidade ligada. Toque em \"Ativar acessibilidade\".");
    }

    private void tecla(AudioManager am, int codigo) {
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, codigo));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, codigo));
    }

    private boolean abrir(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void irParaInicio() {
        abrir(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
    }

    private void abrirAcessibilidade() {
        if (!abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) abrir(new Intent(Settings.ACTION_SETTINGS));
        dizer("Procure \"Cleitin TV\" na lista de acessibilidade e ative.");
    }

    // ================================================================ apps
    /** Apps que aparecem no menu da TV: rótulo normalizado -> pacote. */
    private List<String[]> appsDaTv() {
        PackageManager pm = getPackageManager();
        List<String[]> l = new ArrayList<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                l.add(new String[]{Comandos.normalizar(String.valueOf(ri.loadLabel(pm))), ri.activityInfo.packageName,
                        String.valueOf(ri.loadLabel(pm))});
            }
        }
        return l;
    }

    private String[] acharApp(String nome) {
        String alvo = Comandos.normalizar(nome);
        PackageManager pm = getPackageManager();
        String[] conhecidos = Comandos.APPS.get(alvo);
        if (conhecidos != null) {
            for (String p : conhecidos) {
                Intent i = intentDe(p);
                if (i != null) {
                    try { return new String[]{String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0))), p}; }
                    catch (PackageManager.NameNotFoundException ignorado) { }
                }
            }
        }
        String[] comeco = null, contem = null;
        for (String[] a : appsDaTv()) {
            if (a[1].equals(getPackageName())) continue;
            if (a[0].equals(alvo)) return new String[]{a[2], a[1]};
            if (comeco == null && a[0].startsWith(alvo)) comeco = new String[]{a[2], a[1]};
            if (contem == null && alvo.length() >= 4 && (a[0].contains(alvo) || alvo.contains(a[0]))) contem = new String[]{a[2], a[1]};
        }
        return comeco != null ? comeco : contem;
    }

    private boolean appInstalado(String nome) { return acharApp(nome) != null; }

    private Intent intentDe(String pacote) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pacote);
        return i != null ? i : pm.getLaunchIntentForPackage(pacote);
    }

    private String abrirApp(String nome) {
        String[] app = acharApp(nome);
        if (app == null) return null;
        Intent i = intentDe(app[1]);
        return i != null && abrir(i) ? app[0] : null;
    }

    private boolean procurarNoYoutube(String q) {
        for (String p : Comandos.APPS.get("youtube")) {
            if (intentDe(p) == null) continue;
            Intent busca = new Intent(Intent.ACTION_SEARCH).setPackage(p).putExtra(SearchManager.QUERY, q).putExtra("query", q);
            if (abrir(busca)) return true;
            Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))).setPackage(p);
            if (abrir(link)) return true;
        }
        return abrir(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))));
    }

    private boolean procurarNaNetflix(String q) {
        String p = "com.netflix.ninja";
        if (intentDe(p) == null) return false;
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.netflix.com/search?q=" + Uri.encode(q))).setPackage(p);
        if (abrir(link)) return true;
        Intent i = intentDe(p);
        return i != null && abrir(i);
    }
}
