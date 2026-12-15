package com.cleitin.ai;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Configurações: cérebro do modo agente (nenhum, Claude ou Ollama), voz e limite de passos. */
public class ConfigActivity extends Activity {

    private Config config;
    private RadioGroup grupo;
    private EditText chave, modeloClaude, url, modeloOllama, passos, chaveGemini, modeloGemini, modeloGeminiRapido,
            chaveGroq, modeloGroq, urlServidor, chaveServidor, modeloServidor;
    private CheckBox falar, conversa, vigia, confirmar, jarvis;
    private Button botaoVoz;
    private EditText minutosAtento;
    private String vozEscolhida = "";
    private android.speech.tts.TextToSpeech ttsTeste;
    private boolean ttsPronto = false;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private EditText palavras;
    private TextView ouvido;
    private TextView resultadoTeste;

    @Override
    protected void onCreate(Bundle salvo) {
        super.onCreate(salvo);
        config = new Config(this);
        int pad = dp(16);

        ScrollView rolagem = new ScrollView(this);
        rolagem.setBackgroundColor(Tema.FUNDO);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(pad, pad, pad, pad);
        rolagem.addView(l);

        titulo(l, "Cérebro do modo agente");
        texto(l, "Os COMANDOS RÁPIDOS (abrir apps, alarme, volume, notas, agenda, WhatsApp...) funcionam SEMPRE, em todas "
                + "as opções, de graça e na hora. A opção abaixo escolhe só quem cuida do que os comandos rápidos não "
                + "conhecem: entender frases do seu jeito e o modo agente.");

        grupo = new RadioGroup(this);
        RadioButton rNenhum = radio("Só comandos rápidos (sem IA)", 1);
        RadioButton rFila = radio("Comandos rápidos + IA automática: vários grátis em fila (recomendado)", 5);
        RadioButton rGemini = radio("Só o Gemini (nuvem, grátis com conta Google)", 4);
        RadioButton rClaude = radio("Claude (nuvem, centavos por tarefa)", 2);
        RadioButton rOllama = radio("Ollama no notebook pelo Wi-Fi (grátis)", 3);
        grupo.addView(rNenhum);
        grupo.addView(rFila);
        grupo.addView(rGemini);
        grupo.addView(rClaude);
        grupo.addView(rOllama);
        l.addView(grupo);
        String c = config.cerebro();
        grupo.check(Config.CEREBRO_CLAUDE.equals(c) ? 2 : Config.CEREBRO_OLLAMA.equals(c) ? 3
                : Config.CEREBRO_GEMINI.equals(c) ? 4 : Config.CEREBRO_FILA.equals(c) ? 5 : 1);
        texto(l, "Automático: usa o Gemini; quando a cota grátis dele acaba ou ele fica sobrecarregado, passa sozinho "
                + "para o Groq e depois para o Ollama do notebook (se configurados). Preencha as chaves abaixo.");

        titulo(l, "Gemini (grátis)");
        texto(l, "1. No navegador, entre em aistudio.google.com com sua conta Google.\n"
                + "2. Toque em \"Get API key\" → \"Create API key\" e copie a chave.\n"
                + "3. Cole aqui. Não precisa de cartão. A cota grátis tem limite de pedidos por dia, e o Google pode usar "
                + "o que é enviado para melhorar os modelos dele (no modo agente, isso inclui o texto da tela).");
        chaveGemini = campo(l, "Chave do Gemini (AIza...)", config.chaveGemini(), true);
        texto(l, "Dois modelos: o rápido entende suas frases; o esperto é usado no modo agente. Deixe em branco para o padrão.");
        modeloGeminiRapido = campo(l, "Modelo rápido (padrão: " + Config.MODELO_GEMINI_RAPIDO_PADRAO + ")",
                config.modeloGeminiRapido().equals(Config.MODELO_GEMINI_RAPIDO_PADRAO) ? "" : config.modeloGeminiRapido(), false);
        modeloGemini = campo(l, "Modelo esperto (padrão: " + Config.MODELO_GEMINI_PADRAO + ")",
                config.modeloGemini().equals(Config.MODELO_GEMINI_PADRAO) ? "" : config.modeloGemini(), false);

        titulo(l, "FreeLLMAPI no notebook (grátis, muitos provedores)");
        texto(l, "O FreeLLMAPI junta a cota grátis de vários provedores (Google, Groq, Cerebras, OpenRouter...) e troca "
                + "sozinho quando um acaba. Ele roda no notebook: só funciona com o notebook ligado e no mesmo Wi-Fi. "
                + "Quando não achar o notebook, o Cleitin usa os outros cérebros abaixo.\n"
                + "1. No notebook (Linux), instale com Docker liberando a rede: HOST_BIND=0.0.0.0 e o instalador do site freellmapi.co.\n"
                + "2. Abra http://localhost:3001 no notebook, cadastre as chaves dos provedores e copie a chave freellmapi-...\n"
                + "3. Descubra o IP do notebook (comando: hostname -I) e preencha abaixo.");
        urlServidor = campo(l, "IP do notebook (ex.: 192.168.0.10)", config.urlServidor(), false);
        chaveServidor = campo(l, "Chave do FreeLLMAPI (freellmapi-...)", config.chaveServidor(), true);
        modeloServidor = campo(l, "Modelo (padrão: auto)", config.modeloServidor().equals("auto") ? "" : config.modeloServidor(), false);

        titulo(l, "Groq (grátis)");
        texto(l, "1. No navegador, entre em console.groq.com (dá para entrar com a conta Google).\n"
                + "2. Vá em \"API Keys\" → \"Create API Key\" e copie a chave (começa com gsk_).\n"
                + "3. Cole aqui. Não precisa de cartão; a cota grátis tem limite por dia.");
        chaveGroq = campo(l, "Chave do Groq (gsk_...)", config.chaveGroq(), true);
        modeloGroq = campo(l, "Modelo (padrão: " + Config.MODELO_GROQ_PADRAO + ")",
                config.modeloGroq().equals(Config.MODELO_GROQ_PADRAO) ? "" : config.modeloGroq(), false);

        titulo(l, "Claude");
        texto(l, "Crie uma chave em console.anthropic.com (é paga à parte da assinatura do Claude; o Haiku custa "
                + "menos de 1 centavo de dólar por tarefa). Coloque um limite de gasto no console. "
                + "A chave fica só neste celular.");
        chave = campo(l, "Chave da API (sk-ant-...)", config.chaveClaude(), true);
        modeloClaude = campo(l, "Modelo (padrão: " + Config.MODELO_CLAUDE_PADRAO + ")",
                config.modeloClaude().equals(Config.MODELO_CLAUDE_PADRAO) ? "" : config.modeloClaude(), false);

        titulo(l, "Ollama no notebook");
        texto(l, "No notebook, deixe o Ollama aceitar conexões da rede: rode  sudo systemctl edit ollama  e adicione "
                + "Environment=\"OLLAMA_HOST=0.0.0.0\" na seção [Service], depois  sudo systemctl restart ollama. "
                + "Descubra o IP do notebook com  hostname -I  e escreva aqui, ex.: 192.168.0.10. "
                + "Celular e notebook precisam estar no mesmo Wi-Fi.");
        url = campo(l, "IP do notebook (ex.: 192.168.0.10)", config.urlOllama(), false);
        modeloOllama = campo(l, "Modelo (padrão: " + Config.MODELO_OLLAMA_PADRAO + ")",
                config.modeloOllama().equals(Config.MODELO_OLLAMA_PADRAO) ? "" : config.modeloOllama(), false);

        titulo(l, "Palavra de ativação");
        texto(l, "Diga \"Cleitin\" e a bolinha começa a ouvir, sem tocar em nada. Funciona offline e só com a tela "
                + "ligada. Enquanto estiver ativo, aparece uma notificação fixa (exigência do Android). Precisa da "
                + "acessibilidade ativa e da permissão de microfone. Gasta um pouco mais de bateria.");
        vigia = new CheckBox(this);
        vigia.setText("Ouvir quando eu disser \"Cleitin\"");
        vigia.setTextColor(Color.WHITE);
        vigia.setChecked(config.vigia());
        l.addView(vigia);
        texto(l, "Palavras que acordam o Cleitin (separadas por vírgula). Se ele não reagir ao nome, diga \"Cleitin\" "
                + "algumas vezes, toque em \"O que ele ouviu\" e acrescente aqui a palavra que aparecer.");
        palavras = campo(l, "Palavras de ativação", config.palavrasAtivacao(), false);
        ouvido = new TextView(this);
        ouvido.setTextColor(Tema.CREME);
        ouvido.setPadding(0, dp(4), 0, 0);
        l.addView(ouvido);
        Button verOuvido = new Button(this);
        verOuvido.setText("O que ele ouviu por último");
        verOuvido.setAllCaps(false);
        Tema.estilo(verOuvido, false);
        verOuvido.setOnClickListener(v -> ouvido.setText(VigiaService.rodando()
                ? "Último que ouvi: \"" + VigiaService.ultimoOuvido() + "\""
                : "A palavra de ativação está desligada."));
        l.addView(verOuvido, Tema.margem(this));

        titulo(l, "Voz e modo atento");
        texto(l, "A voz do Jarvis do filme é de um ator e não pode ser copiada. O modo Jarvis usa a voz masculina "
                + "do seu celular, mais grave, e fala de um jeito formal (\"Pois não, senhor\"). Se não gostar, "
                + "escolha outra voz na lista. Para ter mais vozes: Configurações do Android > Gerenciamento geral > "
                + "Saída de texto para voz > Mecanismo preferido > Speech Services do Google > Instalar dados de voz > Português (Brasil).");
        jarvis = new CheckBox(this);
        jarvis.setText("Modo Jarvis (voz grave e formal)");
        jarvis.setTextColor(Color.WHITE);
        jarvis.setChecked(config.jarvis());
        l.addView(jarvis);
        vozEscolhida = config.voz();
        botaoVoz = new Button(this);
        Tema.estilo(botaoVoz, false);
        botaoVoz.setOnClickListener(v -> escolherVoz());
        l.addView(botaoVoz, Tema.margem(this));
        Button testarVoz = new Button(this);
        testarVoz.setText("▶  Testar a voz");
        Tema.estilo(testarVoz, false);
        testarVoz.setOnClickListener(v -> testarVoz());
        l.addView(testarVoz, Tema.margem(this));
        texto(l, "Depois que você chama \"Cleitin\", ele fica atento e continua ouvindo os próximos pedidos, até você "
                + "dizer \"encerrar Cleitin\" (ou \"tchau Cleitin\"). Conversa que não for um pedido para ele é ignorada. "
                + "Por segurança e bateria, ele também para depois de alguns minutos sem nenhum pedido (0 = nunca).");
        minutosAtento = campo(l, "Minutos atento sem pedidos (padrão 15)", String.valueOf(config.minutosAtento()), false);
        minutosAtento.setInputType(InputType.TYPE_CLASS_NUMBER);
        ttsTeste = new android.speech.tts.TextToSpeech(this, st -> {
            ttsPronto = st == android.speech.tts.TextToSpeech.SUCCESS;
            ui.post(this::atualizarBotaoVoz);
        });
        atualizarBotaoVoz();

        titulo(l, "Outros");
        falar = new CheckBox(this);
        falar.setText("Falar as respostas em voz alta");
        falar.setTextColor(Color.WHITE);
        falar.setChecked(config.falar());
        l.addView(falar);
        conversa = new CheckBox(this);
        conversa.setText("Modo conversa: continuar ouvindo depois de cada comando (até um silêncio ou \"obrigado\")");
        conversa.setTextColor(Color.WHITE);
        conversa.setChecked(config.conversa());
        l.addView(conversa);
        confirmar = new CheckBox(this);
        confirmar.setText("Perguntar \"Ligar para…?\" antes de ligar no WhatsApp (desmarque para ligar na hora)");
        confirmar.setTextColor(Color.WHITE);
        confirmar.setChecked(config.confirmarLigacao());
        l.addView(confirmar);
        passos = campo(l, "Máximo de passos do agente", String.valueOf(config.maxPassos()), false);
        passos.setInputType(InputType.TYPE_CLASS_NUMBER);

        Button salvar = new Button(this);
        salvar.setText("Salvar");
        salvar.setAllCaps(false);
        Tema.estilo(salvar, true);
        salvar.setOnClickListener(v -> {
            salvarTudo();
            Toast.makeText(this, "Configurações salvas.", Toast.LENGTH_SHORT).show();
            finish();
        });
        l.addView(salvar, Tema.margem(this));

        Button testar = new Button(this);
        testar.setText("Salvar e testar o cérebro");
        testar.setAllCaps(false);
        Tema.estilo(testar, false);
        testar.setOnClickListener(v -> testar());
        l.addView(testar, Tema.margem(this));

        resultadoTeste = new TextView(this);
        resultadoTeste.setTextColor(Tema.CREME);
        resultadoTeste.setPadding(0, dp(8), 0, dp(24));
        l.addView(resultadoTeste);

        Telas.respeitarBarras(l, pad);
        setContentView(rolagem);
    }

    private void salvarTudo() {
        int sel = grupo.getCheckedRadioButtonId();
        String cerebro = sel == 2 ? Config.CEREBRO_CLAUDE : sel == 3 ? Config.CEREBRO_OLLAMA
                : sel == 4 ? Config.CEREBRO_GEMINI : sel == 5 ? Config.CEREBRO_FILA : Config.CEREBRO_NENHUM;
        int max;
        try {
            max = Math.max(3, Math.min(30, Integer.parseInt(passos.getText().toString().trim())));
        } catch (NumberFormatException e) {
            max = 15;
        }
        config.salvar(cerebro, chave.getText().toString(), modeloClaude.getText().toString(),
                url.getText().toString(), modeloOllama.getText().toString(), falar.isChecked(), max);
        config.conversa(conversa.isChecked());
        config.confirmarLigacao(confirmar.isChecked());
        config.salvarGemini(chaveGemini.getText().toString(), modeloGemini.getText().toString(),
                modeloGeminiRapido.getText().toString());
        config.salvarGroq(chaveGroq.getText().toString(), modeloGroq.getText().toString());
        config.salvarServidor(urlServidor.getText().toString(), chaveServidor.getText().toString(),
                modeloServidor.getText().toString());
        config.palavrasAtivacao(palavras.getText().toString());
        config.vigia(vigia.isChecked());
        config.jarvis(jarvis.isChecked());
        config.voz(vozEscolhida);
        try { config.minutosAtento(Math.max(0, Integer.parseInt(minutosAtento.getText().toString().trim()))); }
        catch (NumberFormatException ignorado) { }
        aplicarVigia(this, config);
    }

    private java.util.List<android.speech.tts.Voice> vozes() {
        return ttsPronto ? Voz.vozesPt(ttsTeste) : new java.util.ArrayList<>();
    }

    private void atualizarBotaoVoz() {
        if (botaoVoz == null) return;
        String nome = "automática";
        java.util.List<android.speech.tts.Voice> vs = vozes();
        for (int i = 0; i < vs.size(); i++) if (vs.get(i).getName().equals(vozEscolhida)) nome = Voz.rotulo(vs.get(i), i);
        botaoVoz.setText("🔊  Voz: " + nome);
    }

    private void escolherVoz() {
        java.util.List<android.speech.tts.Voice> vs = vozes();
        if (vs.isEmpty()) {
            Toast.makeText(this, "Não achei vozes em português no celular.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] nomes = new String[vs.size() + 1];
        nomes[0] = "Automática (masculina no modo Jarvis)";
        for (int i = 0; i < vs.size(); i++) nomes[i + 1] = Voz.rotulo(vs.get(i), i);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Escolha a voz")
                .setItems(nomes, (d, qual) -> {
                    vozEscolhida = qual == 0 ? "" : vs.get(qual - 1).getName();
                    atualizarBotaoVoz();
                    testarVoz();
                })
                .show();
    }

    private void testarVoz() {
        if (!ttsPronto) return;
        Config temp = new Config(this);
        boolean jv = temp.jarvis();
        String vz = temp.voz();
        temp.jarvis(jarvis.isChecked());
        temp.voz(vozEscolhida);
        Voz.aplicar(ttsTeste, temp);
        temp.jarvis(jv);
        temp.voz(vz);
        ttsTeste.speak(jarvis.isChecked() ? "Às suas ordens, senhor. Todos os sistemas estão funcionando."
                : "Oi, chefe! Eu sou o Cleitin.", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "teste");
    }

    @Override
    protected void onDestroy() {
        if (ttsTeste != null) ttsTeste.shutdown();
        super.onDestroy();
    }

    private void testar() {
        salvarTudo();
        Cerebro c = config.criarCerebro();
        if (c == null) {
            resultadoTeste.setText("Nenhum cérebro configurado: escolha Gemini ou Claude (com chave) ou Ollama (com IP).");
            return;
        }
        resultadoTeste.setText("Testando " + c.nome() + "…");
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String r;
            try {
                String resp = c.perguntar("Responda só com JSON.",
                        "Responda exatamente {\"acao\": \"concluido\", \"resposta\": \"Pois não, chefe!\"}");
                r = "Funcionou! Resposta: " + Cerebro.encurtar(resp, 200) + "\n" + c.resumoUso();
            } catch (Exception e) {
                r = "Falhou: " + Cerebro.semMarcas(e.getMessage());
            }
            String fr = r;
            ui.post(() -> resultadoTeste.setText(fr));
        }).start();
    }

    /** Liga ou desliga o serviço da palavra de ativação conforme a configuração. */
    static void aplicarVigia(Activity a, Config config) {
        android.content.Intent i = new android.content.Intent(a, VigiaService.class);
        if (!config.vigia()) {
            a.stopService(i);
            return;
        }
        if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 30);
            Toast.makeText(a, "Permita o microfone e salve de novo.", Toast.LENGTH_LONG).show();
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 31);
        }
        try {
            a.startForegroundService(i);
        } catch (Exception e) {
            Toast.makeText(a, "Não consegui ligar a palavra de ativação: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- helpers
    private void titulo(LinearLayout l, String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(18);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Tema.CREME);
        tv.setPadding(0, dp(18), 0, dp(4));
        l.addView(tv);
    }

    private void texto(LinearLayout l, String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(13);
        tv.setTextColor(Tema.TEXTO_2);
        tv.setTextIsSelectable(true);
        l.addView(tv);
    }

    private RadioButton radio(String t, int id) {
        RadioButton r = new RadioButton(this);
        r.setText(t);
        r.setId(id);
        r.setTextColor(Color.WHITE);
        return r;
    }

    private EditText campo(LinearLayout l, String dica, String valor, boolean secreto) {
        EditText e = new EditText(this);
        e.setHint(dica);
        e.setHintTextColor(Tema.TEXTO_2);
        e.setTextColor(Color.WHITE);
        e.setSingleLine(true);
        e.setText(valor);
        e.setInputType(secreto
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        l.addView(e);
        return e;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
