package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Random;

/** An animated Vektor emoji. The first FREE ones are for everyone, the rest need Vektor Premium. */
public class VektorEmoji extends View {

    public static final int FREE = 5;

    private static class Layer {
        boolean stroke;
        int color1, color2;
        float width;
        Path path;
    }

    private static final Layer[][] cache = new Layer[64][];

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int id;
    private final long shift;

    public VektorEmoji(Context context, int id) {
        super(context);
        this.id = id;
        shift = (long) (Math.random() * 3000);
        setContentDescription(name(id));
    }

    public void setEmoji(int value) {
        id = value;
        setContentDescription(name(id));
        invalidate();
    }

    public static boolean valid(int id) {
        return id >= 0 && id < VektorEmojiData.NAMES.length;
    }

    public static String name(int id) {
        return valid(id) ? VektorEmojiData.NAMES[id] : "";
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!valid(id) || getWidth() == 0) {
            return;
        }
        draw(canvas, paint, id, getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) * 0.9f, SystemClock.uptimeMillis() + shift);
        postInvalidateDelayed(33);
    }

    /** Draws emoji id centred at cx, cy; time drives its movement. */
    static void draw(Canvas canvas, Paint paint, int id, float cx, float cy, float size, long time) {
        Layer[] layers = layers(id);
        float t = time / 1000f;
        float wave = (float) Math.sin(t * 2.6f);
        canvas.save();
        canvas.translate(cx, cy);
        switch (VektorEmojiData.ANIM[id]) {
            case 0:
                canvas.translate(0, wave * size * 0.04f);
                break;
            case 1:
                canvas.rotate(wave * 7f);
                break;
            case 2:
                float s = 1f + 0.07f * Math.abs((float) Math.sin(t * 3f));
                canvas.scale(s, s);
                break;
            case 3:
                canvas.rotate((t * 30f) % 360f);
                break;
            default:
                canvas.scale(1f + 0.03f * wave, 1f + 0.03f * wave);
                break;
        }
        canvas.scale(size / 100f, size / 100f);
        canvas.translate(-50, -50);
        int alpha = paint.getAlpha();
        for (Layer l : layers) {
            paint.setStyle(l.stroke ? Paint.Style.STROKE : Paint.Style.FILL);
            paint.setStrokeWidth(l.width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(l.color1);
            paint.setAlpha(alpha);
            if (l.color1 != l.color2) {
                RectF b = new RectF();
                l.path.computeBounds(b, true);
                paint.setShader(new LinearGradient(0, b.top, 0, b.bottom, l.color1, l.color2, Shader.TileMode.CLAMP));
            } else {
                paint.setShader(null);
            }
            canvas.drawPath(l.path, paint);
        }
        paint.setShader(null);
        canvas.restore();
    }

    private static Layer[] layers(int id) {
        if (cache[id] == null) {
            String[] specs = VektorEmojiData.layers(id);
            Layer[] out = new Layer[specs.length];
            for (int i = 0; i < specs.length; i++) {
                String[] p = specs[i].split(";");
                Layer l = new Layer();
                l.stroke = "S".equals(p[0]);
                l.color1 = Color.parseColor("#" + p[1]);
                l.color2 = Color.parseColor("#" + p[2]);
                l.width = Float.parseFloat(p[3]);
                l.path = path(p[4]);
                out[i] = l;
            }
            cache[id] = out;
        }
        return cache[id];
    }

    /** SVG path data with absolute M, L, C, Q and Z only. */
    private static Path path(String data) {
        Path path = new Path();
        String[] t = data.replaceAll("([MLCQZ])", " $1 ").trim().split("[ ,]+");
        char cmd = 'M';
        int i = 0;
        while (i < t.length) {
            if (Character.isLetter(t[i].charAt(0))) {
                cmd = t[i++].charAt(0);
                if (cmd == 'Z') {
                    path.close();
                }
                continue;
            }
            int n = cmd == 'C' ? 6 : cmd == 'Q' ? 4 : 2;
            float[] v = new float[n];
            for (int k = 0; k < n; k++) {
                v[k] = Float.parseFloat(t[i++]);
            }
            if (cmd == 'M') {
                path.moveTo(v[0], v[1]);
                cmd = 'L';
            } else if (cmd == 'L') {
                path.lineTo(v[0], v[1]);
            } else if (cmd == 'C') {
                path.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
            } else {
                path.quadTo(v[0], v[1], v[2], v[3]);
            }
        }
        return path;
    }

    /** A bottom sheet, as shown when somebody's emoji is tapped. */
    public static void sheet(VektorFragment f, int id) {
        Context context = f.getParentActivity();
        if (context == null || !valid(id)) {
            return;
        }
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = VektorFragment.column(context);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        GradientDrawable background = VektorFragment.round(VektorFragment.CARD, 0);
        background.setCornerRadii(new float[]{dp(24), dp(24), dp(24), dp(24), 0, 0, 0, 0});
        box.setBackground(background);
        LinearLayout.LayoutParams big = new LinearLayout.LayoutParams(dp(130), dp(130));
        big.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(new VektorEmoji(context, id), big);
        TextView title = VektorFragment.label(context, name(id), 20, VektorFragment.TEXT);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, dp(4));
        box.addView(title);
        TextView text = VektorFragment.label(context, "Bu foydalanuvchida Vektor emojisi bor.\n" + (id < FREE ? "Bu emoji hamma uchun tekin." : "Bunday emojini Vektor Premium bilan qo'yish mumkin."), 15, VektorFragment.HINT);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 0, 0, dp(16));
        box.addView(text);
        box.addView(VektorFragment.button(context, "Vektor Premium", true, v -> {
            dialog.dismiss();
            f.presentFragment(VektorProfileActivity.premiumPage());
        }), new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(box);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(-1, -2);
        w.setGravity(Gravity.BOTTOM);
        dialog.show();
        w.setLayout(-1, -2);
    }

    /** Premium like effect: the own emoji scatters over the screen. */
    public static void rain(Activity activity, int id) {
        if (activity == null || !valid(id)) {
            return;
        }
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        if (root == null) {
            return;
        }
        FrameLayout layer = new FrameLayout(activity);
        root.addView(layer, new ViewGroup.LayoutParams(-1, -1));
        Random r = new Random();
        int w = root.getWidth(), h = root.getHeight();
        for (int i = 0; i < 18; i++) {
            VektorEmoji e = new VektorEmoji(activity, id);
            int size = dp(30 + r.nextInt(30));
            layer.addView(e, new FrameLayout.LayoutParams(size, size));
            e.setTranslationX(w / 2f - size / 2f);
            e.setTranslationY(h * 0.6f);
            e.animate().translationX(r.nextInt(Math.max(1, w - size))).translationY(r.nextInt(Math.max(1, h / 2)))
                    .rotation(r.nextInt(120) - 60).alpha(0f).setDuration(1100 + r.nextInt(600)).start();
        }
        layer.postDelayed(() -> root.removeView(layer), 1800);
    }
}
