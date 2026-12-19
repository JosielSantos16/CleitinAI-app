package com.cleitin.tv;
import java.util.Set;
public class TesteTv {
    static int f = 0;
    static final Set<String> INSTALADOS = Set.of("globoplay", "netflix", "youtube", "prime video", "pluto tv");
    static void t(String frase, String esperado) {
        String r = Comandos.interpretar(frase, INSTALADOS::contains).toString();
        if (!r.startsWith(esperado)) { f++; System.out.println("FALHA \"" + frase + "\" -> " + r + " (esperado " + esperado + ")"); }
        else System.out.println("ok \"" + frase + "\" -> " + r);
    }
    public static void main(String[] a) {
        t("abre a Netflix", "ABRIR [netflix]");
        t("Cleitin, coloca no Globoplay", "ABRIR [globoplay]");
        t("quero ver youtube", "ABRIR [youtube]");
        t("netflix", "ABRIR [netflix]");
        t("abre o amazon prime", "ABRIR [prime video]");
        t("procura receita de bolo no YouTube", "YOUTUBE [receita de bolo]");
        t("coloca música do Roupa Nova no YouTube", "YOUTUBE [musica do roupa nova]");
        t("abre o youtube e procura gatos engraçados", "YOUTUBE [gatos engracados]");
        t("procura Round 6 na Netflix", "NETFLIX [round 6]");
        t("aumenta o volume", "VOLUME_MAIS");
        t("aumenta o volume 5 vezes", "VOLUME_MAIS 5");
        t("tá muito baixo", "VOLUME_MAIS");
        t("abaixa o som", "VOLUME_MENOS");
        t("volume 20", "VOLUME_EM 20");
        t("coloca no mudo", "MUDO");
        t("tira do mudo", "SEM_MUDO");
        t("pausa", "PAUSA");
        t("pausa o filme", "PAUSA");
        t("continua", "CONTINUA");
        t("próximo episódio", "PROXIMO");
        t("avança 30 segundos", "AVANCAR 30");
        t("volta 10 segundos", "RETROCEDER 10");
        t("volta", "VOLTAR");
        t("tela inicial", "INICIO");
        t("clica em Assistir", "CLICAR [assistir]");
        t("seleciona temporada 2", "CLICAR [temporada 2]");
        t("desce", "DESCER");
        t("desliga a TV", "DESLIGAR");
        t("abre as configurações", "CONFIGURACOES");
        t("o que você sabe fazer", "AJUDA");
        t("que horas são", "RESPOSTA");
        t("quanto é 17 vezes 23", "RESPOSTA [Dá 391.]");
        t("eu acho que vai chover", "NADA");
        System.out.println(f == 0 ? "TUDO OK" : f + " FALHAS");
    }
}
