package com.cleitin.ai;
public class TesteV07 {
    static int falhas = 0;
    static void eq(String a, String b) { if (!a.equals(b)) { falhas++; System.out.println("FALHA: [" + a + "] != [" + b + "]"); } else System.out.println("ok: " + a); }
    static void sim(boolean v, String d) { if (!v) { falhas++; System.out.println("FALHA: " + d); } else System.out.println("ok: " + d); }
    public static void main(String[] x) {
        eq(Regras.corrigirVoz("Cleitin, liga pra minha mãe"), "liga pra minha mãe");
        eq(Regras.corrigirVoz("ei Cleiton liga pra minha mãe por favor"), "liga pra minha mãe");
        eq(Regras.corrigirVoz("você pode ligar pra minha mãe?"), "ligar pra minha mãe");
        eq(Regras.corrigirVoz("pode ligar"), "pode ligar");
        eq(Regras.corrigirVoz("por favor, abre o WhatsApp"), "abre o WhatsApp");
        eq(Regras.corrigirVoz("a nota comprar pão"), "anota comprar pão");
        sim(Interprete.perdeuParte("abra o acrobat o livro de gramatica no capitulo de conjuncoes", "abre acrobat"), "acrobat vai pro agente");
        sim(!Interprete.perdeuParte("some com o whatsapp", "fecha o whatsapp"), "fecha não é abre");
        sim(!Interprete.perdeuParte("quero ver o insta", "abre o instagram"), "pedido curto ok");
        java.util.regex.Pattern p = VigiaService.padrao(Config.PALAVRAS_PADRAO);
        sim(p.matcher("leite").find(), "leite acorda");
        sim(p.matcher("tim").find(), "tim acorda");
        sim(!p.matcher("unk").find(), "unk não acorda");
        String body = "HTTP 429: {\"error\":{\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.QuotaFailure\",\"violations\":[{\"quotaId\":\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\"}]},{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\": \"34s\"}]}}";
        sim(CerebroGemini.segundosParaTentar(body) == 34, "retryDelay 34");
        sim(!CerebroGemini.porDia(body), "por minuto");
        sim(CerebroGemini.porDia("GenerateRequestsPerDayPerProjectPerModel-FreeTier"), "por dia");
        sim(Cerebro.pausaSugerida("x [pausa=3600]") == 3600, "pausa");
        eq(Cerebro.semMarcas("a cota acabou [pausa=60]"), "a cota acabou");
        System.out.println(falhas == 0 ? "TUDO OK" : falhas + " FALHAS");
    }
}
