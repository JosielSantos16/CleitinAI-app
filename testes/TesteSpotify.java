import com.cleitin.ai.Regras;
import java.lang.reflect.*;
import java.util.regex.*;
public class TesteSpotify {
    public static void main(String[] a) throws Exception {
        Field f=Regras.class.getDeclaredField("SPOTIFY"); f.setAccessible(true); Pattern sp=(Pattern)f.get(null);
        Field g=Regras.class.getDeclaredField("YOUTUBE"); g.setAccessible(true); Pattern yt=(Pattern)g.get(null);
        String[] frases={"toque mamonas assassinas no spotify","toca musica do Legião Urbana no Spotify","coloca a playlist de estudo","toca lofi no youtube"};
        for(String fr:frases){ String n=Regras.normalizar(fr); Matcher m=sp.matcher(n);
            System.out.println(fr+" -> youtube="+yt.matcher(n).matches()+" spotify="+(m.matches()? m.group("q")+(m.group("sp")!=null?" [spotify]":""):"não"));}
    }
}
