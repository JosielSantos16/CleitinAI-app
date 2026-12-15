package com.cleitin.ai;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Entrega um PDF do celular para o Acrobat abrir (só leitura, só para quem recebeu a permissão no Intent).
 * Faz o papel do FileProvider sem precisar de bibliotecas extras.
 */
public class ArquivoProvider extends ContentProvider {

    static Uri uri(Context ctx, File f) {
        return new Uri.Builder().scheme("content").authority(ctx.getPackageName() + ".arquivos")
                .appendPath("f").appendPath(f.getAbsolutePath().substring(1)).build();
    }

    private static File arquivo(Uri uri) throws FileNotFoundException {
        String caminho = uri.getPath();
        if (caminho == null || !caminho.startsWith("/f/")) throw new FileNotFoundException();
        File f = new File(caminho.substring(2));
        if (!f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") || !f.isFile()) throw new FileNotFoundException();
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(arquivo(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) { return "application/pdf"; }

    @Override
    public Cursor query(Uri uri, String[] colunas, String sel, String[] args, String ordem) {
        try {
            File f = arquivo(uri);
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
