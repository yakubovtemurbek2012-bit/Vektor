package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

/** A living gift: light rays, a floating picture and sparkles. Also the full screen opening. */
public class VektorGiftView extends View {

    private final int gift;
    private final String title, subtitle;
    private final boolean full;
    private final long start = SystemClock.uptimeMillis();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public VektorGiftView(Context context, int gift) {
        this(context, gift, null, null);
    }

    private VektorGiftView(Context context, int gift, String title, String subtitle) {
        super(context);
        this.gift = gift;
        this.title = title;
        this.subtitle = subtitle;
        this.full = title != null;
    }

    /** The box opens over the whole screen; a tap closes it. */
    public static void open(Activity activity, int gift, String title, String subtitle) {
        if (activity == null || gift < 0 || gift >= VektorGifts.GIFTS.length) {
            return;
        }
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        VektorGiftView view = new VektorGiftView(activity, gift, title, subtitle);
        view.setElevation(dp(40));
        view.setOnClickListener(v -> root.removeView(view));
        root.addView(view, new ViewGroup.LayoutParams(-1, -1));
    }

    // light color of the tier: cheap gifts are blue, expensive ones gold
    private int tint() {
        int price = VektorGifts.PRICES[gift];
        return price < 25 ? 0xFF38BDF8 : price < 60 ? 0xFF4ADE80 : price < 200 ? 0xFFC084FC : price < 500 ? 0xFFF472B6 : 0xFFFBBF24;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        float w = getWidth(), h = getHeight();
        float cx = w / 2, cy = full ? h * 0.42f : h / 2;
        float size = full ? dp(190) : Math.min(w, h) * 0.66f;
        int tint = tint();
        if (full) {
            canvas.drawColor((int) (Math.min(1, t * 3) * 225) << 24 | 0x0C0912);
        }
        boolean closed = full && t < 0.9f;
        // rays
        paint.setStyle(Paint.Style.FILL);
        float reach = size * (full ? 1.3f : 0.75f);
        canvas.save();
        canvas.rotate(t * 24, cx, cy);
        paint.setColor(tint);
        paint.setAlpha(closed ? 20 : 45);
        rect.set(cx - reach, cy - reach, cx + reach, cy + reach);
        for (int i = 0; i < 12; i++) {
            canvas.drawArc(rect, i * 30, 13, true, paint);
        }
        canvas.restore();
        paint.setAlpha(255);
        if (closed) {
            drawBox(canvas, cx, cy, size * 0.8f, t, tint);
        } else {
            float since = full ? t - 0.9f : t + 1;
            float pop = since < 0.35f ? since / 0.35f * 1.15f : Math.max(1f, 1.15f - (since - 0.35f));
            float bob = (float) Math.sin(t * 2.4f + gift) * size * 0.045f;
            // shadow under the floating picture
            paint.setColor(0x55000000);
            float shadow = size * 0.28f - bob * 0.6f;
            rect.set(cx - shadow, cy + size * 0.5f, cx + shadow, cy + size * 0.57f);
            canvas.drawOval(rect, paint);
            paint.setAlpha(255);
            canvas.save();
            canvas.rotate((float) Math.sin(t * 1.7f + gift) * 5, cx, cy + bob);
            VektorEmoji.draw(canvas, paint, VektorGifts.ART[gift], cx, cy + bob, size * pop, SystemClock.uptimeMillis() + gift * 400L);
            canvas.restore();
            // sparkles
            paint.setStyle(Paint.Style.FILL);
            int count = full ? 28 : 5;
            for (int i = 0; i < count; i++) {
                double a = i * 2.399963 + gift;
                float phase = (t * 0.7f + i * 0.137f) % 1f;
                float far = size * (0.45f + (full ? 0.75f : 0.25f) * ((i * 37 % 100) / 100f));
                float x = cx + (float) Math.cos(a) * far, y = cy + (float) Math.sin(a) * far - phase * size * 0.18f;
                float r = (float) Math.sin(phase * Math.PI) * (full ? dp(7) : dp(4));
                paint.setColor(i % 3 == 0 ? 0xFFFFFFFF : tint);
                path.rewind();
                path.moveTo(x, y - r);
                path.quadTo(x, y, x + r, y);
                path.quadTo(x, y, x, y + r);
                path.quadTo(x, y, x - r, y);
                path.quadTo(x, y, x, y - r);
                canvas.drawPath(path, paint);
            }
            if (full) {
                text(canvas, title, cx, cy + size * 0.85f, dp(24), 0xFFFFFFFF);
                text(canvas, subtitle, cx, cy + size * 0.85f + dp(34), dp(16), tint);
                text(canvas, "Yopish uchun bosing", cx, h - dp(56), dp(13), 0xFF9C93AB);
            }
        }
        postInvalidateOnAnimation();
    }

    /** A shaking box whose lid is about to fly off. */
    private void drawBox(Canvas canvas, float cx, float cy, float s, float t, int tint) {
        float shake = (float) Math.sin(t * 38) * t * 7;
        float lift = t > 0.7f ? (t - 0.7f) * s * 1.6f : 0;
        canvas.save();
        canvas.rotate(shake, cx, cy + s / 2);
        paint.setShader(new LinearGradient(cx - s / 2, cy, cx + s / 2, cy + s / 2, tint, 0xFF4C1D95, Shader.TileMode.CLAMP));
        rect.set(cx - s * 0.42f, cy - s * 0.1f, cx + s * 0.42f, cy + s * 0.5f);
        canvas.drawRoundRect(rect, dp(10), dp(10), paint);
        rect.set(cx - s * 0.5f, cy - s * 0.3f - lift, cx + s * 0.5f, cy - s * 0.08f - lift);
        canvas.drawRoundRect(rect, dp(10), dp(10), paint);
        paint.setShader(null);
        paint.setColor(0xFFFDE68A);
        canvas.drawRect(cx - s * 0.07f, cy - s * 0.08f, cx + s * 0.07f, cy + s * 0.5f, paint);
        canvas.drawRect(cx - s * 0.07f, cy - s * 0.3f - lift, cx + s * 0.07f, cy - s * 0.08f - lift, paint);
        rect.set(cx - s * 0.26f, cy - s * 0.46f - lift, cx, cy - s * 0.3f - lift);
        canvas.drawOval(rect, paint);
        rect.set(cx, cy - s * 0.46f - lift, cx + s * 0.26f, cy - s * 0.3f - lift);
        canvas.drawOval(rect, paint);
        canvas.restore();
    }

    private void text(Canvas canvas, String text, float x, float y, float size, int color) {
        if (text == null) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        while (paint.measureText(text) > getWidth() - dp(32) && paint.getTextSize() > dp(9)) {
            paint.setTextSize(paint.getTextSize() - 1);
        }
        canvas.drawText(text, x, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setFakeBoldText(false);
    }
}
