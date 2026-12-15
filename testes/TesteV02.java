import com.cleitin.ai.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.regex.*;
public class TesteV02 {
    static int f=0;
    static Pattern pat(String n) throws Exception { Field x=Regras.class.getDeclaredField(n); x.setAccessible(true); return (Pattern)x.get(null);}
    static void casa(String p, String frase, String grupo, String esp) throws Exception {
        Matcher m=pat(p).matcher(Regras.normalizar(frase));
        String got = m.matches() ? (grupo==null?"sim":m.group(grupo)) : "não";
        if(!Objects.equals(got,esp)){f++;System.out.println("FALHA "+p+" \""+frase+"\" -> "+got+" (esperado "+esp+")");}
    }
    static void ev(String frase, String esp, Calendar agora) {
        String n=Regras.normalizar(frase);
        Agenda.Evento e=Agenda.interpretar(n, frase.length()==n.length()?frase:n, agora);
        String got = e==null?"null": e.titulo+" | "+Agenda.descrever(e);
        if(!got.equals(esp)){f++;System.out.println("FALHA evento \""+frase+"\" -> "+got+" (esperado "+esp+")");}
    }
    public static void main(String[] a) throws Exception {
        casa("NOTA","anota comprar pão","t","comprar pao");
        casa("NOTA","anota aí: ligar pro banco","t","ligar pro banco");
        casa("NOTA","cria uma nota que amanhã tem prova","t","amanha tem prova");
        casa("IDEIA","ideia: app que avisa o ônibus","t","app que avisa o onibus");
        casa("IDEIA","tive uma ideia de um jogo","t","de um jogo");
        casa("IDEIA","anota uma ideia fazer o cleitin falar","t","fazer o cleitin falar");
        casa("LER_NOTAS","lê minhas notas",null,"sim");
        casa("LER_NOTAS","o que eu anotei",null,"sim");
        casa("LER_IDEIAS","lê minhas ideias dessa semana",null,"sim");
        casa("APAGAR_NOTA","apaga a última nota","tipo","nota");
        casa("AGENDA_CRIAR","marca reunião sexta às 15h","r","reuniao sexta as 15h");
        casa("AGENDA_CRIAR","coloca na agenda dentista amanhã às 9","r","dentista amanha as 9");
        casa("AGENDA_CRIAR","lembra que tenho prova dia 18/12 às 8h","r","prova dia 18/12 as 8h");
        casa("AGENDA_VER","o que eu tenho amanhã","q","amanha");
        casa("AGENDA_VER","minha agenda de hoje","q","hoje");
        casa("AGENDA_VER","o que tenho essa semana","q","essa semana");
        // segunda-feira 14/12/2026 22:00
        Calendar agora=Calendar.getInstance(); agora.clear(); agora.set(2026,Calendar.DECEMBER,14,22,0);
        ev("Reunião sexta às 15h","Reunião | sexta, 18/12 às 15:00",agora);
        ev("dentista amanhã às 9","Dentista | terça, 15/12 às 09:00",agora);
        ev("prova de cálculo dia 18/12 às 8h","Prova de cálculo | sexta, 18/12 às 08:00",agora);
        ev("aniversário da mãe dia 20","Aniversário da mãe | domingo, 20/12 (dia todo)",agora);
        ev("academia hoje às 18:30","Academia | segunda, 14/12 às 18:30",agora);
        ev("academia às 7 da manhã","Academia | terça, 15/12 às 07:00",agora);
        ev("churrasco sábado às 8 da noite","Churrasco | sábado, 19/12 às 20:00",agora);
        ev("viagem dia 5 de janeiro","Viagem | terça, 05/01 (dia todo)",agora);
        ev("call com o time segunda às 10h","Call com o time | segunda, 21/12 às 10:00",agora);
        ev("dentista depois de amanhã às 14h","Dentista | quarta, 16/12 às 14:00",agora);
        ev("algo sem data","null",agora);
        System.out.println(f==0?"TUDO OK":f+" falha(s)");
    }
}
