package com.cleitin.ai;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.regex.Pattern;
public class TesteEntendedor {
    static int f = 0;
    static void eq(String obtido, String esperado, String d) { if (!obtido.equals(esperado)) { f++; System.out.println("FALHA " + d + ": [" + obtido + "] != [" + esperado + "]"); } else System.out.println("ok " + d); }
    static void tem(String obtido, String trecho, String d) { if (obtido == null || !obtido.contains(trecho)) { f++; System.out.println("FALHA " + d + ": [" + obtido + "] sem [" + trecho + "]"); } else System.out.println("ok " + d + " -> " + obtido); }
    static void nulo(Object o, String d) { if (o != null) { f++; System.out.println("FALHA " + d + ": devia ser nada, deu [" + o + "]"); } else System.out.println("ok " + d); }
    static Pattern P(String n) throws Exception { Field x = Regras.class.getDeclaredField(n); x.setAccessible(true); return (Pattern) x.get(null); }
    static void bate(String regra, String frase) throws Exception {
        String c = Entendedor.canonizar(frase);
        if (!P(regra).matcher(c).matches()) { f++; System.out.println("FALHA " + regra + ": \"" + frase + "\" -> [" + c + "]"); }
        else System.out.println("ok " + regra + ": " + frase + " -> " + c);
    }
    public static void main(String[] a) throws Exception {
        // ---- Acrobat de vários jeitos
        bate("LIVRO", "entra no acrobat e abre o livro de gramática no conteúdo de conjunções");
        bate("LIVRO", "abre o Adobe e abre o pdf de biologia no assunto células");
        bate("LIVRO", "vai no acrobat e abre a apostila de matemática na parte que fala de frações");
        bate("LIVRO", "abre o livro de história no acrobat no tema revolução francesa");
        bate("LIVRO", "acessa o acrobat e procura o livro de física onde fala de energia");
        bate("LIVRO", "Cleitin, por favor, entra no acrobat e abre o livro de química no conteúdo de ligações");
        // ---- Spotify
        bate("MINHA_PLAYLIST", "bota minha playlist tudo de A a C");
        bate("MINHA_PLAYLIST", "quero ouvir minha playlist rock");
        bate("MINHA_PLAYLIST", "coloca a lista sertanejo");
        bate("MINHA_PLAYLIST", "dá play na playlist estudar");
        bate("RETOMAR", "continua a música");
        bate("RETOMAR", "bota o que eu tava ouvindo");
        bate("RETOMAR", "volta a tocar");
        bate("MINHA_PLAYLIST", "toca a playlist do roupa nova na minha biblioteca");
        bate("BAIXAR_APP", "baixa o app do Nubank");
        bate("BAIXAR_APP", "instala o duolingo");
        bate("BAIXAR_APP", "baixar o aplicativo Mercado Livre da play store");
        if (P("BAIXAR_APP").matcher("baixa o volume").matches() && P("VOLUME_REL").matcher("baixa o volume").matches()) System.out.println("ok (volume vem antes na ordem)");
        // ---- abrir apps
        bate("ABRIR", "entra no zap");
        bate("ABRIR", "abre o insta");
        bate("ABRIR", "quero ver o tik tok");
        bate("ABRIR", "vai no bloco de notas");
        bate("ABRIR", "abre o google tradutor");
        bate("ABRIR", "entra no you cut");
        bate("ABRIR", "acessa o linkedin");
        bate("ABRIR", "abre meus emails");
        bate("ABRIR", "abre o navegador");
        bate("ABRIR", "você pode abrir o duolingo pra mim");
        bate("CAMERA", "tira uma selfie");
        bate("CAMERA", "bate uma foto");
        bate("CAMERA", "filma um vídeo");
        // ---- contas e datas
        Calculadora.hojeTeste = LocalDate.of(2026, 12, 15);
        tem(Calculadora.responder("quanto e 17 vezes 23"), "391", "vezes");
        tem(Calculadora.responder("calcula 20% de 350"), "70", "porcentagem");
        tem(Calculadora.responder("raiz quadrada de 144"), null == null ? "12" : "", "raiz (sem verbo)");
        tem(Calculadora.responder("quanto e a raiz quadrada de 144"), "12", "raiz");
        tem(Calculadora.responder("2 elevado a 10"), "1.024", "potência");
        tem(Calculadora.responder("quanto da 1500 dividido por 4"), "375", "divisão");
        tem(Calculadora.responder("quanto e dezessete mais vinte e cinco"), "42", "por extenso");
        tem(Calculadora.responder("quanto e 3,5 vezes 2"), "7", "decimal");
        tem(Calculadora.responder("17 x 23"), "391", "só a conta");
        tem(Calculadora.responder("abre a calculadora e calcula 8 vezes 7"), "56", "na calculadora");
        tem(Calculadora.responder("calcula na calculadora 100 menos 37"), "63", "na calculadora 2");
        tem(Calculadora.responder("qual minha idade se nasci em 2002"), "24 anos", "idade pelo ano");
        tem(Calculadora.responder("nasci em 2002 quantos anos eu tenho"), "24 anos", "idade 2");
        tem(Calculadora.responder("qual a minha idade segundo o ano que eu nasci 1998"), "28", "idade 3 (sem 'em')");
        tem(Calculadora.responder("nasci em 15 de marco de 2002 quantos anos eu tenho"), "24 anos", "idade exata");
        tem(Calculadora.responder("quantos dias faltam pro natal"), "10 dias", "natal");
        tem(Calculadora.responder("que dia e hoje"), "15 de dezembro de 2026", "hoje");
        tem(Calculadora.responder("quantos anos faz desde 2010"), "16 anos", "anos desde");
        tem(Calculadora.responder("que dia da semana foi 7 de setembro de 2022"), "quarta", "dia da semana");
        nulo(Calculadora.responder("toca a playlist 2002"), "não é conta");
        nulo(Calculadora.responder("liga pra minha mae"), "não é conta 2");
        // ---- semelhança
        eq(String.valueOf(Entendedor.porSemelhanca("ta muito escuro aqui")), "liga a lanterna", "escuro");
        eq(String.valueOf(Entendedor.porSemelhanca("tá baixo demais")), "aumenta o volume", "baixo");
        eq(String.valueOf(Entendedor.porSemelhanca("não gosto dessa música")), "proxima musica", "não gosto");
        eq(String.valueOf(Entendedor.porSemelhanca("cadê minhas fotos")), "abre a galeria", "fotos");
        eq(String.valueOf(Entendedor.porSemelhanca("printa a tela")), "tira um print", "print");
        eq(String.valueOf(Entendedor.porSemelhanca("tenho compromisso amanhã?")), "o que eu tenho amanha", "agenda");
        nulo(Entendedor.porSemelhanca("eu acho que ela vem amanhã"), "conversa 1");
        nulo(Entendedor.porSemelhanca("mãe cadê o carregador"), "conversa 2");
        nulo(Entendedor.porSemelhanca("o carro quebrou de novo"), "conversa 3");
        nulo(Entendedor.porSemelhanca("vou dormir"), "conversa 4");
        System.out.println(f == 0 ? "TUDO OK" : f + " FALHAS");
    }
}
