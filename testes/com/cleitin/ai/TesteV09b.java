package com.cleitin.ai;
import java.lang.reflect.Field;
import java.util.regex.*;
public class TesteV09b {
    static int f = 0;
    static Pattern P(String n) throws Exception { Field x = Regras.class.getDeclaredField(n); x.setAccessible(true); return (Pattern) x.get(null); }
    static void t(String pat, String frase, boolean esperado) throws Exception {
        String n = Regras.normalizar(Regras.corrigirVoz(frase));
        boolean r = P(pat).matcher(n).matches();
        if (r != esperado) { f++; System.out.println("FALHA " + pat + " [" + n + "] esperado " + esperado); }
    }
    public static void main(String[] a) throws Exception {
        t("RETOMAR", "Toque a playlist que eu estava ouvindo", true);
        t("RETOMAR", "toca a música que eu tava ouvindo", true);
        t("RETOMAR", "continua de onde eu parei", true);
        t("RETOMAR", "volta a tocar a playlist de onde parei", true);
        t("RETOMAR", "toca Coldplay", false);
        t("MINHA_PLAYLIST", "toca minha playlist tudo de A a C", true);
        t("MINHA_PLAYLIST", "toque a playlist Rock do começo", true);
        t("MINHA_PLAYLIST", "toca Coldplay", false);
        t("IR_LETRA", "vai pras músicas da letra C", true);
        t("IR_LETRA", "vai pras músicas com C", true);
        t("IR_LETRA", "desce até a letra M", true);
        t("IR_LETRA", "vai para a letra cê", true);
        t("IR_LETRA", "vai pras músicas que começam com C", true);
        t("IR_LETRA", "vai pro youtube", false);
        t("IR_NOME", "desce até Bohemian Rhapsody", true);
        t("ACHAR_NA_TELA", "procura Yellow nessa playlist", true);
        t("DESCER", "desce", true);
        t("DESCER", "rola pra baixo", true);
        t("SUBIR", "sobe a tela", true);
        t("TOPO", "volta pro topo", true);
        t("FIM", "vai pro final da lista", true);
        t("ATUAL", "tela atual", true);
        t("ATUAL", "essa tela", true);
        t("ATUAL", "isso", true);
        t("FECHAR", "fecha a tela atual", true);
        // não pode roubar comandos antigos
        t("IR_LETRA", "vai pro inicio", false);
        t("TOPO", "vai pro inicio", false);
        System.out.println(f == 0 ? "TUDO OK" : f + " FALHAS");
    }
}
