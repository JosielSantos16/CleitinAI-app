package com.cleitin.ai;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Modo agente: lê a tela, pergunta ao cérebro qual é a próxima ação, executa e repete.
 * Nunca toca em botões de enviar/pagar/excluir e nunca digita em campo de senha: para e avisa.
 */
public class Agente {

    public interface Ouvinte {
        void progresso(String linha);
        void fim(String resposta, String uso);
    }

    private static final Pattern SENSIVEL = Pattern.compile(
            "(?i).*\\b(enviar|envia|send|pagar|pagamento|pague|comprar|compra|finalizar|excluir|exclui|apagar|apaga|"
            + "deletar|delete|remover|desinstalar|confirmar|confirma|transferir|transferencia|pix|assinar|postar|publicar|"
            + "pay|buy|confirm|remove|uninstall)\\b.*");

    private static final String[] APPS_DE_MENSAGEM = {"com.whatsapp", "com.whatsapp.w4b", "org.telegram", "com.instagram",
            "com.facebook.orca", "com.facebook.lite", "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.google.android.gm", "com.microsoft.office.outlook", "org.thoughtcrime.securesms", "com.discord",
            "com.linkedin.android", "com.zhiliaoapp.musically"};

    private static final String SISTEMA =
            "Você é o CleitinAI, um agente que controla um celular Android tocando na tela por mim.\n"
            + "A cada passo você recebe o pedido, o app aberto, as ações já feitas e a tela atual.\n"
            + "Responda SOMENTE com um JSON de UMA ação, sem texto fora do JSON. Formatos:\n"
            + "{\"pensamento\": \"...\", \"acao\": \"tocar\", \"id\": 3}\n"
            + "{\"pensamento\": \"...\", \"acao\": \"digitar\", \"id\": 5, \"texto\": \"...\", \"enter\": true}   "
            + "(enter true = já aperta Pesquisar/Enter depois de digitar; use em buscas)\n"
            + "{\"pensamento\": \"...\", \"acao\": \"deslizar\", \"direcao\": \"baixo\"}   (ou \"cima\")\n"
            + "{\"pensamento\": \"...\", \"acao\": \"abrir_app\", \"nome\": \"YouTube\"}\n"
            + "{\"pensamento\": \"...\", \"acao\": \"voltar\"}\n"
            + "{\"pensamento\": \"...\", \"acao\": \"inicio\"}\n"
            + "{\"pensamento\": \"...\", \"acao\": \"enter\"}   (tecla Enter/Pesquisar do teclado)\n"
            + "{\"pensamento\": \"...\", \"acao\": \"esperar\"}\n"
            + "{\"pensamento\": \"...\", \"acao\": \"concluido\", \"resposta\": \"resumo curto para o usuário\"}\n"
            + "Regras:\n"
            + "- Só toque em itens da lista \"Itens tocáveis\", pelo número entre colchetes. Nunca invente números.\n"
            + "- Prefira o item cujo texto contém as palavras do pedido.\n"
            + "- Se nada na tela tem a ver com o pedido, deslize para baixo antes de tocar em outra coisa.\n"
            + "- Os \"Textos na tela\" são só de leitura: não dá para tocar neles.\n"
            + "- Para abrir um app use abrir_app com o nome que aparece no celular.\n"
            + "- Para digitar, use o id do campo de texto.\n"
            + "- Se a tela não mudou depois de uma ação, tente algo diferente.\n"
            + "- Quando terminar, ou se a tela já responde a pergunta, use concluido.\n"
            + "- Seja rápido: \"pensamento\" com no máximo 10 palavras. Em buscas, digite já com \"enter\": true.\n"
            + "- Se esta ação TERMINA o pedido (ex.: tocar no vídeo/música/conversa pedida), acrescente "
            + "\"fim\": true e \"resposta\": \"resumo curto\" na mesma ação, para não gastar outro passo.\n"
            + "Exemplo: pedido \"vai em Wi-Fi\" e a tela tem [2] \"Conexões / Wi-Fi • Bluetooth\" -> "
            + "{\"pensamento\": \"O Wi-Fi fica em Conexões\", \"acao\": \"tocar\", \"id\": 2}";

    private final Context ctx;
    private final Cerebro cerebro;
    private final int maxPassos;
    private volatile boolean parar = false;

    public Agente(Context ctx, Cerebro cerebro, int maxPassos) {
        this.ctx = ctx.getApplicationContext();
        this.cerebro = cerebro;
        this.maxPassos = maxPassos;
    }

    public void parar() { parar = true; }

    /** Roda numa thread separada. */
    public void executar(String pedido, Ouvinte ouvinte) {
        new Thread(() -> {
            String resposta;
            try {
                cerebro.zerarContagem();
                resposta = rodar(pedido, ouvinte);
            } catch (Exception e) {
                resposta = "Não consegui fazer isso: " + Cerebro.encurtar(Cerebro.semMarcas(e.getMessage()), 400);
            }
            ouvinte.fim(resposta, cerebro.resumoUso());
        }, "cleitin-agente").start();
    }

    /** Espera o app abrir de verdade (até 3 s) e mais um instante para a tela carregar. */
    private static void esperarApp(CleitinService s, String pacote) {
        for (int i = 0; i < 20 && !pacote.equals(s.pacoteAtual()); i++) SystemClock.sleep(150);
        SystemClock.sleep(400);
    }

    private String rodar(String pedido, Ouvinte ouvinte) throws Exception {
        CleitinService s = CleitinService.get();
        if (s == null) return "O serviço de acessibilidade está desligado. Ative em \"Ativar acessibilidade\".";

        // sai da tela do próprio Cleitin para o agente ver o celular
        if (ctx.getPackageName().equals(s.pacoteAtual())) {
            s.inicio();
            SystemClock.sleep(900);
        }

        List<String> historico = new ArrayList<>();
        String ultimaAcao = "";

        // "abre o X e ...": abre o app na hora, sem gastar um passo de IA
        java.util.regex.Matcher pre = java.util.regex.Pattern.compile(
                "^(abre|abrir|abra|entra no|entra na|entre no|entre na|vai no|vai na|acessa)( o| a| meu| minha)? (.+?) e (.+)$")
                .matcher(Regras.normalizar(pedido));
        if (pre.matches()) {
            String[] app = Regras.acharAppNoCelular(ctx, pre.group(3));
            Intent abrir = app == null ? null : ctx.getPackageManager().getLaunchIntentForPackage(app[1]);
            if (abrir != null) {
                abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(abrir);
                ouvinte.progresso("→ abrir_app \"" + app[0] + "\"");
                historico.add("abrir_app \"" + app[0] + "\" (já está aberto)");
                esperarApp(s, app[1]);
            }
        }
        for (int passo = 1; passo <= maxPassos; passo++) {
            if (parar) return "Parei, como você pediu.";
            s = CleitinService.get();
            if (s == null) return "O serviço de acessibilidade foi desligado.";

            CleitinService.Tela tela = s.lerTela();
            ouvinte.progresso("[" + passo + "/" + maxPassos + "] pensando…");

            JSONObject acao = null;
            String erro = null;
            for (int tentativa = 0; tentativa < 3 && acao == null; tentativa++) {
                String msg = montarMensagem(pedido, passo, tela, historico, erro);
                String bruta = cerebro.perguntar(SISTEMA, msg);
                try {
                    acao = validar(extrairJson(bruta), tela);
                } catch (Exception e) {
                    erro = e.getMessage();
                    acao = null;
                }
            }
            if (acao == null) return "O cérebro não devolveu uma ação válida (" + erro + ").";
            if (parar) return "Parei, como você pediu.";

            String tipo = acao.getString("acao");
            String pensamento = acao.optString("pensamento", "");
            if (!pensamento.isEmpty()) ouvinte.progresso("💭 " + pensamento);

            if (tipo.equals("concluido")) {
                return acao.optString("resposta", "Pronto.");
            }

            String antes = tela.assinatura();
            String descricao;
            switch (tipo) {
                case "tocar": {
                    CleitinService.Elemento e = tela.itens.get(acao.getInt("id"));
                    if (SENSIVEL.matcher(Regras.semAcento(e.rotulo)).matches()) {
                        return "Parei antes de tocar em \"" + e.rotulo + "\". Esse botão pode enviar, pagar ou apagar "
                                + "algo, então toque você mesmo se quiser continuar.";
                    }
                    descricao = "tocar [" + e.numero + "] \"" + e.rotulo + "\"";
                    ouvinte.progresso("→ " + descricao);
                    s.tocar(e);
                    break;
                }
                case "digitar": {
                    CleitinService.Elemento e = acao.has("id") ? tela.itens.get(acao.getInt("id")) : null;
                    if (e != null && e.senha) {
                        return "Parei: o próximo passo seria digitar numa senha, e isso eu não faço. Digite você mesmo.";
                    }
                    String t = acao.getString("texto");
                    descricao = "digitar \"" + t + "\"" + (e != null ? " em [" + e.numero + "]" : "");
                    ouvinte.progresso("→ " + descricao);
                    if (!s.digitar(e, t)) {
                        descricao += " → não achei campo de texto";
                    } else if (acao.optBoolean("enter", false)) {
                        boolean appDeMensagem = false;
                        for (String app : APPS_DE_MENSAGEM) if (tela.pacote.startsWith(app)) appDeMensagem = true;
                        if (appDeMensagem) {
                            descricao += " (não apertei Enter: aqui isso pode enviar a mensagem)";
                        } else {
                            SystemClock.sleep(250);
                            s.enter();
                            descricao += " + enter";
                            ouvinte.progresso("→ enter");
                        }
                    }
                    break;
                }
                case "deslizar": {
                    String d = "cima".equals(acao.optString("direcao")) ? "cima" : "baixo";
                    descricao = "deslizar " + d;
                    ouvinte.progresso("→ " + descricao);
                    s.rolar(d);
                    break;
                }
                case "abrir_app": {
                    String nome = acao.getString("nome");
                    String[] app = Regras.acharAppNoCelular(ctx, nome);
                    if (app == null) {
                        descricao = "abrir_app \"" + nome + "\" → app não encontrado";
                    } else {
                        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(app[1]);
                        if (i != null) {
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            ctx.startActivity(i);
                        }
                        descricao = "abrir_app \"" + app[0] + "\"";
                        esperarApp(s, app[1]);
                    }
                    ouvinte.progresso("→ " + descricao);
                    break;
                }
                case "voltar":
                    descricao = "voltar";
                    ouvinte.progresso("→ voltar");
                    s.voltar();
                    break;
                case "inicio":
                    descricao = "inicio";
                    ouvinte.progresso("→ início");
                    s.inicio();
                    break;
                case "enter": {
                    for (String app : APPS_DE_MENSAGEM) {
                        if (tela.pacote.startsWith(app)) {
                            return "Parei antes de apertar Enter: neste app isso pode enviar a mensagem. "
                                    + "Confira e envie você mesmo.";
                        }
                    }
                    descricao = "enter";
                    ouvinte.progresso("→ enter");
                    if (!s.enter()) descricao += " → não funcionou";
                    break;
                }
                default: // esperar
                    descricao = "esperar";
                    ouvinte.progresso("→ esperando…");
                    SystemClock.sleep(1500);
            }

            // espera a tela reagir (olha a cada 0,15 s) em vez de esperar sempre 0,8 s
            if (!tipo.equals("esperar") && !tipo.equals("abrir_app")) s.esperarTelaAssentar(antes, 1500);
            CleitinService s2 = CleitinService.get();
            if (s2 != null && !tipo.equals("esperar") && s2.lerTela().assinatura().equals(antes)) {
                descricao += " → a tela NÃO mudou";
            }
            if (acao.optBoolean("fim", false) && !descricao.contains("NÃO mudou") && !descricao.contains("não ")) {
                return acao.optString("resposta", "Pronto.");
            }
            if (descricao.equals(ultimaAcao)) descricao += " (repetida: tente outra coisa)";
            ultimaAcao = descricao;
            historico.add(descricao);
        }
        return "Cheguei ao limite de " + maxPassos + " passos sem terminar. Tente dividir o pedido em partes menores.";
    }

    private String montarMensagem(String pedido, int passo, CleitinService.Tela tela, List<String> historico,
                                  String erro) {
        StringBuilder sb = new StringBuilder();
        sb.append("Pedido do usuário: ").append(pedido).append('\n');
        sb.append("Passo ").append(passo).append(" de ").append(maxPassos).append(".\n");
        sb.append("App em primeiro plano: ").append(tela.pacote.isEmpty() ? "(desconhecido)" : tela.pacote).append("\n\n");
        sb.append("Ações já feitas:\n");
        if (historico.isEmpty()) sb.append("(nenhuma)\n");
        // economia de cota: só as últimas 8 ações, no máximo 60 itens e 25 textos curtos da tela
        int ini = Math.max(0, historico.size() - 8);
        if (ini > 0) sb.append("(").append(ini).append(" ações antes destas)\n");
        for (int i = ini; i < historico.size(); i++) sb.append(i + 1).append(". ").append(historico.get(i)).append('\n');
        sb.append("\nItens tocáveis:\n");
        if (tela.itens.isEmpty()) sb.append("(nenhum: a tela pode estar carregando)\n");
        int nItens = 0;
        for (CleitinService.Elemento e : tela.itens) {
            if (++nItens > 60) { sb.append("(mais itens abaixo; deslize para ver)\n"); break; }
            sb.append('[').append(e.numero).append("] \"").append(e.rotulo).append('"');
            List<String> tags = new ArrayList<>();
            if (e.editavel) tags.add(e.senha ? "campo de senha" : "campo de texto");
            if (e.checavel) tags.add(e.marcado ? "ligado" : "desligado");
            if (!tags.isEmpty()) sb.append(" (").append(String.join(", ", tags)).append(')');
            sb.append('\n');
        }
        if (!tela.textos.isEmpty()) {
            sb.append("\nTextos na tela (só leitura, NÃO são tocáveis):\n");
            int nTextos = 0;
            for (String t : tela.textos) {
                if (++nTextos > 25) break;
                sb.append("- ").append(t.length() > 80 ? t.substring(0, 80) + "…" : t).append('\n');
            }
        }
        if (tela.rolavel) sb.append("\n(A tela rola: use deslizar para ver mais itens.)\n");
        if (erro != null) sb.append("\nSua resposta anterior foi recusada: ").append(erro).append(". Responda de novo.\n");
        return sb.toString();
    }

    static JSONObject extrairJson(String bruta) throws Exception {
        if (bruta == null) throw new Exception("resposta vazia");
        int ini = bruta.indexOf('{'), fim = bruta.lastIndexOf('}');
        if (ini < 0 || fim <= ini) throw new Exception("não veio JSON");
        return new JSONObject(bruta.substring(ini, fim + 1));
    }

    static JSONObject validar(JSONObject a, CleitinService.Tela tela) throws Exception {
        String tipo = a.optString("acao", "");
        switch (tipo) {
            case "tocar": {
                if (!a.has("id")) throw new Exception("\"tocar\" precisa de \"id\"");
                int id = a.getInt("id");
                if (id < 0 || id >= tela.itens.size()) {
                    throw new Exception("o número " + id + " não existe na lista de itens tocáveis");
                }
                return a;
            }
            case "digitar": {
                if (!a.has("texto")) throw new Exception("\"digitar\" precisa de \"texto\"");
                if (a.has("id")) {
                    int id = a.getInt("id");
                    if (id < 0 || id >= tela.itens.size()) throw new Exception("o número " + id + " não existe");
                }
                return a;
            }
            case "abrir_app":
                if (a.optString("nome", "").isEmpty()) throw new Exception("\"abrir_app\" precisa de \"nome\"");
                return a;
            case "deslizar": case "voltar": case "inicio": case "enter": case "esperar": case "concluido":
                return a;
            default:
                throw new Exception("ação desconhecida: \"" + tipo + "\"");
        }
    }
}
