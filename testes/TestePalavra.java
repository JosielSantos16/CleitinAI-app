import java.lang.reflect.*; import java.util.regex.*;
public class TestePalavra { public static void main(String[] a) throws Exception {
  Class<?> c=Class.forName("com.cleitin.ai.VigiaService"); Method m=c.getDeclaredMethod("padrao",String.class); m.setAccessible(true);
  Pattern p=(Pattern)m.invoke(null,"cleitin, cleiton, cleitinho, clayton");
  for(String s:new String[]{"ei cleiton","cleitin","o clayton chegou","creiton","leite","cleitinho anota"}) System.out.println(s+" -> "+p.matcher(com.cleitin.ai.Regras.normalizar(s)).find());
}}
