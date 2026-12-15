import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.regex.*;
public class TesteVoz {
    public static void main(String[] a) throws Exception {
        Method c=Regras.class.getDeclaredMethod("corrigirVoz",String.class); c.setAccessible(true);
        Field f=Regras.class.getDeclaredField("NOTA"); f.setAccessible(true); Pattern nota=(Pattern)f.get(null);
        Field g=Regras.class.getDeclaredField("AGENDA_CRIAR"); g.setAccessible(true); Pattern ag=(Pattern)g.get(null);
        String[][] casos={{"a nota está o Cleitinho","NOTA"},{"A nota comprar pão","NOTA"},{"Cleitin, anota testar","NOTA"},
                          {"a genda dentista amanhã às 9","AG"},{"há nota ligar pro banco","NOTA"},{"a nota que amanhã tem prova","NOTA"}};
        int falhas=0;
        for(String[] cs:casos){ String corr=(String)c.invoke(null,cs[0]); String n=Regras.normalizar(corr);
            Matcher m=(cs[1].equals("NOTA")?nota:ag).matcher(n); boolean ok=m.matches();
            System.out.println((ok?"ok    ":"FALHA ")+cs[0]+" -> "+corr+(ok?"  ["+m.group(cs[1].equals("NOTA")?"t":"r")+"]":""));
            if(!ok)falhas++; }
        System.out.println(falhas==0?"TUDO OK":falhas+" falha(s)");
    }
}
