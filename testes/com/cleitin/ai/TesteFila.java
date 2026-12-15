package com.cleitin.ai;
import java.util.*;
public class TesteFila {
    static class Falso extends Cerebro {
        String n; String erro; int vezes=0;
        Falso(String n, String erro){this.n=n;this.erro=erro;}
        public String nome(){return n;}
        public String perguntar(String s,String m) throws Exception { vezes++; if(erro!=null) throw new Exception(erro); chamadas++; return "{\"ok\":\""+n+"\"}"; }
    }
    public static void main(String[] a) throws Exception {
        Falso lite=new Falso("Gemini A","a cota gratuita do Gemini acabou por agora"), groq=new Falso("Groq B",null), olla=new Falso("Ollama C",null);
        CerebroFila f=new CerebroFila(Arrays.asList(lite,groq,olla));
        String r1=f.perguntar("s","m"); String r2=f.perguntar("s","m");
        System.out.println(r1+" "+r2+" lite chamado "+lite.vezes+"x (esperado 1: fica de lado) | "+f.resumoUso()+" | "+f.nome());
        Falso x=new Falso("X","HTTP 503"), y=new Falso("Y","sem rede");
        try { new CerebroFila(Arrays.asList(x,y)).perguntar("s","m"); } catch(Exception e){ System.out.println("todos falham -> "+e.getMessage()); }
    }
}
