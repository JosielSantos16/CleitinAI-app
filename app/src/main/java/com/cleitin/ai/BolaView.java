package com.cleitin.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * A bolinha desenhada com a logo do Cleitin (o "C" dourado com o ponto de voz e as ondas).
 * Muda conforme o que ele está fazendo:
 *  PRONTO   - logo parada, com um brilho suave;
 *  OUVINDO  - anel vermelho pulsando e ondas de som animadas;
 *  PENSANDO - arco dourado girando em volta;
 *  AGENTE   - arco girando e um quadradinho de "parar" no meio.
 */
public class BolaView extends View {

    public static final int PRONTO = 0, OUVINDO = 1, PENSANDO = 2, AGENTE = 3;

    private int estado = PRONTO;
    private final Paint disco = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint traco = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ponto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint anel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public BolaView(Context c) {
        super(c);
        disco.setColor(Color.parseColor("#241D4A"));
        traco.setStyle(Paint.Style.STROKE);
        traco.setStrokeCap(Paint.Cap.ROUND);
        ponto.setColor(Tema.CREME);
        anel.setStyle(Paint.Style.STROKE);
        anel.setStrokeCap(Paint.Cap.ROUND);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void estado(int e) {
        estado = e;
        invalidate();
    }

    public int estado() { return estado; }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float s = Math.min(w, h) / 108f; // mesmas medidas da logo (108 x 108)
        c.save();
        c.translate((w - 108 * s) / 2f, (h - 108 * s) / 2f);
        c.scale(s, s);
        long t = SystemClock.uptimeMillis();

        // fundo: borda clara + disco roxo
        disco.setColor(Color.parseColor("#3A3070"));
        c.drawCircle(54, 54, 52, disco);
        disco.setColor(Color.parseColor("#241D4A"));
        c.drawCircle(54, 54, 49, disco);

        // o "C" dourado
        traco.setColor(Tema.DOURADO);
        traco.setStrokeWidth(10);
        r.set(54 - 29, 54 - 29, 54 + 29, 54 + 29);
        c.drawArc(r, 40, 280, false, traco); // abertura do C para a direita

        if (estado == AGENTE) {
            ponto.setColor(Tema.CREME);
            c.drawRoundRect(new RectF(47, 47, 61, 61), 3, 3, ponto);
        } else {
            // ponto de voz
            ponto.setColor(Tema.CREME);
            c.drawCircle(54, 54, 6.5f, ponto);
            // ondas de som (animadas enquanto ouve)
            float fase = estado == OUVINDO ? (t % 900) / 900f : 0f;
            traco.setStrokeWidth(3.6f);
            for (int i = 0; i < 2; i++) {
                float raio = 10 + i * 8;
                int alfa = estado == OUVINDO
                        ? (int) (255 * (0.35f + 0.65f * Math.abs(Math.sin(Math.PI * (fase + i * 0.35f)))))
                        : (i == 0 ? 255 : 170);
                traco.setColor(Tema.CREME);
                traco.setAlpha(alfa);
                r.set(54 - raio, 54 - raio, 54 + raio, 54 + raio);
                c.drawArc(r, -40, 80, false, traco);
            }
            traco.setAlpha(255);
        }

        // anel de estado em volta
        if (estado == OUVINDO) {
            float p = (t % 1200) / 1200f;
            anel.setColor(Tema.VERMELHO);
            anel.setStrokeWidth(4);
            anel.setAlpha((int) (255 * (1 - p)));
            c.drawCircle(54, 54, 50 + 3 * p, anel);
            anel.setAlpha(255);
            c.drawCircle(54, 54, 50, anel);
        } else if (estado == PENSANDO || estado == AGENTE) {
            float giro = (t % 1100) / 1100f * 360f;
            anel.setColor(estado == AGENTE ? Tema.CREME : Tema.DOURADO);
            anel.setStrokeWidth(4.5f);
            r.set(4, 4, 104, 104);
            c.drawArc(r, giro, 100, false, anel);
            c.drawArc(r, giro + 180, 100, false, anel);
        }
        c.restore();
        if (estado != PRONTO) postInvalidateOnAnimation();
    }
}
