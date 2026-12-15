package com.cleitin.ai;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cria e consulta eventos no calendário do celular, sem abrir o app de agenda. */
public class Agenda {

    /** Evento interpretado de uma frase. */
    public static class Evento {
        public String titulo;
        public Calendar inicio;
        public boolean diaTodo;
    }

    // ================================================================ interpretação (Java puro, testável)
    private static final String[] DIAS = {"domingo", "segunda", "terca", "quarta", "quinta", "sexta", "sabado"};
    private static final String[] MESES = {"janeiro", "fevereiro", "marco", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"};

    private static final Pattern HORA_COM_PREP = Pattern.compile(
            "\\b(as|a|ao|pras|pra|para as|para a|ate as) (?<h>\\d{1,2}(:\\d{2}|h\\d{2}|h)?|meio[ -]?dia|meia[ -]?noite)"
            + "( ?(horas|hora|hrs))?( (da|de) (manha|tarde|noite|madrugada))?\\b");
    private static final Pattern HORA_SOLTA = Pattern.compile(
            "\\b(?<h>\\d{1,2}(:\\d{2}|h\\d{2}|h))( (da|de) (manha|tarde|noite|madrugada))?\\b");
    private static final Pattern DEPOIS_AMANHA = Pattern.compile("\\b(depois de amanha)\\b");
    private static final Pattern AMANHA = Pattern.compile("\\b(amanha)\\b");
    private static final Pattern HOJE = Pattern.compile("\\b(hoje)\\b");
    private static final Pattern SEMANA = Pattern.compile(
            "\\b((na |no |nesta |neste |nessa |nesse |proxima |proximo |na proxima |no proximo )?"
            + "(domingo|segunda|terca|quarta|quinta|sexta|sabado)(-feira| feira)?)\\b");
    private static final Pattern DIA_MES = Pattern.compile(
            "\\b((no )?dia (?<d>\\d{1,2})( de (?<m>janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|"
            + "outubro|novembro|dezembro))?( de (?<a>\\d{4}))?)\\b");
    private static final Pattern BARRA = Pattern.compile("\\b((no |dia )?(?<d>\\d{1,2})/(?<m>\\d{1,2})(/(?<a>\\d{2,4}))?)\\b");

    /**
     * Interpreta "reuniao sexta as 15h", "dentista amanha as 9", "aniversario da mae dia 20".
     * `texto` já vem normalizado (minúsculo, sem acento). Devolve null se não achar data nem hora.
     */
    public static Evento interpretar(String texto, Calendar agora) {
        return interpretar(texto, texto, agora);
    }

    /** Igual, mas o título sai do texto `original` (com acentos), que tem o mesmo tamanho de `texto`. */
    public static Evento interpretar(String texto, String original, Calendar agora) {
        String resto = " " + texto + " ";
        char[] titulo = (" " + (original.length() == texto.length() ? original : texto) + " ").toCharArray();
        int[] hm = null;

        Matcher m = HORA_COM_PREP.matcher(resto);
        if (!m.find()) {
            m = HORA_SOLTA.matcher(resto);
            if (!m.find()) m = null;
        }
        if (m != null) {
            String h = m.group("h");
            String periodo = null;
            Matcher mp = Pattern.compile("(da|de) (manha|tarde|noite|madrugada)").matcher(m.group());
            if (mp.find()) periodo = mp.group();
            hm = Regras.hora(periodo == null ? h : h + " " + periodo);
            if (hm != null) resto = apagar(resto, titulo, m.start(), m.end());
        }

        Calendar dia = null;
        Matcher d;
        if ((d = DEPOIS_AMANHA.matcher(resto)).find()) {
            dia = soDia(agora); dia.add(Calendar.DAY_OF_MONTH, 2);
            resto = apagar(resto, titulo, d.start(), d.end());
        } else if ((d = AMANHA.matcher(resto)).find()) {
            dia = soDia(agora); dia.add(Calendar.DAY_OF_MONTH, 1);
            resto = apagar(resto, titulo, d.start(), d.end());
        } else if ((d = HOJE.matcher(resto)).find()) {
            dia = soDia(agora);
            resto = apagar(resto, titulo, d.start(), d.end());
        } else if ((d = BARRA.matcher(resto)).find()) {
            int dd = Integer.parseInt(d.group("d")), mm = Integer.parseInt(d.group("m")) - 1;
            dia = soDia(agora);
            int ano = d.group("a") != null ? ano(d.group("a")) : agora.get(Calendar.YEAR);
            dia.set(ano, mm, dd);
            if (d.group("a") == null && dia.before(soDia(agora))) dia.add(Calendar.YEAR, 1);
            resto = apagar(resto, titulo, d.start(), d.end());
        } else if ((d = DIA_MES.matcher(resto)).find()) {
            int dd = Integer.parseInt(d.group("d"));
            dia = soDia(agora);
            if (d.group("m") != null) {
                int mm = indice(MESES, d.group("m"));
                int ano = d.group("a") != null ? Integer.parseInt(d.group("a")) : agora.get(Calendar.YEAR);
                dia.set(ano, mm, dd);
                if (d.group("a") == null && dia.before(soDia(agora))) dia.add(Calendar.YEAR, 1);
            } else {
                dia.set(Calendar.DAY_OF_MONTH, dd);
                if (dia.before(soDia(agora))) dia.add(Calendar.MONTH, 1);
            }
            resto = apagar(resto, titulo, d.start(), d.end());
        } else if ((d = SEMANA.matcher(resto)).find()) {
            int alvo = indice(DIAS, d.group(3)) + 1; // Calendar.SUNDAY = 1
            dia = soDia(agora);
            int hojeDia = agora.get(Calendar.DAY_OF_WEEK);
            int soma = (alvo - hojeDia + 7) % 7;
            boolean hojeJaPassou = soma == 0 && hm != null
                    && (hm[0] * 60 + hm[1]) <= agora.get(Calendar.HOUR_OF_DAY) * 60 + agora.get(Calendar.MINUTE);
            if (soma == 0 && (hm == null || hojeJaPassou)) soma = 7;
            if (d.group(2) != null && d.group(2).contains("proxim") && soma == 0) soma = 7;
            dia.add(Calendar.DAY_OF_MONTH, soma);
            resto = apagar(resto, titulo, d.start(), d.end());
        }

        if (dia == null && hm == null) return null;
        if (dia == null) { // só a hora: hoje, ou amanhã se já passou
            dia = soDia(agora);
            if (hm[0] * 60 + hm[1] <= agora.get(Calendar.HOUR_OF_DAY) * 60 + agora.get(Calendar.MINUTE)) {
                dia.add(Calendar.DAY_OF_MONTH, 1);
            }
        }

        Evento e = new Evento();
        e.inicio = dia;
        e.diaTodo = hm == null;
        if (hm != null) {
            e.inicio.set(Calendar.HOUR_OF_DAY, hm[0]);
            e.inicio.set(Calendar.MINUTE, hm[1]);
        }
        e.titulo = limparTitulo(new String(titulo));
        return e;
    }

    static String limparTitulo(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        t = t.replaceAll("(?i)^((um|uma|o|a|evento|compromisso|de|para|pra|que) )+", "");
        t = t.replaceAll("(?i)( (de|da|do|no|na|em|para|pra|as|às|a|à|e|que|dia))+$", "").trim();
        if (t.isEmpty()) return "Compromisso";
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** Troca o trecho por espaços (no texto de trabalho e no título), mantendo as posições. */
    private static String apagar(String s, char[] titulo, int ini, int fim) {
        StringBuilder sb = new StringBuilder(s);
        for (int i = ini; i < fim; i++) {
            sb.setCharAt(i, ' ');
            if (i < titulo.length) titulo[i] = ' ';
        }
        return sb.toString();
    }

    private static Calendar soDia(Calendar agora) {
        Calendar c = (Calendar) agora.clone();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static int ano(String a) {
        int v = Integer.parseInt(a);
        return v < 100 ? 2000 + v : v;
    }

    private static int indice(String[] lista, String valor) {
        for (int i = 0; i < lista.length; i++) if (lista[i].equals(valor)) return i;
        return 0;
    }

    /** "sexta, 19/12 às 15:00" ou "sexta, 19/12 (dia todo)" */
    public static String descrever(Evento e) {
        String[] nomes = {"domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"};
        String s = nomes[e.inicio.get(Calendar.DAY_OF_WEEK) - 1] + ", "
                + String.format(Locale.ROOT, "%02d/%02d", e.inicio.get(Calendar.DAY_OF_MONTH), e.inicio.get(Calendar.MONTH) + 1);
        if (e.diaTodo) return s + " (dia todo)";
        return s + String.format(Locale.ROOT, " às %02d:%02d", e.inicio.get(Calendar.HOUR_OF_DAY), e.inicio.get(Calendar.MINUTE));
    }

    // ================================================================ calendário do Android
    private final Context ctx;

    public Agenda(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    private long calendarioPrincipal() {
        ContentResolver cr = ctx.getContentResolver();
        String[] proj = {CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.ACCOUNT_TYPE};
        String sel = CalendarContract.Calendars.VISIBLE + "=1 AND "
                + CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + ">=" + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR;
        long escolhido = -1;
        int pontos = -1;
        try (Cursor c = cr.query(CalendarContract.Calendars.CONTENT_URI, proj, sel, null, null)) {
            if (c == null) return -1;
            while (c.moveToNext()) {
                int p = 0;
                if (c.getInt(1) == 1) p += 2;
                if ("com.google".equals(c.getString(2))) p += 1;
                if (p > pontos) { pontos = p; escolhido = c.getLong(0); }
            }
        }
        return escolhido;
    }

    /** Cria o evento; devolve true se deu certo. */
    public boolean criar(Evento e) {
        long cal = calendarioPrincipal();
        if (cal < 0) return false;
        ContentValues v = new ContentValues();
        v.put(CalendarContract.Events.CALENDAR_ID, cal);
        v.put(CalendarContract.Events.TITLE, e.titulo);
        v.put(CalendarContract.Events.DESCRIPTION, "Criado pelo CleitinAI");
        if (e.diaTodo) {
            Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            utc.clear();
            utc.set(e.inicio.get(Calendar.YEAR), e.inicio.get(Calendar.MONTH), e.inicio.get(Calendar.DAY_OF_MONTH));
            v.put(CalendarContract.Events.DTSTART, utc.getTimeInMillis());
            v.put(CalendarContract.Events.DTEND, utc.getTimeInMillis() + 24L * 3600 * 1000);
            v.put(CalendarContract.Events.ALL_DAY, 1);
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
        } else {
            long ini = e.inicio.getTimeInMillis();
            v.put(CalendarContract.Events.DTSTART, ini);
            v.put(CalendarContract.Events.DTEND, ini + 3600L * 1000);
            v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
        }
        Uri uri = ctx.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
        if (uri == null) return false;
        if (!e.diaTodo) {
            ContentValues lembrete = new ContentValues();
            lembrete.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(uri));
            lembrete.put(CalendarContract.Reminders.MINUTES, 30);
            lembrete.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
            try { ctx.getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, lembrete); } catch (Exception ignorado) { }
        }
        return true;
    }

    /** Eventos entre `de` (inclusive) e `ate`, já formatados: "15:00 Reunião", "dia todo: Aniversário". */
    public List<String> listar(Calendar de, Calendar ate) {
        List<String> r = new ArrayList<>();
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, de.getTimeInMillis());
        ContentUris.appendId(b, ate.getTimeInMillis());
        String[] proj = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY};
        try (Cursor c = ctx.getContentResolver().query(b.build(), proj, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            if (c == null) return r;
            while (c.moveToNext()) {
                String titulo = c.getString(0) == null ? "(sem título)" : c.getString(0);
                if (c.getInt(2) == 1) {
                    r.add("dia todo: " + titulo);
                } else {
                    Calendar h = Calendar.getInstance();
                    h.setTimeInMillis(c.getLong(1));
                    r.add(String.format(Locale.ROOT, "%02d:%02d ", h.get(Calendar.HOUR_OF_DAY), h.get(Calendar.MINUTE)) + titulo);
                }
            }
        }
        return r;
    }
}
