package com.cleitin.ai;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Notas e ideias ditadas, guardadas só no celular. Funciona de qualquer app, sem abrir nada. */
public class Notas {
    public static final String NOTA = "nota";
    public static final String IDEIA = "ideia";

    public static class Item {
        public String tipo;
        public String texto;
        public long quando;

        public String dataCurta() {
            return new SimpleDateFormat("dd/MM HH:mm", new Locale("pt", "BR")).format(new Date(quando));
        }
    }

    private final SharedPreferences prefs;

    public Notas(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences("cleitin_notas", Context.MODE_PRIVATE);
    }

    public synchronized List<Item> todas() {
        List<Item> lista = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("itens", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.tipo = o.optString("tipo", NOTA);
                it.texto = o.optString("texto", "");
                it.quando = o.optLong("quando", 0);
                lista.add(it);
            }
        } catch (Exception ignorado) { }
        return lista;
    }

    public List<Item> doTipo(String tipo) {
        List<Item> r = new ArrayList<>();
        for (Item it : todas()) if (it.tipo.equals(tipo)) r.add(it);
        return r;
    }

    public synchronized void adicionar(String tipo, String texto) {
        List<Item> lista = todas();
        Item it = new Item();
        it.tipo = tipo;
        it.texto = texto.trim();
        it.quando = System.currentTimeMillis();
        lista.add(it);
        salvar(lista);
    }

    /** Apaga a última do tipo; devolve o texto apagado ou null. */
    public synchronized String apagarUltima(String tipo) {
        List<Item> lista = todas();
        for (int i = lista.size() - 1; i >= 0; i--) {
            if (tipo == null || lista.get(i).tipo.equals(tipo)) {
                String t = lista.remove(i).texto;
                salvar(lista);
                return t;
            }
        }
        return null;
    }

    public synchronized void apagar(int indice) {
        List<Item> lista = todas();
        if (indice >= 0 && indice < lista.size()) {
            lista.remove(indice);
            salvar(lista);
        }
    }

    /** Texto para compartilhar (WhatsApp, e-mail, outro app de notas...). */
    public String comoTexto() {
        StringBuilder sb = new StringBuilder();
        for (Item it : todas()) {
            sb.append(it.tipo.equals(IDEIA) ? "💡 " : "📝 ").append(it.texto)
              .append("  (").append(it.dataCurta()).append(")\n");
        }
        return sb.toString();
    }

    private void salvar(List<Item> lista) {
        JSONArray arr = new JSONArray();
        try {
            for (Item it : lista) {
                arr.put(new JSONObject().put("tipo", it.tipo).put("texto", it.texto).put("quando", it.quando));
            }
        } catch (Exception ignorado) { }
        prefs.edit().putString("itens", arr.toString()).apply();
    }
}
