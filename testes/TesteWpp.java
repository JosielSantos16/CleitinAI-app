import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.regex.*;
public class TesteWpp {
    public static void main(String[] a) throws Exception {
        Field f=Regras.class.getDeclaredField("CHAMADA_WPP"); f.setAccessible(true); Pattern p=(Pattern)f.get(null);
        Field l=Regras.class.getDeclaredField("LIGACAO"); l.setAccessible(true); Pattern lig=(Pattern)l.get(null);
        String[] fr={"liga pra minha mãe no WhatsApp","ligue para a Mãe no zap","faz uma chamada de vídeo com a mãe no whatsapp","videochamada com a Dani","chama o João no WhatsApp","liga pra minha mãe"};
        for(String x:fr){Matcher m=p.matcher(Regras.normalizar(x)); String r; if(m.matches()){ String alvo=m.start("alvo")>=0?m.group("alvo"):m.group("alvo2"); r="WPP alvo="+alvo+" video="+(m.group("video")!=null||m.group("v2")!=null);} else {Matcher m2=lig.matcher(Regras.normalizar(x)); r=m2.matches()?"LIGACAO alvo="+m2.group("alvo"):"nada";} System.out.println(x+" -> "+r);}
    }
}
