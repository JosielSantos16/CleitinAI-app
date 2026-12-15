package com.cleitin.ai;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * "Abra o Acrobat o livro de gramática no capítulo de conjunções":
 *  1) acha o PDF no celular pelo nome;
 *  2) acha a página do capítulo pelo sumário do PDF (marcadores) ou, se não tiver, procurando o título no texto;
 *  3) abre no Acrobat e tenta ir para a página (pela tela do Acrobat, com a acessibilidade).
 */
final class Livros {
    private Livros() { }

    static final String ACROBAT = "com.adobe.reader";

    /** Resultado para mostrar/falar. */
    interface Aviso { void dizer(String texto); }

    static boolean temAcessoAosArquivos() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    static void pedirAcessoAosArquivos(Context ctx) {
        Intent i;
        if (Build.VERSION.SDK_INT >= 30) {
            i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + ctx.getPackageName()));
        } else {
            i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + ctx.getPackageName()));
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception ignorado) { }
    }

    /** Faz tudo (demora alguns segundos): chame fora da thread principal. */
    static void abrir(Context ctx, String livro, String capitulo, int paginaPedida, Aviso aviso) {
        File pdf = acharPdf(livro);
        if (pdf == null) {
            aviso.dizer("Não achei nenhum PDF com \"" + livro + "\" no nome. Ele está baixado no celular?");
            return;
        }
        int pagina = paginaPedida;
        if (pagina < 1 && capitulo != null && !capitulo.isEmpty()) {
            aviso.dizer("Achei \"" + pdf.getName() + "\". Procurando o capítulo de " + capitulo + "…");
            try {
                pagina = acharPagina(ctx, pdf, capitulo);
            } catch (Throwable e) {
                pagina = -1;
            }
        }
        if (!abrirNoLeitor(ctx, pdf)) {
            aviso.dizer("Achei o livro, mas não consegui abrir o Acrobat.");
            return;
        }
        if ((capitulo == null || capitulo.isEmpty()) && paginaPedida < 1) {
            aviso.dizer("Abri \"" + pdf.getName() + "\".");
            return;
        }
        if (capitulo == null || capitulo.isEmpty()) capitulo = "página " + paginaPedida;
        if (pagina < 1) {
            aviso.dizer("Abri o livro, mas não achei o capítulo de " + capitulo + " nele.");
            return;
        }
        boolean foi = irParaPaginaNoAcrobat(pagina);
        String onde = paginaPedida > 0 ? "a página " + pagina : "o capítulo de " + capitulo + " (página " + pagina + ")";
        aviso.dizer(foi ? "Pronto: " + onde + "."
                : "Abri o livro. Fica n" + onde + ". Toque no número da página no Acrobat e digite " + pagina
                + ". Toque no número da página no Acrobat e digite " + pagina + ".");
    }

    // ================================================================ 1) achar o arquivo
    private static final Set<String> VAZIAS = new HashSet<>(Arrays.asList(
            "o", "a", "os", "as", "de", "do", "da", "dos", "das", "livro", "pdf", "arquivo", "apostila", "e", "meu", "minha"));

    static List<String> palavras(String s) {
        List<String> l = new ArrayList<>();
        for (String w : Regras.normalizar(s).replaceAll("[^a-z0-9 ]", " ").split("\\s+")) {
            if (w.length() > 0 && !VAZIAS.contains(w)) l.add(raiz(w));
        }
        return l;
    }

    /** "conjunções" e "conjunção" viram a mesma raiz. */
    static String raiz(String w) {
        w = w.replaceAll("(coes|cao|coe)$", "c").replaceAll("(oes|aes|ao)$", "").replaceAll("s$", "");
        return w;
    }

    /** Quanto do nome pedido aparece no texto (0 a 1). */
    static double nota(List<String> pedidas, String texto) {
        if (pedidas.isEmpty()) return 0;
        List<String> t = palavras(texto);
        int ok = 0;
        for (String p : pedidas) {
            for (String w : t) {
                if (w.equals(p) || (p.length() >= 4 && w.startsWith(p)) || (w.length() >= 4 && p.startsWith(w))) { ok++; break; }
            }
        }
        return ok / (double) pedidas.size();
    }

    static File acharPdf(String livro) {
        List<File> pdfs = new ArrayList<>();
        juntarPdfs(Environment.getExternalStorageDirectory(), 0, pdfs);
        List<String> pedidas = palavras(livro);
        File melhor = null;
        double melhorNota = 0.49;
        for (File f : pdfs) {
            double n = nota(pedidas, f.getName().replaceAll("(?i)\\.pdf$", ""));
            if (n > melhorNota || (n == melhorNota && melhor != null && f.lastModified() > melhor.lastModified())) {
                melhor = f;
                melhorNota = n;
            }
        }
        return melhor;
    }

    private static void juntarPdfs(File pasta, int prof, List<File> pdfs) {
        if (pasta == null || prof > 7 || pdfs.size() > 3000) return;
        File[] itens = pasta.listFiles();
        if (itens == null) return;
        for (File f : itens) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (prof == 0 && n.equals("Android")) continue; // dados de apps
                juntarPdfs(f, prof + 1, pdfs);
            } else if (n.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                pdfs.add(f);
            }
        }
    }

    // ================================================================ 2) achar a página
    static int acharPagina(Context ctx, File pdf, String capitulo) throws Exception {
        PDFBoxResourceLoader.init(ctx.getApplicationContext());
        try (PDDocument doc = PDDocument.load(pdf)) {
            int p = pelosMarcadores(doc, capitulo);
            if (p > 0) return p;
            return peloTexto(doc, capitulo);
        }
    }

    /** O "sumário" interno do PDF (os marcadores): título do capítulo -> página. */
    static int pelosMarcadores(PDDocument doc, String capitulo) {
        PDDocumentOutline sumario = doc.getDocumentCatalog().getDocumentOutline();
        if (sumario == null) return -1;
        List<String> pedidas = palavras(capitulo);
        Integer numero = capitulo.trim().matches("\\d+") ? Integer.valueOf(capitulo.trim()) : null;
        double[] melhor = {0.49};
        PDOutlineItem[] achado = {null};
        procurar(sumario.children(), pedidas, numero, melhor, achado, 0);
        if (achado[0] == null) return -1;
        try {
            PDPage pg = achado[0].findDestinationPage(doc);
            if (pg == null) return -1;
            int i = doc.getPages().indexOf(pg);
            return i >= 0 ? i + 1 : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static void procurar(Iterable<PDOutlineItem> itens, List<String> pedidas, Integer numero, double[] melhor,
                                 PDOutlineItem[] achado, int prof) {
        if (itens == null || prof > 6) return;
        for (PDOutlineItem it : itens) {
            String t = it.getTitle() == null ? "" : it.getTitle();
            double n;
            if (numero != null) {
                String tn = Regras.normalizar(t);
                n = tn.matches("^(capitulo |cap\\.? |unidade )?0*" + numero + "\\b.*") ? 1.0 : 0;
            } else {
                n = nota(pedidas, t);
            }
            if (n > melhor[0]) { melhor[0] = n; achado[0] = it; } // o primeiro com a nota mais alta
            procurar(it.children(), pedidas, numero, melhor, achado, prof + 1);
        }
    }

    /** Sem marcadores: procura uma linha curta (um título) com o assunto, pulando as linhas do sumário ("..... 87"). */
    static int peloTexto(PDDocument doc, String capitulo) throws Exception {
        List<String> pedidas = palavras(capitulo);
        if (pedidas.isEmpty()) return -1;
        PDFTextStripper st = new PDFTextStripper();
        int total = Math.min(doc.getNumberOfPages(), 1500);
        for (int p = 1; p <= total; p++) {
            st.setStartPage(p);
            st.setEndPage(p);
            String texto = st.getText(doc);
            for (String linha : texto.split("\\r?\\n")) {
                String l = linha.trim();
                if (l.length() < 3 || l.length() > 70) continue;
                if (l.matches(".*(\\.{3,}|…|\\s{2,})\\s*\\d+\\s*$") || l.matches(".*\\s\\d{1,4}$")) continue; // sumário
                if (nota(pedidas, l) >= 0.99) return p;
            }
        }
        return -1;
    }

    // ================================================================ 3) abrir no Acrobat
    static boolean abrirNoLeitor(Context ctx, File pdf) {
        Uri uri = ArquivoProvider.uri(ctx, pdf);
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/pdf")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ctx.getPackageManager().getPackageInfo(ACROBAT, 0);
            i.setPackage(ACROBAT);
        } catch (Exception semAcrobat) { /* abre no leitor de PDF que tiver */ }
        try {
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * No Acrobat, o número da página ("12 / 300") aparece quando a página se mexe; tocando nele abre
     * "Ir para a página". Faz isso pela acessibilidade. Se a tela do Acrobat mudar, pode não achar.
     */
    static boolean irParaPaginaNoAcrobat(int pagina) {
        CleitinService s = CleitinService.get();
        if (s == null) return false;
        SystemClock.sleep(3500); // o Acrobat abrir o arquivo
        for (int tentativa = 0; tentativa < 4; tentativa++) {
            s.rolar("baixo"); // mexer a página faz o número aparecer
            SystemClock.sleep(500);
            AccessibilityNodeInfo indicador = s.acharNo(t -> t.matches("^\\d+\\s*(/|de|of)\\s*\\d+$")
                    || t.contains("ir para a pagina") || t.contains("go to page") || t.contains("numero da pagina"));
            if (indicador == null) { SystemClock.sleep(600); continue; }
            s.clicar(indicador);
            SystemClock.sleep(900);
            AccessibilityNodeInfo campo = s.campoDeTexto();
            if (campo == null) continue;
            android.os.Bundle b = new android.os.Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, String.valueOf(pagina));
            campo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            SystemClock.sleep(300);
            AccessibilityNodeInfo ok = s.acharNo(t -> t.equals("ok") || t.equals("ir") || t.equals("go") || t.equals("concluido"));
            if (ok != null) s.clicar(ok); else s.enviarTeclado();
            return true;
        }
        return false;
    }
}
