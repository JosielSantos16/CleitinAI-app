package com.cleitin.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * Coloca a chave do Claude pelo cabo/rede ADB, sem digitar com o controle. Só o ADB consegue usar (permissão DUMP):
 *   adb shell am broadcast -n com.cleitin.tv/.TvChave -a com.cleitin.tv.CHAVE --es chave "sk-ant-..."
 */
public class TvChave extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String chave = i.getStringExtra("chave");
        if (chave == null || !chave.trim().startsWith("sk-ant-")) {
            Toast.makeText(c, "Cleitin TV: chave inválida.", Toast.LENGTH_LONG).show();
            return;
        }
        TvIA.salvar(c, chave, i.getStringExtra("modelo"));
        Toast.makeText(c, "Cleitin TV: chave do Claude salva ✓", Toast.LENGTH_LONG).show();
    }
}
