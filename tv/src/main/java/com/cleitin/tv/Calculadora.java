package com.cleitin.tv;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contas, idade, datas e horas sem IA (na hora, sem internet):
 *   "quanto é 17 vezes 23", "calcula 20% de 350", "raiz quadrada de 144", "2 elevado a 10",
 *   "qual minha idade se nasci em 2002", "nasci em 15 de março de 2002, quantos anos eu tenho",
 *   "quantos dias faltam pro natal", "que dia é hoje", "que horas são", "que dia da semana foi 7 de setembro de 2022".
 * O texto já chega normalizado (minúsculo, sem acento).
 */
final class Calculadora {
    private Calculadora() { }

    private static final Locale BR = new Locale("pt", "BR");
    /** Data "de hoje" (trocável nos testes). */
    static LocalDate hoje() { return hojeTeste != null ? hojeTeste : LocalDate.now(); }
    static LocalDate hojeTeste = null;

    static String responder(String t) {
        t = t.replaceAll("\\?+$", "").trim();
        t = t.replaceFirst("^(abre|abra|abrir) (a )?calculadora (e|pra|para) ", "")
             .replaceFirst("\\s*(na|pela|usando a) calculadora\\s*", " ").trim();
        String r;
        if ((r = idade(t)) != null) return r;
        if ((r = datas(t)) != null) return r;
        return conta(t);
    }

    // ================================================================ idade
    private static final String MES = "(janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)";
    private static final Pattern NASCI = Pattern.compile("(nasci|nascido|nascida|nasceu|nascimento|nasceram|nascemos)"
            + "( (em|no ano de|no dia|dia|no))? (?<data>(\\d{1,2}( de |/)(" + MES + "|\\d{1,2})( de |/)\\d{4})|\\d{4})");

    static String idade(String t) {
        if (!t.matches(".*\\b(idade|anos|aniversario)\\b.*") || !t.matches(".*\\bnasc.*")) return null;
        Matcher m = NASCI.matcher(t);
        if (!m.find()) return null;
        LocalDate hoje = hoje();
        String d = m.group("data");
        boolean terceira = t.matches(".*\\b(ele|ela|quem|pessoa|alguem|meu|minha|seu|sua)\\b.*nasc.*") && !t.matches(".*\\b(eu|minha idade|tenho)\\b.*");
        if (d.matches("\\d{4}")) {
            int ano = Integer.parseInt(d);
            if (ano > hoje.getYear()) return "Esse ano ainda não chegou.";
            int anos = hoje.getYear() - ano;
            String quem = terceira ? "Quem nasceu em " + ano + " tem " : "Você tem ";
            return quem + anos + " anos, ou " + (anos - 1) + " se ainda não fez aniversário este ano.";
        }
        LocalDate nasc = data(d);
        if (nasc == null) return null;
        if (nasc.isAfter(hoje)) return "Essa data ainda não chegou.";
        Period p = Period.between(nasc, hoje);
        LocalDate prox = nasc.withYear(hoje.getYear());
        if (prox.isBefore(hoje)) prox = prox.plusYears(1);
        long faltam = ChronoUnit.DAYS.between(hoje, prox);
        String quem = terceira ? "Tem " : "Você tem ";
        return quem + p.getYears() + " anos" + (p.getMonths() > 0 ? " e " + p.getMonths() + (p.getMonths() == 1 ? " mês" : " meses") : "")
                + (faltam == 0 ? ". Hoje é aniversário! 🎉" : ". Faltam " + faltam + (faltam == 1 ? " dia" : " dias") + " para o próximo aniversário.");
    }

    private static final Map<String, Integer> MESES = new HashMap<>();
    static {
        String[] n = {"janeiro", "fevereiro", "marco", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro",
                "novembro", "dezembro"};
        for (int i = 0; i < n.length; i++) MESES.put(n[i], i + 1);
    }

    /** "15 de marco de 2002", "15/03/2002", "15 de marco" (ano atual). */
    static LocalDate data(String s) {
        Matcher m = Pattern.compile("(\\d{1,2})(?: de |/)(" + MES + "|\\d{1,2})(?:(?: de |/)(\\d{4}))?").matcher(s);
        if (!m.find()) return null;
        try {
            int dia = Integer.parseInt(m.group(1));
            String ms = m.group(2);
            int mes = ms.matches("\\d+") ? Integer.parseInt(ms) : MESES.get(ms);
            int ano = m.group(4) != null ? Integer.parseInt(m.group(4)) : hoje().getYear();
            return LocalDate.of(ano, mes, dia);
        } catch (Exception e) {
            return null;
        }
    }

    // ================================================================ datas e horas
    static String datas(String t) {
        LocalDate hoje = hoje();
        if (t.matches("^(que|qual a|qual e a|me diz a|me fala a)? ?(horas? (sao|e|tem))( agora)?$|^que horas sao( agora)?$|^(hora|horas)( agora)?$")) {
            LocalTime h = LocalTime.now();
            return String.format(BR, "Agora são %d:%02d.", h.getHour(), h.getMinute());
        }
        if (t.matches("^(que dia (e|eh) hoje|qual (e )?a data( de hoje)?|que data (e|eh) hoje|hoje e que dia|data de hoje|dia de hoje)$")) {
            return "Hoje é " + extenso(hoje) + ".";
        }
        Matcher m = Pattern.compile("^quantos dias (faltam|falta|tem) (para|pra|pro|ate|ate o|ate a) (o |a )?(?<q>.+)$").matcher(t);
        if (m.matches()) {
            LocalDate alvo = dataNomeada(m.group("q").trim());
            if (alvo == null) return null;
            if (alvo.isBefore(hoje)) alvo = alvo.plusYears(1);
            long d = ChronoUnit.DAYS.between(hoje, alvo);
            return d == 0 ? "É hoje!" : "Faltam " + d + (d == 1 ? " dia" : " dias") + " (" + extenso(alvo) + ").";
        }
        m = Pattern.compile("^quantos anos (faz|fazem|tem|se passaram|passaram) (desde )?(de |o ano de |que )?(?<a>\\d{4})$").matcher(t);
        if (m.matches()) {
            int a = Integer.parseInt(m.group("a"));
            return "Faz " + (hoje.getYear() - a) + " anos desde " + a + ".";
        }
        m = Pattern.compile("^(que|qual) dia da semana (e|foi|vai ser|cai|caiu|sera) (o dia )?(?<d>.+)$").matcher(t);
        if (m.matches()) {
            LocalDate d = dataNomeada(m.group("d").trim());
            if (d == null) return null;
            return extenso(d) + " é " + nomeDia(d.getDayOfWeek()) + ".";
        }
        return null;
    }

    static LocalDate dataNomeada(String q) {
        LocalDate hoje = hoje();
        q = q.replaceFirst("^(o |a |dia )", "");
        switch (q) {
            case "natal": return LocalDate.of(hoje.getYear(), 12, 25);
            case "ano novo": case "reveillon": case "virada": return LocalDate.of(hoje.getYear() + 1, 1, 1);
            case "fim do ano": return LocalDate.of(hoje.getYear(), 12, 31);
            case "amanha": return hoje.plusDays(1);
            default: return data(q);
        }
    }

    static String extenso(LocalDate d) {
        return nomeDia(d.getDayOfWeek()) + ", " + d.getDayOfMonth() + " de "
                + d.getMonth().getDisplayName(TextStyle.FULL, BR) + " de " + d.getYear();
    }

    private static String nomeDia(DayOfWeek d) {
        return d.getDisplayName(TextStyle.FULL, BR);
    }

    // ================================================================ contas
    private static final Pattern PEDIDO_CONTA = Pattern.compile("^(calcula|calcule|calcular|quanto (e|eh|da|fica|vale|seria)|"
            + "faz a conta( de)?|faca a conta( de)?|resolve|resolva|qual (e )?o resultado de|me diz quanto (e|da)|"
            + "conta|soma|somar)( pra mim)?:? (?<e>.+)$");

    static String conta(String t) {
        Matcher m = PEDIDO_CONTA.matcher(t);
        String e;
        if (m.matches()) e = m.group("e");
        else if (t.matches("^[\\d\\s,.+\\-*/x^()%]+$") && t.matches(".*\\d.*[+\\-*/x^%].*")) e = t; // "17 x 23"
        else if (t.matches(".*\\d.*") && t.matches(".*\\b(mais|menos|vezes|dividido|elevado|por cento|ao quadrado|ao cubo|raiz)\\b.*")
                && t.matches("^[\\d\\s,.a-z%]+$") && !t.matches(".*\\b(toca|abre|liga|manda|volume|brilho)\\b.*")) e = t;
        else return null;
        String expr = traduzir(e);
        if (expr == null) return null;
        try {
            double v = new Leitor(expr).tudo();
            if (Double.isNaN(v) || Double.isInfinite(v)) return "Essa conta não tem resultado (divisão por zero?).";
            return "Dá " + formatar(v) + ".";
        } catch (Exception ex) {
            return null;
        }
    }

    /** "17 vezes 23" -> "17*23"; "20 por cento de 350" -> "(20/100)*350"; números por extenso viram dígitos. */
    static String traduzir(String e) {
        String s = " " + e.trim() + " ";
        s = numerosPorExtenso(s);
        s = s.replaceAll("(\\d),(\\d)", "$1.$2");             // 3,5 -> 3.5
        s = s.replaceAll("(\\d)\\.(\\d{3})(?!\\d)", "$1$2");    // 1.500 -> 1500 (milhar)
        s = s.replaceAll("(\\d+(?:\\.\\d+)?) ?(%|por cento) (de|do|da|sobre) ", "($1/100)*");
        s = s.replaceAll("(\\d+(?:\\.\\d+)?) ?(%|por cento)", "($1/100)");
        s = s.replaceAll("\\braiz (quadrada )?(de )?", " r ");
        s = s.replaceAll("\\bao quadrado\\b", "^2").replaceAll("\\bao cubo\\b", "^3");
        s = s.replaceAll("\\belevado (a|ao|na|na potencia) ", "^");
        s = s.replaceAll("\\b(mais|somado com|somado a|com)\\b", "+");
        s = s.replaceAll("\\b(menos|tirando|subtraido de)\\b", "-");
        s = s.replaceAll("\\b(vezes|multiplicado por|x)\\b", "*");
        s = s.replaceAll("\\b(dividido por|divido por|dividido|sobre|por)\\b", "/");
        s = s.replaceAll("\\b(abre parenteses|abre parentese)\\b", "(").replaceAll("\\b(fecha parenteses|fecha parentese)\\b", ")");
        s = s.replaceAll("\\b(a|o|de|do|da|igual|resultado)\\b", " ");
        s = s.replaceAll("\\s+", "");
        if (!s.matches("[\\d.+\\-*/^()r]+") || !s.matches(".*\\d.*")) return null;
        return s;
    }

    private static final Map<String, Integer> NUM = new HashMap<>();
    static {
        String[] u = {"zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze",
                "treze", "quatorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove"};
        for (int i = 0; i < u.length; i++) NUM.put(u[i], i);
        NUM.put("uma", 1); NUM.put("duas", 2); NUM.put("catorze", 14);
        String[] d = {"vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa"};
        for (int i = 0; i < d.length; i++) NUM.put(d[i], (i + 2) * 10);
        String[] c = {"cento", "duzentos", "trezentos", "quatrocentos", "quinhentos", "seiscentos", "setecentos", "oitocentos",
                "novecentos"};
        for (int i = 0; i < c.length; i++) NUM.put(c[i], (i + 1) * 100);
        NUM.put("cem", 100); NUM.put("duzentas", 200); NUM.put("trezentas", 300);
    }

    /** "dezessete" -> "17", "mil e quinhentos" -> "1500", "dois mil e dois" -> "2002". */
    static String numerosPorExtenso(String s) {
        StringBuilder out = new StringBuilder();
        String[] w = s.trim().split("\\s+");
        int i = 0;
        while (i < w.length) {
            if (NUM.containsKey(w[i]) || (w[i].equals("mil") )) {
                long total = 0, grupo = 0;
                boolean usou = false;
                int j = i;
                while (j < w.length) {
                    String x = w[j];
                    if (NUM.containsKey(x)) { grupo += NUM.get(x); usou = true; j++; }
                    else if (x.equals("mil")) { total += (grupo == 0 ? 1 : grupo) * 1000; grupo = 0; usou = true; j++; }
                    else if ((x.equals("milhao") || x.equals("milhoes"))) { total += (grupo == 0 ? 1 : grupo) * 1_000_000L; grupo = 0; usou = true; j++; }
                    else if (x.equals("e") && j + 1 < w.length && (NUM.containsKey(w[j + 1]) || w[j + 1].equals("mil")) && usou) j++;
                    else break;
                }
                out.append(total + grupo).append(' ');
                i = j;
            } else {
                out.append(w[i]).append(' ');
                i++;
            }
        }
        return " " + out.toString().trim() + " ";
    }

    static String formatar(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) {
            return String.format(BR, "%,d", (long) Math.rint(v));
        }
        String s = String.format(BR, "%,.4f", v);
        return s.replaceAll("0+$", "").replaceAll(",$", "");
    }

    /** Lê a conta: + - * / ^ ( ) e "r" (raiz quadrada). */
    private static final class Leitor {
        private final String s;
        private int i = 0;
        Leitor(String s) { this.s = s; }

        double tudo() {
            double v = soma();
            if (i != s.length()) throw new IllegalArgumentException("sobrou: " + s.substring(i));
            return v;
        }

        private double soma() {
            double v = produto();
            while (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
                char op = s.charAt(i++);
                double b = produto();
                v = op == '+' ? v + b : v - b;
            }
            return v;
        }

        private double produto() {
            double v = potencia();
            while (i < s.length() && (s.charAt(i) == '*' || s.charAt(i) == '/')) {
                char op = s.charAt(i++);
                double b = potencia();
                v = op == '*' ? v * b : v / b;
            }
            return v;
        }

        private double potencia() {
            double b = unario();
            if (i < s.length() && s.charAt(i) == '^') {
                i++;
                return Math.pow(b, potencia());
            }
            return b;
        }

        private double unario() {
            if (i < s.length() && s.charAt(i) == '-') { i++; return -unario(); }
            if (i < s.length() && s.charAt(i) == '+') { i++; return unario(); }
            if (i < s.length() && s.charAt(i) == 'r') { i++; return Math.sqrt(unario()); }
            return atomo();
        }

        private double atomo() {
            if (i < s.length() && s.charAt(i) == '(') {
                i++;
                double v = soma();
                if (i < s.length() && s.charAt(i) == ')') i++;
                return v;
            }
            int ini = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            if (ini == i) throw new IllegalArgumentException("esperava número");
            return Double.parseDouble(s.substring(ini, i));
        }
    }
}
