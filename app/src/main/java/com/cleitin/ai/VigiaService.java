package com.cleitin.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

import java.util.regex.Pattern;

/**
 * Fica ouvindo a palavra de ativação ("Cleitin") com o Vosk, offline e só com a tela ligada.
 * Quando ouve, solta o microfone e acorda a bolinha, que abre o modo conversa.
 * O Android exige uma notificação fixa enquanto o microfone está em uso.
 */
public class VigiaService extends Service implements RecognitionListener {

    public static final String CANAL = "cleitin_vigia";
    private static volatile String ultimoOuvido = "";
    private static volatile boolean rodando = false;

    public static boolean rodando() { return rodando; }

    /** O que o Vosk entendeu por último (ajuda a descobrir como ele escreve "Cleitin"). */
    public static String ultimoOuvido() { return ultimoOuvido; }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Model modelo;
    private SpeechService escuta;
    private boolean pausado = false;  // durante a conversa com a bolinha ou com a tela apagada
    private Pattern palavra;
    private long ignorarAte = 0; // depois de uma conversa, ignora uns segundos (eco, fim de fala)

    private final BroadcastReceiver tela = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) parar();
            else if (Intent.ACTION_SCREEN_ON.equals(i.getAction()) && !pausado) retomar();
        }
    };

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        palavra = padrao(new Config(this).palavrasAtivacao());
        criarCanal();
        Notification n = notificacao("Diga \"Cleitin\", espere o bip e fale o pedido.");
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(7, n);
        }
        rodando = true;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(tela, f);

        StorageService.unpack(this, "model-pt", "model", m -> {
            modelo = m;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isInteractive()) retomar();
        }, e -> {
            atualizarNotificacao("Não consegui carregar o modelo de voz: " + e.getMessage());
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        palavra = padrao(new Config(this).palavrasAtivacao());
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        rodando = false;
        try { unregisterReceiver(tela); } catch (Exception ignorado) { }
        parar();
        if (modelo != null) modelo.close();
        super.onDestroy();
    }

    // ================================================================ escuta
    private void retomar() {
        if (modelo == null || escuta != null) return;
        try {
            Recognizer rec;
            try {
                // Modo "lista de palavras": o Vosk só escolhe entre o nome do Cleitin, palavras de som parecido
                // e "[unk]" (qualquer outra coisa). Assim ele não confunde "Cleitin" com uma frase qualquer.
                rec = new Recognizer(modelo, 16000.0f, gramatica());
            } catch (Exception semLista) {
                rec = new Recognizer(modelo, 16000.0f);
            }
            rec.setWords(true); // confiança de cada palavra, para não acordar com barulho
            escuta = new SpeechService(rec, 16000.0f);
            escuta.startListening(this);
            atualizarNotificacao("Diga \"Cleitin\", espere o bip e fale o pedido.");
        } catch (Exception e) {
            escuta = null;
            atualizarNotificacao("Microfone ocupado; tento de novo em instantes.");
            ui.postDelayed(this::retomar, 5000);
        }
    }

    private void parar() {
        if (escuta != null) {
            try {
                escuta.stop();
                escuta.shutdown();
            } catch (Exception ignorado) { }
            escuta = null;
        }
    }

    /**
     * Só acorda com a frase completa (não com pedaços), curta (até 5 palavras), com o nome logo no começo
     * ("Cleitin", "ei Cleitin") e reconhecido com boa confiança. "Deixei o leite na mesa" não acorda.
     */
    private void verificar(String json) {
        try {
            JSONObject j = new JSONObject(json);
            String t = j.optString("text", "").trim();
            if (t.isEmpty() || t.equals("[unk]")) return;
            ultimoOuvido = t;
            if (System.currentTimeMillis() < ignorarAte) return;
            String[] tokens = t.toLowerCase(java.util.Locale.ROOT).split("\\s+");
            if (tokens.length > 5) return;
            int pos = -1;
            for (int i = 0; i < Math.min(2, tokens.length); i++) {
                if (palavra.matcher(Regras.normalizar(tokens[i])).find()) { pos = i; break; }
            }
            if (pos < 0) return;
            org.json.JSONArray palavras = j.optJSONArray("result");
            if (palavras != null) {
                boolean confiante = false;
                for (int i = 0; i < palavras.length(); i++) {
                    JSONObject w = palavras.getJSONObject(i);
                    if (palavra.matcher(Regras.normalizar(w.optString("word", ""))).find()
                            && w.optDouble("conf", 1.0) >= 0.6) confiante = true;
                }
                if (!confiante) return;
            }
            acordar();
        } catch (Exception ignorado) { }
    }

    /** Palavras que o Vosk às vezes escreve quando a pessoa diz "Cleitin" (o modelo não conhece o nome). */
    static final String[] PARECIDAS = {"cleitin", "cleiton", "clayton", "kleiton", "claiton", "cleide", "leite",
            "leitinho", "leiton", "deitei", "clinton", "cleitinho", "leitão"};

    /** Lista de palavras para o modo gramática do Vosk: as de ativação + as parecidas + "[unk]". */
    private String gramatica() {
        java.util.LinkedHashSet<String> todas = new java.util.LinkedHashSet<>();
        for (String p : new Config(this).palavrasAtivacao().split(",")) {
            String w = p.trim().toLowerCase(java.util.Locale.ROOT);
            if (!w.isEmpty()) todas.add(w);
        }
        java.util.Collections.addAll(todas, PARECIDAS);
        org.json.JSONArray a = new org.json.JSONArray();
        for (String w : todas) a.put(w);
        a.put("[unk]");
        return a.toString();
    }

    private void acordar() {
        if (pausado) return;
        CleitinService s = CleitinService.get();
        if (s == null) return; // sem acessibilidade não há bolinha
        pausado = true;
        parar(); // solta o microfone para o reconhecedor do Google
        ui.postDelayed(() -> s.acordarBolha(() -> ui.post(() -> {
            pausado = false;
            ignorarAte = System.currentTimeMillis() + 4000;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isInteractive()) retomar();
        })), 300);
    }

    @Override public void onPartialResult(String hipotese) {
        try { // só para mostrar em "O que ele ouviu", sem acordar
            String t = new JSONObject(hipotese).optString("partial", "").trim();
            if (!t.isEmpty()) ultimoOuvido = t;
        } catch (Exception ignorado) { }
    }
    @Override public void onResult(String hipotese) { verificar(hipotese); }
    @Override public void onFinalResult(String hipotese) { verificar(hipotese); }
    @Override public void onError(Exception e) { parar(); ui.postDelayed(this::retomar, 3000); }
    @Override public void onTimeout() { parar(); retomar(); }

    // ================================================================ palavra
    /** "cleitin, cleiton, clayton" -> regex que acha qualquer uma delas como palavra inteira. */
    static Pattern padrao(String lista) {
        StringBuilder sb = new StringBuilder("\\b(");
        boolean primeiro = true;
        for (String p : (lista + "," + String.join(",", PARECIDAS)).split(",")) {
            String w = Regras.normalizar(p).trim();
            if (w.isEmpty()) continue;
            if (!primeiro) sb.append('|');
            sb.append(Pattern.quote(w));
            primeiro = false;
        }
        if (primeiro) sb.append("cleitin");
        return Pattern.compile(sb.append(")\\b").toString());
    }

    // ================================================================ notificação
    private void criarCanal() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel c = new NotificationChannel(CANAL, "Cleitin ouvindo", NotificationManager.IMPORTANCE_LOW);
            c.setDescription("Aparece enquanto o Cleitin espera você dizer o nome dele.");
            nm.createNotificationChannel(c);
        }
    }

    private Notification notificacao(String texto) {
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Cleitin está ouvindo")
                .setContentText(texto)
                .setContentIntent(abrir)
                .setOngoing(true)
                .build();
    }

    private void atualizarNotificacao(String texto) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(7, notificacao(texto));
    }
}
