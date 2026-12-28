package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A small bar chart: a value and a short label for each bar. */
class VektorChart extends View {

    private final int[] values;
    private final String[] labels;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    VektorChart(Context context, int[] values, String[] labels) {
        super(context);
        this.values = values;
        this.labels = labels;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (values.length == 0) {
            return;
        }
        int max = 1;
        for (int v : values) {
            max = Math.max(max, v);
        }
        float slot = getWidth() / (float) values.length;
        float bottom = getHeight() - dp(20), top = dp(20);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(dp(11));
        for (int i = 0; i < values.length; i++) {
            float x = slot * i + slot / 2;
            float y = bottom - (bottom - top) * values[i] / max;
            paint.setColor(VektorFragment.accent());
            canvas.drawRoundRect(new RectF(x - slot * 0.32f, Math.min(y, bottom - dp(3)), x + slot * 0.32f, bottom), dp(4), dp(4), paint);
            paint.setColor(VektorFragment.TEXT);
            canvas.drawText(values[i] >= 10000 ? values[i] / 1000 + "k" : String.valueOf(values[i]), x, y - dp(6), paint);
            paint.setColor(VektorFragment.HINT);
            canvas.drawText(labels[i], x, getHeight() - dp(4), paint);
        }
    }
}
