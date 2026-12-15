package com.cleitin.ai;
import java.lang.reflect.Field;
import java.util.regex.*;
public class TesteLivro {
    public static void main(String[] a) throws Exception {
        Field x = Regras.class.getDeclaredField("LIVRO"); x.setAccessible(true);
        Pattern p = (Pattern) x.get(null);
        String[] frases = {"Abra o acrobat o livro de gramática no capítulo de conjunções",
            "abra o acrobat o livro gramática no capítulo que fala de conjunções",
            "abre o livro de história no capítulo 3",
            "abre o pdf da apostila de matemática na página 50",
            "abra o livro O Pequeno Príncipe",
            "abre o Adobe Acrobat no livro de biologia na parte sobre células",
            "abre o whatsapp"};
        for (String f : frases) {
            String n = Regras.normalizar(Regras.corrigirVoz(f));
            Matcher m = p.matcher(n);
            System.out.println(m.matches() ? "[" + m.group("livro") + "] tipo=" + m.group("tipo") + " cap=[" + m.group("cap") + "]  <- " + f : "NÃO  <- " + f);
        }
        System.out.println(Livros.nota(Livros.palavras("gramatica"), "Gramática Completa - Bechara") + " " + Livros.nota(Livros.palavras("conjunções"), "Capítulo 8 - Conjunção"));
        System.out.println(Livros.nota(Livros.palavras("conjunções"), "Conjunções coordenativas") + " " + Livros.nota(Livros.palavras("gramatica"), "Historia do Brasil"));
    }
}
