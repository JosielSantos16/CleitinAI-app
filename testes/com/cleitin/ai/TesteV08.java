package com.cleitin.ai;
import java.lang.reflect.Field;
import java.util.regex.Pattern;
public class TesteV08 {
    public static void main(String[] x) throws Exception {
        Field f = Regras.class.getDeclaredField("ENCERRAR"); f.setAccessible(true);
        Pattern p = (Pattern) f.get(null);
        int falhas = 0;
        String[] sim = {"encerra a chamada", "desliga a ligacao", "termina a chamada no whatsapp", "desliga", "sai da chamada", "finaliza essa ligacao", "encerrar chamada de video"};
        String[] nao = {"desliga a lanterna", "desliga o wifi", "desliga a tela", "sai do instagram"};
        for (String s : sim) { String t = Regras.normalizar(Regras.corrigirVoz(s)); if (!p.matcher(t).matches()) { falhas++; System.out.println("FALHA sim: " + t); } }
        for (String s : nao) { if (p.matcher(s).matches()) { falhas++; System.out.println("FALHA nao: " + s); } }
        Field b = CleitinService.class.getDeclaredField("BOTAO_ENCERRAR"); b.setAccessible(true);
        Pattern pb = (Pattern) b.get(null);
        for (String s : new String[]{"encerrar chamada", "end call", "desligar", "finalizar chamada de video"}) if (!pb.matcher(s).matches()) { falhas++; System.out.println("FALHA botao: " + s); }
        for (String s : new String[]{"desligar microfone", "encerrar sessao"}) if (pb.matcher(s).matches()) { falhas++; System.out.println("FALHA botao nao: " + s); }
        System.out.println(falhas == 0 ? "TUDO OK" : falhas + " FALHAS");
    }
}
