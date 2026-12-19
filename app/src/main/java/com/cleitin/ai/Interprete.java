package com.cleitin.ai;

import org.json.JSONObject;

/**
 * Quando nenhuma regra reconhece a frase, o Interprete pergunta ao cérebro (uma única chamada)
 * qual comando conhecido a pessoa quis dizer: "quero ouvir Legião" -> "toca Legião no Spotify".
 * Se não houver comando equivalente (pedido de vários passos), devolve null e o pedido vai para o agente.
 */
public final class Interprete {
    private Interprete() { }

    private static final String SISTEMA =
            "Você traduz pedidos em português para UM comando que o assistente CleitinAI conhece.\n"
            + "Responda SOMENTE com JSON: {\"comando\": \"...\"} ou {\"comando\": null} se nenhum comando serve.\n"
            + "Comandos conhecidos (use exatamente estes formatos):\n"
            + "abre <app> | fecha <app> | fecha tudo | vai em <configuração> (wi-fi, bluetooth, bateria, tela, som...)\n"
            + "liga a lanterna | desliga a lanterna | liga o wifi | desliga o bluetooth\n"
            + "volume <0-15> | volume <N>% | volume no máximo | volume mudo | aumenta o volume | diminui o volume\n"
            + "brilho <N>% | brilho no máximo | diminui o brilho | aumenta o brilho\n"
            + "pausa | continua | próxima | anterior | toca <música/artista/playlist> no Spotify\n"
            + "pesquisa <texto> no YouTube | pesquisa <texto> | navega até <lugar> | onde fica <lugar>\n"
            + "alarme para <HH:MM> | timer de <N> minutos\n"
            + "anota <texto> | ideia: <texto> | lê minhas notas | lê minhas ideias | apaga a última nota\n"
            + "marca <evento> <dia> às <hora> | o que eu tenho hoje | o que eu tenho amanhã | o que eu tenho essa semana\n"
            + "liga para <contato> | liga para <contato> no whatsapp | encerra a chamada | manda mensagem para <contato> dizendo <texto>\n"
            + "voltar | início | recentes | notificações | bloquear tela | tirar print | o que você sabe fazer\n"
            + "Exemplos:\n"
            + "\"quero ouvir legião urbana\" -> {\"comando\": \"toca legião urbana no Spotify\"}\n"
            + "\"tá muito alto\" -> {\"comando\": \"diminui o volume\"}\n"
            + "\"some com o whatsapp\" -> {\"comando\": \"fecha o whatsapp\"}\n"
            + "\"me lembra de comprar leite\" -> {\"comando\": \"anota comprar leite\"}\n"
            + "\"tenho dentista quinta 14h\" -> {\"comando\": \"marca dentista quinta às 14h\"}\n"
            + "\"tá escuro aqui\" -> {\"comando\": \"liga a lanterna\"}\n"
            + "\"abre o whatsapp e manda oi pro joão no grupo da família\" -> {\"comando\": null}\n"
            + "\"abre o acrobat no livro de gramática no capítulo de conjunções\" -> {\"comando\": null}\n"
            + "\"entra no youtube e coloca o último vídeo do canal X\" -> {\"comando\": null}\n"
            + "REGRA: se o pedido quer algo DENTRO do app (um arquivo, livro, capítulo, conversa, vídeo, página, "
            + "configuração específica), responda null. Nunca corte parte do pedido.\n"
            + "Mantenha nomes, textos e números exatamente como a pessoa disse.";

    /**
     * Pedido com cara de tarefa de várias etapas ("abre o youtube e pesquisa X", "entra no insta e curte a última
     * foto"): não vale a pena perguntar se é um comando rápido; vai direto para o agente.
     */
    static boolean ehTarefa(String pedido) {
        String n = Regras.normalizar(pedido);
        int palavras = n.split(" ").length;
        return palavras >= 7 || n.matches(".*\\b(e depois|depois|e)\\b (pesquis|procur|busc|clic|toc|abr|mand|escrev|digit|curt|"
                + "respond|mostr|ve |ver |le |ler|coloc|bot|entr|selecion|escolh|baix|instal|compart|salv|copi).*");
    }

    /**
     * O cérebro reduziu um pedido longo a só "abre X"? Então ele jogou fora o resto do pedido
     * ("abre o acrobat o livro de gramática no capítulo de conjunções"). Melhor mandar para o agente.
     */
    static boolean perdeuParte(String pedido, String comando) {
        String c = Regras.normalizar(comando);
        if (!c.matches("^(abre|abrir|abra|entra|entrar|vai|va|acessa|acessar|inicia|iniciar) .*")) return false;
        int pp = Regras.normalizar(pedido).split(" ").length;
        int pc = c.split(" ").length;
        return pp >= pc + 3;
    }

    /** Devolve o comando traduzido, ou null. Faz uma chamada de rede: não chame na thread principal. */
    public static String traduzir(Cerebro cerebro, String pedido) {
        try {
            String bruta = cerebro.perguntar(SISTEMA, "Pedido: " + pedido);
            JSONObject j = Agente.extrairJson(bruta);
            if (j.isNull("comando")) return null;
            String c = j.optString("comando", "").trim();
            if (c.isEmpty() || c.equalsIgnoreCase(pedido.trim())) return null;
            if (perdeuParte(pedido, c)) return null; // "abre o acrobat" de um pedido maior: vai para o agente
            return c;
        } catch (Exception e) {
            return null;
        }
    }
}
