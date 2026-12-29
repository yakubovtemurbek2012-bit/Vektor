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

/** A Vektor badge: a picture or a word. The first FREE ones are for everyone, the rest need Vektor Premium. */
public class VektorEmoji extends View {

    public static final int FREE = 5;
    public static final int VEKTOR = 5;

    private static class Layer {
        boolean stroke;
        int color1, color2;
        float width;
        Path path;
    }

    private static final Layer[][] cache = new Layer[VektorEmojiData.PICTURES][];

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

    public static boolean isWord(int id) {
        return id >= VektorEmojiData.PICTURES && valid(id);
    }

    /** Word badges are wider than they are tall. */
    public static int widthFor(int id, int height) {
        return isWord(id) ? height * 12 / 5 : height;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!valid(id) || getWidth() == 0) {
            return;
        }
        float size = isWord(id) ? Math.min(getWidth() / 2.4f, getHeight()) : Math.min(getWidth(), getHeight());
        draw(canvas, paint, id, getWidth() / 2f, getHeight() / 2f, size * 0.96f, SystemClock.uptimeMillis() + shift);
        postInvalidateDelayed(40);
    }

    /** Draws badge id centred at cx, cy with the given height; time moves a light over it. */
    static void draw(Canvas canvas, Paint paint, int id, float cx, float cy, float size, long time) {
        int alpha = paint.getAlpha();
        // once every few seconds a glint passes: quiet, not bouncing
        float phase = time < 0 ? 2f : (time % 3600) / 900f;
        canvas.save();
        canvas.translate(cx, cy);
        if (isWord(id)) {
            word(canvas, paint, id, size, alpha, phase);
            canvas.restore();
            paint.setAlpha(alpha);
            return;
        }
        canvas.scale(size / 100f, size / 100f);
        canvas.translate(-50, -50);
        for (Layer l : layers(id)) {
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
        if (phase < 1f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int) (alpha * 0.9f * Math.sin(phase * Math.PI)));
            canvas.drawArc(new RectF(5, 5, 95, 95), 130 + phase * 270, 38, false, paint);
        }
        paint.setAlpha(alpha);
        canvas.restore();
    }

    private static void word(Canvas canvas, Paint paint, int id, float size, int alpha, float phase) {
        int style = (id - VektorEmojiData.PICTURES) % 4;
        boolean gold = style == 0 || style == 2;
        boolean solid = style >= 2;
        float h = size * 0.72f, w = size * 2.3f;
        RectF plate = new RectF(-w / 2, -h / 2, w / 2, h / 2);
        int[] metal = gold ? new int[]{0xFFFFF3C4, 0xFFE3B341, 0xFF8C6415} : new int[]{0xFFFFFFFF, 0xFFB8C0CC, 0xFF5B6472};
        Shader shine = new LinearGradient(plate.left, plate.top, plate.right, plate.bottom, metal, null, Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF15121C);
        paint.setAlpha(alpha);
        if (solid) {
            paint.setShader(shine);
        }
        canvas.drawRoundRect(plate, h * 0.28f, h * 0.28f, paint);
        paint.setShader(shine);
        if (!solid) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(h * 0.08f);
            canvas.drawRoundRect(plate, h * 0.28f, h * 0.28f, paint);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(solid ? 0xFF17130A : gold ? 0xFFF2CC60 : 0xFFDDE3EC);
        paint.setAlpha(alpha);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(h * 0.55f);
        String text = name(id);
        float room = w * 0.86f, need = paint.measureText(text);
        if (need > room) {
            paint.setTextSize(h * 0.55f * room / need);
        }
        canvas.drawText(text, 0, paint.getTextSize() * 0.36f, paint);
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.LEFT);
        if (phase < 1f) {
            float x = plate.left + h * 0.3f + phase * (w - h * 0.9f);
            paint.setStrokeWidth(h * 0.1f);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int) (alpha * 0.45f * Math.sin(phase * Math.PI)));
            canvas.drawLine(x + h * 0.25f, plate.top + h * 0.08f, x, plate.bottom - h * 0.08f, paint);
        }
    }

    /** A still badge for places that take a Drawable (chat title, chat list). */
    private static final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** A small badge whose right top corner is at (right, top). */
    public static void badge(Canvas canvas, int id, float right, float top, float height) {
        if (valid(id)) {
            draw(canvas, badgePaint, id, right - widthFor(id, (int) height) / 2f, top + height / 2f, height, -1);
        }
    }

    public static class Still extends android.graphics.drawable.Drawable {
        private final int id, height;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Still(int id, int height) {
            this.id = id;
            this.height = height;
        }

        @Override
        public void draw(Canvas canvas) {
            VektorEmoji.draw(canvas, p, id, getBounds().exactCenterX(), getBounds().exactCenterY(), height, -1);
        }

        @Override
        public int getIntrinsicWidth() {
            return widthFor(id, height);
        }

        @Override
        public int getIntrinsicHeight() {
            return height;
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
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
    static Path path(String data) {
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
    public static void sheet(org.telegram.ui.ActionBar.BaseFragment f, int id, long ownerId) {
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
        LinearLayout.LayoutParams big = new LinearLayout.LayoutParams(widthFor(id, isWord(id) ? dp(90) : dp(130)), isWord(id) ? dp(90) : dp(130));
        big.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(new VektorEmoji(context, id), big);
        TextView title = VektorFragment.label(context, name(id), 20, VektorFragment.TEXT);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, dp(4));
        box.addView(title);
        TextView text = VektorFragment.label(context, "Bu foydalanuvchida Vektor belgisi bor.\n" + (id < FREE ? "Bu belgi hamma uchun tekin." : "Bunday belgini Vektor Premium bilan qo'yish mumkin."), 15, VektorFragment.HINT);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 0, 0, dp(16));
        box.addView(text);
        box.addView(VektorFragment.button(context, "Vektor Premium", true, v -> {
            dialog.dismiss();
            f.presentFragment(VektorProfileActivity.premiumPage());
        }), new LinearLayout.LayoutParams(-1, -2));
        if (ownerId > 0 && ownerId != VektorData.myId()) {
            TextView gift = VektorFragment.button(context, "\uD83C\uDF81 Sovg'a yuborish va sovg'alari", false, v -> {
                dialog.dismiss();
                f.presentFragment(VektorGifts.of(ownerId, ""));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            box.addView(gift, lp);
        }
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
            layer.addView(e, new FrameLayout.LayoutParams(widthFor(id, size), size));
            e.setTranslationX(w / 2f - size / 2f);
            e.setTranslationY(h * 0.6f);
            e.animate().translationX(r.nextInt(Math.max(1, w - size))).translationY(r.nextInt(Math.max(1, h / 2)))
                    .rotation(r.nextInt(120) - 60).alpha(0f).setDuration(1100 + r.nextInt(600)).start();
        }
        layer.postDelayed(() -> root.removeView(layer), 1800);
    }
}
