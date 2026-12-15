import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.regex.*;
public class TestePossessivo {
    static int f=0;
    static Pattern pat(String n) throws Exception { Field x=Regras.class.getDeclaredField(n); x.setAccessible(true); return (Pattern)x.get(null);}
    static String sem(String s) throws Exception { Method m=Regras.class.getDeclaredMethod("semPossessivo",String.class); m.setAccessible(true); return (String)m.invoke(null,s);}
    static void alvo(String pad, String frase, String esp) throws Exception {
        Matcher m=pat(pad).matcher(Regras.normalizar(frase));
        String got = m.matches()? sem(m.group("alvo")) : "(não casou)";
        if(!got.equals(esp)){f++;System.out.println("FALHA "+pad+" \""+frase+"\" -> "+got+" (esperado "+esp+")");}
    }
    public static void main(String[] a) throws Exception {
        alvo("ABRIR","entre no meu whatsapp","whatsapp");
        alvo("ABRIR","abre minha calculadora","calculadora");
        alvo("ABRIR","abre o meu whatsapp","whatsapp");
        alvo("ABRIR","vai no nubank","nubank");
        alvo("ABRIR","acessa o instagram","instagram");
        alvo("ABRIR","abrir calculadora","calculadora");
        alvo("IR","vai nas minhas notificações","notificacoes");
        alvo("IR","abre as configurações e entra em Wi-Fi","wi-fi");
        alvo("IR","vai em bateria","bateria");
        System.out.println(f==0?"TUDO OK":f+" falha(s)");
    }
}
