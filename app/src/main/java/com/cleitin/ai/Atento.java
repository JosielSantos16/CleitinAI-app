package com.cleitin.ai;

/** Regras do modo atento: quando é com o Cleitin, quando é para ele parar e o que parece um pedido. */
final class Atento {
    private Atento() { }

    /** O nome dito no começo ("Cleitin, ...", "ei Cleiton ..."): aí é com ele, com certeza. */
    static final java.util.regex.Pattern CHAMOU = java.util.regex.Pattern.compile(
            "^((ei|oi|ok|o|e ai|eai) )?(cleitin|cleitinho|cleitim|cleiton|cleyton|clayton|kleiton|claiton)\\b");

    private static final java.util.regex.Pattern ENCERRA = java.util.regex.Pattern.compile(
            "^((ei|ok) )?((cleitin|cleitinho|cleitim|cleiton|cleyton|clayton|kleiton|claiton) )?"
            + "(encerra|encerrar|encerre|desliga|desligar|desligue|tchau|chega|fim|pode descansar|descansa|dispensado|"
            + "pode ir|para de ouvir|pare de ouvir|pode parar de ouvir|ate logo|ate mais)"
            + "( (o|a) )?( ?(cleitin|cleitinho|cleitim|cleiton|cleyton|clayton|kleiton|claiton))?$");

    /** "encerrar Cleitin", "tchau Cleitin", "pode descansar"... (sem o nome, só as frases que não confundem). */
    static boolean encerrarCleitin(String norm) {
        if (!ENCERRA.matcher(norm).matches()) return false;
        return CHAMOU.matcher(norm.replaceFirst("^\\S+ ", "")).find() || CHAMOU.matcher(norm).find()
                || norm.matches(".*(cleitin|cleitinho|cleitim|cleiton|cleyton|clayton|kleiton|claiton)$")
                || norm.matches("^(pode descansar|descansa|dispensado|para de ouvir|pare de ouvir|pode parar de ouvir)$");
    }

    private static final java.util.regex.Pattern COMANDO = java.util.regex.Pattern.compile(
            "^(me )?(abre|abra|abrir|abri|toca|toque|tocar|coloca|coloque|poe|bota|bote|pausa|pause|para|pare|continua|"
            + "continue|volta|volte|vai|va|ir|entra|entre|procura|procure|pesquisa|pesquise|busca|busque|manda|mande|"
            + "envia|envie|liga|ligue|ligar|chama|chame|mostra|mostre|fecha|feche|fechar|desce|desca|descer|sobe|suba|"
            + "rola|role|clica|clique|aperta|aperte|escreve|escreva|digita|digite|le|leia|anota|anote|cria|crie|marca|"
            + "marque|agenda|agende|lembra|lembre|aumenta|aumente|diminui|diminua|abaixa|abaixe|muda|mude|troca|troque|"
            + "passa|passe|pula|pule|proxima|anterior|desliga|desligue|ativa|ative|desativa|desative|tira|tire|salva|"
            + "salve|apaga|apague|seleciona|selecione|compartilha|responde|responda|traduz|traduza|explica|explique|"
            + "calcula|calcule|faz|faca|diz|diga|fala|fale|conta|conte|acha|ache|encontra|encontre|baixa|baixe|"
            + "qual|quais|quanto|quantos|quantas|quando|onde|como|que horas|quem|o que|por que|porque|sera|tem|"
            + "preciso|quero|queria|pode|poderia|consegue|da pra|vamos|bora)\\b.*");

    static boolean pareceComando(String norm) {
        return COMANDO.matcher(norm).matches();
    }

}
