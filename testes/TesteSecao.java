import com.cleitin.ai.Regras; import java.lang.reflect.*; import java.util.regex.*;
public class TesteSecao { public static void main(String[] a) throws Exception {
  Field f1=Regras.class.getDeclaredField("SECAO_COMPOSTA"); f1.setAccessible(true); Pattern c=(Pattern)f1.get(null);
  Field f2=Regras.class.getDeclaredField("SECAO_DIRETA"); f2.setAccessible(true); Pattern d=(Pattern)f2.get(null);
  String[] fr={"abre o Instagram e me mostra as mensagens","abra o instagram e vai nas mensagens","entra no insta e abre o direct","mostra minhas mensagens do Instagram","abre as inscrições do YouTube","abre o spotify e me mostra as músicas curtidas","abre o whatsapp e manda oi pro joão"};
  for(String x:fr){String n=Regras.normalizar(x); Matcher m=c.matcher(n); if(!m.matches()) m=d.matcher(n); System.out.println(x+" -> "+(m.matches()? "app="+m.group("app")+" parte="+m.group("parte"):"não"));}
}}
