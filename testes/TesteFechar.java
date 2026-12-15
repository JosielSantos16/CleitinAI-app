import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.regex.*;
public class TesteFechar {
    public static void main(String[] a) throws Exception {
        Field f=Regras.class.getDeclaredField("FECHAR"); f.setAccessible(true); Pattern p=(Pattern)f.get(null);
        Field t=Regras.class.getDeclaredField("TUDO"); t.setAccessible(true); Pattern tudo=(Pattern)t.get(null);
        Method d=Regras.class.getDeclaredMethod("distancia",String.class,String.class); d.setAccessible(true);
        int falhas=0;
        String[][] c={{"feche o whatsaap","whatsaap"},{"fecha o WhatsApp","whatsapp"},{"sai do instagram","instagram"},{"fecha tudo","tudo"},{"encerra o spotify","spotify"},{"fecha os apps abertos","apps abertos"}};
        for(String[] x:c){Matcher m=p.matcher(Regras.normalizar(x[0])); String g=m.matches()?m.group("alvo"):"não"; if(!g.equals(x[1])){falhas++;System.out.println("FALHA "+x[0]+" -> "+g);}}
        if(!tudo.matcher("tudo").matches()||!tudo.matcher("apps abertos").matches()){falhas++;System.out.println("FALHA tudo");}
        int dist=(int)d.invoke(null,"whatsaap","whatsapp"); if(dist<1||dist>2){falhas++;System.out.println("FALHA dist "+dist);}
        int dist2=(int)d.invoke(null,"instagran","instagram"); if(dist2!=1){falhas++;System.out.println("FALHA dist2 "+dist2);}
        System.out.println(falhas==0?"TUDO OK":falhas+" falha(s)");
    }
}
