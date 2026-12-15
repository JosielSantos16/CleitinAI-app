package com.cleitin.ai;
import java.util.*;
public class TesteV09 {
    static int f = 0;
    static void sim(boolean v, String d) { if (!v) { f++; System.out.println("FALHA: " + d); } else System.out.println("ok: " + d); }
    static List<VigiaService.Palavra> L(Object... a) { List<VigiaService.Palavra> l = new ArrayList<>(); for (int i = 0; i < a.length; i += 3) l.add(new VigiaService.Palavra((String) a[i], (Double) a[i+1], (Double) a[i+2], 0.9)); return l; }
    public static void main(String[] x) {
        java.util.regex.Pattern p = VigiaService.padrao(Config.PALAVRAS_PADRAO);
        List<VigiaService.Palavra> leite = Arrays.asList(new VigiaService.Palavra("leite", 10.2, 10.6, 0.8));
        sim(VigiaService.decidir(leite, L(), p), "Cleitin sozinho");
        sim(VigiaService.decidir(leite, L("leite", 10.2, 10.6), p), "livre ouviu leite também");
        sim(VigiaService.decidir(leite, L("ei", 9.9, 10.1), p), "ei Cleitin");
        sim(VigiaService.decidir(leite, L("abra", 10.7, 10.9, "o", 10.9, 11.0, "whatsapp", 11.0, 11.5), p), "Cleitin abra o whatsapp");
        sim(!VigiaService.decidir(leite, L("deixei", 9.6, 9.9, "o", 9.9, 10.1, "na", 10.7, 10.8, "mesa", 10.8, 11.2), p), "deixei o leite na mesa");
        sim(!VigiaService.decidir(leite, L("um", 10.7, 10.8, "dois", 10.8, 11.0, "tres", 11.0, 11.2, "quatro", 11.2, 11.4, "cinco", 11.4, 11.6), p), "frase longa depois");
        sim(!VigiaService.decidir(Arrays.asList(new VigiaService.Palavra("leite", 1.0, 1.3, 0.3)), L(), p), "confiança baixa");
        sim(Atento.encerrarCleitin("encerrar cleitin"), "encerrar cleitin");
        sim(Atento.encerrarCleitin("tchau cleiton"), "tchau cleiton");
        sim(Atento.encerrarCleitin("cleitin encerra"), "cleitin encerra");
        sim(Atento.encerrarCleitin("pode descansar"), "pode descansar");
        sim(!Atento.encerrarCleitin("encerra a chamada"), "encerra a chamada não");
        sim(!Atento.encerrarCleitin("desliga"), "desliga não");
        sim(Atento.pareceComando("abra o acrobat"), "comando abra");
        sim(Atento.pareceComando("o que tem na agenda"), "pergunta");
        sim(!Atento.pareceComando("eu acho que ela vem amanha"), "conversa");
        sim(!Atento.pareceComando("mae cade o carregador"), "conversa 2");
        System.out.println(f == 0 ? "TUDO OK" : f + " FALHAS");
    }
}
