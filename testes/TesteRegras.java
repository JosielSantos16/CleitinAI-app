import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.*;
import java.util.regex.*;

public class TesteRegras {
    static int falhas = 0;
    static Pattern pat(String nome) throws Exception {
        Field f = Regras.class.getDeclaredField(nome); f.setAccessible(true); return (Pattern) f.get(null);
    }
    static void casa(String padrao, String frase, boolean esperado) throws Exception {
        boolean r = pat(padrao).matcher(Regras.normalizar(frase)).matches();
        if (r != esperado) { falhas++; System.out.println("FALHA " + padrao + " <- \"" + frase + "\" deu " + r); }
    }
    static void hora(String s, String esp) throws Exception {
        Method m = Regras.class.getDeclaredMethod("hora", String.class); m.setAccessible(true);
        int[] r = (int[]) m.invoke(null, s);
        String got = r == null ? "null" : String.format("%02d:%02d", r[0], r[1]);
        if (!got.equals(esp)) { falhas++; System.out.println("FALHA hora(" + s + ") = " + got + " esperado " + esp); }
    }
    static void dur(String s, Integer esp) throws Exception {
        Method m = Regras.class.getDeclaredMethod("duracao", String.class); m.setAccessible(true);
        Object r = m.invoke(null, s);
        if (!Objects.equals(r, esp)) { falhas++; System.out.println("FALHA duracao(" + s + ") = " + r + " esperado " + esp); }
    }
    public static void main(String[] a) throws Exception {
        casa("AJUDA", "O que você sabe fazer?".replace("?",""), true);
        casa("LANTERNA", "liga a lanterna", true);
        casa("LANTERNA", "Apaga a lanterna", true);
        casa("PAUSAR", "pausa", true); casa("PAUSAR", "pausar a música", true);
        casa("PROXIMA", "próxima", true); casa("PROXIMA", "pula essa música", true);
        casa("ANTERIOR", "música anterior", true);
        casa("VOLUME_NUM", "volume 7", true); casa("VOLUME_NUM", "volume 50%", true);
        casa("VOLUME_NUM", "deixa o volume em sete", true);
        casa("VOLUME_PAL", "volume no máximo", true); casa("VOLUME_PAL", "volume mudo", true);
        casa("VOLUME_REL", "aumentar volume", true); casa("VOLUME_REL", "diminui o volume 3", true);
        casa("BRILHO_NUM", "brilho 50%", true); casa("BRILHO_PAL", "brilho no máximo", true);
        casa("BRILHO_REL", "diminui o brilho", true);
        casa("ALARME", "alarme para 6:30", true); casa("ALARME", "me acorda às 7 da manhã", true);
        casa("ALARME", "cria um alarme para as sete e meia da noite", true);
        casa("TIMER", "timer de 5 minutos", true); casa("TIMER", "coloca um timer de dez segundos", true);
        casa("LIGACAO", "liga para Maria", true); casa("LIGACAO", "telefona pra Maria Teste", true);
        casa("WHATSAPP", "manda mensagem para Maria dizendo chego já", true);
        casa("WHATSAPP", "envia um zap pro João: oi", true);
        casa("YOUTUBE", "pesquisa lofi no youtube", true); casa("YOUTUBE", "toca Legião Urbana no YouTube", true);
        casa("YOUTUBE", "pesquisa no youtube receita de bolo", true);
        casa("GOOGLE", "pesquisa clima amanhã", true);
        casa("NAVEGAR", "navega até a rodoviária", true); casa("MAPA", "onde fica o shopping", true);
        casa("RECURSO", "liga o wifi", true); casa("RECURSO", "desativa o bluetooth", true);
        casa("IR", "abre as configurações e entra em Wi-Fi", true);
        casa("IR", "vai em bateria", true); casa("IR", "sobre o telefone", true);
        casa("ABRIR", "abre o nubank", true); casa("ABRIR", "abrir calculadora", true);
        // não devem casar
        casa("PAUSAR", "para", false);
        casa("VOLUME_NUM", "volume alto demais", false);
        // alvos de configurações
        Matcher m = pat("IR").matcher(Regras.normalizar("abre as configurações e entra em Wi-Fi")); m.matches();
        if (!m.group("alvo").equals("wi-fi")) { falhas++; System.out.println("FALHA alvo IR = " + m.group("alvo")); }
        m = pat("IR").matcher(Regras.normalizar("vai em sobre o telefone")); m.matches();
        if (!m.group("alvo").equals("sobre o telefone")) { falhas++; System.out.println("FALHA alvo IR 2 = " + m.group("alvo")); }
        m = pat("IR").matcher(Regras.normalizar("configurações de bateria")); m.matches();
        if (!m.group("alvo").equals("bateria")) { falhas++; System.out.println("FALHA alvo IR 3 = " + m.group("alvo")); }
        m = pat("WHATSAPP").matcher(Regras.normalizar("manda mensagem para Maria dizendo chego já")); m.matches();
        if (!m.group("alvo").equals("maria") || !m.group("msg").equals("chego ja")) { falhas++; System.out.println("FALHA whats " + m.group("alvo") + "|" + m.group("msg")); }
        hora("7", "07:00"); hora("7h", "07:00"); hora("6:30", "06:30"); hora("8h45", "08:45");
        hora("7 e meia", "07:30"); hora("sete e quinze", "07:15"); hora("vinte e uma", "21:00");
        hora("meio dia", "12:00"); hora("8 da noite", "20:00"); hora("7 da manha", "07:00");
        hora("sete e meia da noite", "19:30"); hora("25", "null");
        dur("5 minutos", 300); dur("1 hora e 30 minutos", 5400); dur("meia hora", 1800);
        dur("dez segundos", 10); dur("3", 180);
        System.out.println(falhas == 0 ? "TUDO OK" : falhas + " falha(s)");
    }
}
