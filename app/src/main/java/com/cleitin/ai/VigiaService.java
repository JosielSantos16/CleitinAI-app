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
import org.vosk.android.StorageService;

import java.util.regex.Pattern;

/**
 * Fica ouvindo a palavra de ativação ("Cleitin") com o Vosk, offline e só com a tela ligada.
 * Quando ouve, solta o microfone e acorda a bolinha, que abre o modo conversa.
 * O Android exige uma notificação fixa enquanto o microfone está em uso.
 */
public class VigiaService extends Service {

    public static final String CANAL = "cleitin_vigia";
    private static volatile String ultimoOuvido = "";
    private static volatile boolean rodando = false;

    public static boolean rodando() { return rodando; }

    /** O que o Vosk entendeu por último (ajuda a descobrir como ele escreve "Cleitin"). */
    public static String ultimoOuvido() { return ultimoOuvido; }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Model modelo;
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
    /*
     * Dois reconhecedores ouvem o mesmo áudio:
     *  - "nome": só conhece o nome do Cleitin e palavras de som parecido (acha o nome com facilidade);
     *  - "livre": entende frases comuns (serve para saber se o nome veio sozinho ou no meio de uma conversa).
     * Acorda quando o nome vem sozinho, no começo da fala ("Cleitin", "ei Cleitin", "Cleitin, abre o zap").
     * "Deixei o leite na mesa" não acorda, porque há palavras antes de "leite".
     */
    private Thread escuta;
    private volatile boolean escutando = false;

    private void retomar() {
        if (modelo == null || escuta != null) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            atualizarNotificacao("Preciso da permissão de microfone.");
            return;
        }
        escutando = true;
        escuta = new Thread(this::laco, "cleitin-vigia");
        escuta.start();
        atualizarNotificacao("Diga \"Cleitin\", espere o bip e fale o pedido.");
    }

    private void parar() {
        escutando = false;
        Thread t = escuta;
        escuta = null;
        if (t != null) {
            try { t.join(600); } catch (InterruptedException ignorado) { }
        }
    }

    private void laco() {
        android.media.AudioRecord ar = null;
        Recognizer nome = null, livre = null;
        try {
            try {
                nome = new Recognizer(modelo, 16000.0f, gramatica());
            } catch (Exception semLista) {
                nome = new Recognizer(modelo, 16000.0f);
            }
            nome.setWords(true);
            livre = new Recognizer(modelo, 16000.0f);
            livre.setWords(true);
            int min = android.media.AudioRecord.getMinBufferSize(16000, android.media.AudioFormat.CHANNEL_IN_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT);
            ar = new android.media.AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, 16000));
            ar.startRecording();
            if (ar.getRecordingState() != android.media.AudioRecord.RECORDSTATE_RECORDING) throw new Exception("microfone ocupado");
            short[] buf = new short[2000]; // 1/8 de segundo
            java.util.List<Palavra> ouvidas = new java.util.ArrayList<>();
            int pedacos = 0, nomeSeguido = 0;
            while (escutando) {
                int n = ar.read(buf, 0, buf.length);
                if (n <= 0) { if (n < 0) throw new Exception("erro de leitura " + n); continue; }
                if (livre.acceptWaveForm(buf, n)) juntar(ouvidas, livre.getResult());
                if (nome.acceptWaveForm(buf, n)) {
                    String g = nome.getResult();
                    juntar(ouvidas, livre.getFinalResult());
                    String texto = textoDe(ouvidas);
                    String tg = new JSONObject(g).optString("text", "").trim();
                    if (!tg.isEmpty() || !texto.isEmpty()) ultimoOuvido = (texto.isEmpty() ? "…" : texto)
                            + (tg.isEmpty() ? "" : "   [nome: " + tg + "]");
                    java.util.List<Palavra> doNome = new java.util.ArrayList<>();
                    juntar(doNome, g);
                    boolean acorda = System.currentTimeMillis() >= ignorarAte && decidir(doNome, ouvidas, palavra);
                    ouvidas.clear();
                    nomeSeguido = 0;
                    if (acorda) {
                        ui.post(this::acordar);
                        break;
                    }
                } else if (++pedacos % 2 == 0 && System.currentTimeMillis() >= ignorarAte) {
                    // atalho para responder rápido: a cada 1/4 de segundo olha o "chute" parcial. Se o nome
                    // aparece duas vezes seguidas e não há outras palavras em volta, acorda sem esperar o fim da fala.
                    String pn = new JSONObject(nome.getPartialResult()).optString("partial", "");
                    if (temNome(pn, palavra)) {
                        String pl = new JSONObject(livre.getPartialResult()).optString("partial", "");
                        if (++nomeSeguido >= 2 && palavrasFora(pl + " " + textoDe(ouvidas), palavra) <= 1) {
                            ultimoOuvido = (pl.isEmpty() ? "…" : pl) + "   [nome: " + pn + "]";
                            ui.post(this::acordar);
                            break;
                        }
                    } else {
                        nomeSeguido = 0;
                    }
                }
            }
        } catch (Exception e) {
            if (escutando) {
                Thread eu = Thread.currentThread();
                ui.post(() -> atualizarNotificacao("Microfone ocupado; tento de novo em instantes."));
                ui.postDelayed(() -> { if (escuta == eu) { escuta = null; retomar(); } }, 4000);
            }
        } finally {
            if (ar != null) {
                try { ar.stop(); } catch (Exception ignorado) { }
                ar.release();
            }
            if (nome != null) try { nome.close(); } catch (Exception ignorado) { }
            if (livre != null) try { livre.close(); } catch (Exception ignorado) { }
        }
    }

    /** Uma palavra entendida, com o tempo em segundos. */
    static final class Palavra {
        final String w; final double ini, fim, conf;
        Palavra(String w, double ini, double fim, double conf) { this.w = w; this.ini = ini; this.fim = fim; this.conf = conf; }
    }

    static void juntar(java.util.List<Palavra> lista, String json) {
        try {
            org.json.JSONArray r = new JSONObject(json).optJSONArray("result");
            if (r == null) return;
            for (int i = 0; i < r.length(); i++) {
                JSONObject o = r.getJSONObject(i);
                lista.add(new Palavra(o.optString("word"), o.optDouble("start"), o.optDouble("end"), o.optDouble("conf", 1)));
            }
        } catch (Exception ignorado) { }
    }

    static String textoDe(java.util.List<Palavra> lista) {
        StringBuilder sb = new StringBuilder();
        for (Palavra p : lista) sb.append(sb.length() > 0 ? " " : "").append(p.w);
        return sb.toString();
    }

    static boolean temNome(String texto, Pattern palavra) {
        for (String w : texto.trim().split("\\s+")) {
            if (!w.isEmpty() && !w.equals("[unk]") && palavra.matcher(Regras.normalizar(w)).find()) return true;
        }
        return false;
    }

    /** Palavras que não são o nome nem "ei"/"oi" (sinal de que é uma frase, não um chamado). */
    static int palavrasFora(String texto, Pattern palavra) {
        int n = 0;
        for (String w : texto.trim().split("\\s+")) {
            String x = Regras.normalizar(w);
            if (x.isEmpty() || x.equals("[unk]") || CHAMADAS.contains(x) || palavra.matcher(x).find()) continue;
            n++;
        }
        return n;
    }

    private static final java.util.Set<String> CHAMADAS = new java.util.HashSet<>(java.util.Arrays.asList(
            "ei", "oi", "ok", "o", "e", "hey", "ai", "a", "eu"));

    /**
     * Decide se acorda: o reconhecedor do nome achou o nome com confiança, e o reconhecedor livre não ouviu
     * palavras ANTES dele (fora "ei"/"oi") nem uma frase comprida DEPOIS.
     */
    static boolean decidir(java.util.List<Palavra> doNome, java.util.List<Palavra> ouvidas, Pattern palavra) {
        Palavra n = null;
        for (Palavra p : doNome) {
            if (!p.w.equals("[unk]") && palavra.matcher(Regras.normalizar(p.w)).find() && p.conf >= 0.5) { n = p; break; }
        }
        if (n == null) return false;
        int antes = 0, depois = 0;
        for (Palavra p : ouvidas) {
            String w = Regras.normalizar(p.w);
            if (palavra.matcher(w).find()) continue;
            if (p.fim <= n.ini + 0.05 && p.ini >= n.ini - 4) {
                if (!CHAMADAS.contains(w)) antes++;
            } else if (p.ini >= n.fim - 0.05 && p.ini <= n.fim + 4) {
                depois++;
            }
        }
        return antes == 0 && depois <= 4;
    }

    /** Palavras que o Vosk às vezes escreve quando a pessoa diz "Cleitin" (o modelo não conhece o nome). */
    // testado no CI (ferramentas/teste_voz.py): estas existem no vocabulário do modelo e são o que ele
    // mais escolhe quando ouve "Cleitin"; as outras são ignoradas pelo Vosk, mas não atrapalham
    static final String[] PARECIDAS = {"leite", "tim", "clayton", "cleide", "clinton", "clean", "deitei", "deitem",
            "cleitin", "cleiton", "kleiton"};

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
        })), 120);
    }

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
