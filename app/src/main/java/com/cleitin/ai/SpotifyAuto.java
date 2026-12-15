package com.cleitin.ai;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.function.Predicate;

/**
 * "Toca minha playlist X": abre o Spotify, vai em Sua Biblioteca, procura X nas SUAS playlists, abre e dá play.
 * Feito tocando na tela pela acessibilidade (o Spotify não tem um atalho para "playlist da biblioteca").
 * Chame fora da thread principal.
 */
final class SpotifyAuto {
    private SpotifyAuto() { }

    static final String PACOTE = "com.spotify.music";
    /** De quanto em quanto tempo olha a tela de novo (em vez de esperar um tempo fixo e torcer). */
    private static final long POLL = 150;

    static String tocarMinhaPlaylist(Context ctx, String nome) {
        CleitinService s = CleitinService.get();
        if (s == null) return "Para achar sua playlist preciso da acessibilidade ativa.";
        Intent abrir = ctx.getPackageManager().getLaunchIntentForPackage(PACOTE);
        if (abrir == null) return "O Spotify não está instalado.";
        ctx.startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (!esperarSpotify(s)) return "O Spotify não abriu a tempo.";

        // 1) aba "Sua Biblioteca"
        AccessibilityNodeInfo aba = esperar(s, t -> t.equals("sua biblioteca") || t.equals("your library")
                || t.startsWith("sua biblioteca") || t.startsWith("your library"), 5000);
        if (aba == null) return "Não achei a aba \"Sua Biblioteca\" no Spotify.";
        s.clicar(aba);

        List<String> pedidas = Livros.palavras(nome);
        Predicate<String> ehAPlaylist = t -> Livros.nota(pedidas, t) >= 0.99;

        // 2) a lupa da biblioteca ("Buscar em Sua Biblioteca"); se não tiver, rola a lista procurando
        // espera a biblioteca carregar (olha a tela a cada 0,15 s em vez de esperar um tempo fixo)
        AccessibilityNodeInfo lupa = esperar(s, t -> (t.contains("buscar") || t.contains("pesquisar") || t.contains("search"))
                && (t.contains("biblioteca") || t.contains("library")), 2500);
        AccessibilityNodeInfo item = null;
        if (lupa != null) {
            s.clicar(lupa);
            AccessibilityNodeInfo campo = null;
            for (long fim = SystemClock.uptimeMillis() + 2000; campo == null && SystemClock.uptimeMillis() < fim; ) {
                campo = s.campoDeTexto();
                if (campo == null) SystemClock.sleep(POLL);
            }
            if (campo != null) {
                Bundle b = new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, nome);
                campo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                for (long fim = SystemClock.uptimeMillis() + 3000; item == null && SystemClock.uptimeMillis() < fim; ) {
                    item = acharItem(s, ehAPlaylist);
                    if (item == null) SystemClock.sleep(POLL);
                }
            }
        }
        if (item == null) {
            // filtro "Playlists" e rolar até achar
            AccessibilityNodeInfo filtro = s.acharNo(t -> t.equals("playlists"));
            if (filtro != null) { s.clicar(filtro); SystemClock.sleep(500); }
            String r = s.rolarAte(ehAPlaylist, "na playlist");
            if (r.startsWith("Cheguei")) item = acharItem(s, ehAPlaylist);
        }
        if (item == null) return "Não achei a playlist \"" + nome + "\" na sua biblioteca.";
        s.clicar(item);
        // espera sair da busca da biblioteca (para não apertar o play do mini player lá de baixo)
        for (long fim = SystemClock.uptimeMillis() + 2500; SystemClock.uptimeMillis() < fim; ) {
            AccessibilityNodeInfo campo = s.campoDeTexto();
            if (campo == null || !campo.isVisibleToUser()) break;
            SystemClock.sleep(POLL);
        }
        SystemClock.sleep(250);

        // 3) botão de tocar da playlist (o verde grande), não o "aleatório"
        AccessibilityNodeInfo play = esperar(s, t -> (t.equals("tocar") || t.equals("play") || t.equals("reproduzir")
                || t.startsWith("tocar ") || t.startsWith("play ") || t.startsWith("reproduzir "))
                && !t.contains("aleat") && !t.contains("shuffle") && !t.contains("previa") && !t.contains("preview"), 4000);
        if (play == null) return "Abri a playlist \"" + nome + "\", mas não achei o botão de tocar.";
        s.clicar(play);
        return "Tocando a sua playlist \"" + nome + "\".";
    }

    /** Um item da tela com o nome da playlist que não seja o campo de busca. */
    private static AccessibilityNodeInfo acharItem(CleitinService s, Predicate<String> bate) {
        AccessibilityNodeInfo n = s.acharNo(t -> bate.test(t));
        int tentativas = 0;
        while (n != null && n.isEditable() && tentativas++ < 1) {
            // o primeiro achado foi o próprio campo de busca: procura de novo pulando campos editáveis
            n = s.acharNoQue(no -> !no.isEditable(), bate);
        }
        return n;
    }

    private static boolean esperarSpotify(CleitinService s) {
        for (int i = 0; i < 40; i++) {
            if (PACOTE.equals(s.pacoteAtual())) return true;
            SystemClock.sleep(200);
        }
        return false;
    }

    private static AccessibilityNodeInfo esperar(CleitinService s, Predicate<String> bate, long ms) {
        long fim = SystemClock.uptimeMillis() + ms;
        while (SystemClock.uptimeMillis() < fim) {
            AccessibilityNodeInfo n = s.acharNo(bate);
            if (n != null) return n;
            SystemClock.sleep(POLL);
        }
        return null;
    }
}
