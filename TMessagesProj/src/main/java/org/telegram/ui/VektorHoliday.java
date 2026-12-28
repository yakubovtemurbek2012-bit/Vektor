package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

/** A few seconds of holiday effects over the app. Touches pass through it. */
public class VektorHoliday extends View {

    private static final int SNOW = 0, PETALS = 1, STARS = 2, FIREWORKS = 3, CONFETTI = 4, BALLOONS = 5, RISING = 6, CODE = 7;
    private static final long LENGTH = 6000;
    private static final int[] COLORS = {0xFFF87171, 0xFFFBBF24, 0xFF34D399, 0xFF60A5FA, 0xFFC084FC, 0xFFF472B6};

    private static class Holiday {
        final int month, day, effect, picture, second;
        final String name, greeting;

        Holiday(int month, int day, String name, String greeting, int effect, int picture, int second) {
            this.month = month;
            this.day = day;
            this.name = name;
            this.greeting = greeting;
            this.effect = effect;
            this.picture = picture;
            this.second = second;
        }
    }

    // pictures are indexes in VektorEmojiData
    private static final Holiday[] ALL = {
            new Holiday(12, 31, "newyear", "Yangi yil muborak!", SNOW, 47, 48),
            new Holiday(1, 14, "defender", "Vatan himoyachilari kuni muborak!", STARS, 50, -1),
            new Holiday(2, 9, "navoiy", "Navoiy tavalludi kuni muborak!", PETALS, 22, 4),
            new Holiday(3, 8, "women", "8-mart muborak!", PETALS, 4, -1),
            new Holiday(3, 21, "navruz", "Navro'z muborak!", PETALS, 4, -1),
            new Holiday(4, 9, "temur", "Amir Temur tavalludi kuni muborak!", STARS, 5, -1),
            new Holiday(4, 22, "earth", "Yer kuni muborak!", RISING, 51, -1),
            new Holiday(4, 23, "book", "Kitob kuni muborak!", RISING, 22, -1),
            new Holiday(5, 9, "memory", "Xotira va qadrlash kuni", STARS, 52, -1),
            new Holiday(6, 1, "children", "Bolalar kuni muborak!", BALLOONS, 27, -1),
            new Holiday(6, 30, "youth", "Yoshlar kuni muborak!", CONFETTI, 24, -1),
            new Holiday(9, 1, "independence", "Mustaqillik kuni muborak!", FIREWORKS, 5, -1),
            new Holiday(9, 2, "knowledge", "Bilim kuni muborak!", RISING, 53, 22),
            new Holiday(9, 13, "coders", "Dasturchilar kuni muborak!", CODE, 42, -1),
            new Holiday(10, 1, "teachers", "O'qituvchilar kuni muborak!", PETALS, 4, -1),
            new Holiday(10, 21, "language", "O'zbek tili bayrami muborak!", RISING, 22, -1),
            new Holiday(12, 8, "constitution", "Konstitutsiya kuni muborak!", CONFETTI, 22, -1),
    };
    private static final Holiday RAMADAN = new Holiday(0, 0, "ramazon", "Ramazon muborak!", STARS, 26, -1);
    private static final Holiday EID = new Holiday(0, 0, "hayit", "Hayit muborak!", FIREWORKS, 26, -1);
    private static final Holiday BIRTHDAY = new Holiday(0, 0, "birthday", "Tug'ilgan kuningiz muborak!", BALLOONS, 54, -1);

    private static boolean checked;

    private final Holiday holiday;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] p = new float[90][5];
    private final long start = SystemClock.uptimeMillis();

    private VektorHoliday(Context context, Holiday holiday) {
        super(context);
        this.holiday = holiday;
        Random r = new Random();
        for (float[] a : p) {
            for (int i = 0; i < a.length; i++) {
                a[i] = r.nextFloat();
            }
        }
    }

    /** Called when the main screen is built; shows at most once per app start. */
    public static void check(int account, FrameLayout parent) {
        if (checked) {
            return;
        }
        checked = true;
        Holiday today = birthday(account) ? BIRTHDAY : null;
        Calendar c = Calendar.getInstance();
        for (int i = 0; today == null && i < ALL.length; i++) {
            if (ALL[i].month == c.get(Calendar.MONTH) + 1 && ALL[i].day == c.get(Calendar.DAY_OF_MONTH)) {
                today = ALL[i];
            }
        }
        if (today != null) {
            show(parent, today);
            return;
        }
        // Ramadan and Eid move every year: the admin switches them on
        VektorData.documents("config", (list, error) -> {
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            for (JSONObject o : list) {
                if (!"app".equals(o.optString("_id")) || day.compareTo(o.optString("until")) > 0) {
                    continue;
                }
                if (RAMADAN.name.equals(o.optString("holiday"))) {
                    show(parent, RAMADAN);
                } else if (EID.name.equals(o.optString("holiday"))) {
                    show(parent, EID);
                }
            }
        });
    }

    private static boolean birthday(int account) {
        TLRPC.UserFull full = MessagesController.getInstance(account).getUserFull(VektorData.myId());
        TLRPC.User me = MessagesController.getInstance(account).getUser(VektorData.myId());
        if (full == null && me != null) {
            MessagesController.getInstance(account).loadFullUser(me, 0, false);
        }
        if (full != null && full.birthday != null) {
            VektorData.prefs().edit().putString("birthday_" + VektorData.myId(), full.birthday.day + "." + full.birthday.month).apply();
        }
        Calendar c = Calendar.getInstance();
        return VektorData.prefs().getString("birthday_" + VektorData.myId(), "")
                .equals(c.get(Calendar.DAY_OF_MONTH) + "." + (c.get(Calendar.MONTH) + 1));
    }

    private static void show(FrameLayout parent, Holiday holiday) {
        AndroidUtilities.runOnUIThread(() -> {
            VektorHoliday view = new VektorHoliday(parent.getContext(), holiday);
            view.setElevation(dp(30));
            parent.addView(view, new FrameLayout.LayoutParams(-1, -1));
            view.postDelayed(() -> {
                if (view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
            }, LENGTH);
        }, 1700);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long passed = SystemClock.uptimeMillis() - start;
        float t = passed / 1000f;
        float w = getWidth(), h = getHeight();
        int alpha = (int) (255 * Math.max(0, Math.min(1, Math.min(passed / 400f, (LENGTH - passed) / 800f))));
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        if (holiday.effect == FIREWORKS) {
            for (int burst = 0; burst < 6; burst++) {
                float age = t - burst * 0.75f;
                if (age < 0 || age > 1.6f) {
                    continue;
                }
                float x = w * (0.15f + 0.7f * p[burst][0]), y = h * (0.12f + 0.35f * p[burst][1]);
                for (int i = 0; i < 36; i++) {
                    double a = i * Math.PI / 18;
                    float far = dp(40 + 70 * (i % 3 == 0 ? 0.6f : 1f)) * (1 - (1 - age / 1.6f) * (1 - age / 1.6f));
                    paint.setColor(COLORS[(burst + i % 2) % COLORS.length]);
                    paint.setAlpha((int) (alpha * (1 - age / 1.6f)));
                    canvas.drawCircle(x + (float) Math.cos(a) * far, y + (float) Math.sin(a) * far + age * age * dp(20), dp(3), paint);
                }
            }
        } else {
            int count = holiday.effect == SNOW ? 90 : holiday.effect == BALLOONS ? 14 : holiday.effect == STARS ? 45 : 55;
            for (int i = 0; i < count; i++) {
                float[] a = p[i];
                float speed = 0.5f + a[2];
                float x = a[0] * w + (float) Math.sin(t * 1.5f + a[3] * 6) * dp(18);
                boolean up = holiday.effect == BALLOONS || holiday.effect == RISING;
                float y = (a[1] * 1.2f - 0.6f) * h + t * speed * h * 0.16f;
                if (up) {
                    y = h * (1.05f + a[1] * 0.6f) - t * speed * h * 0.24f;
                }
                paint.setColor(COLORS[i % COLORS.length]);
                paint.setAlpha(alpha);
                float r = dp(3 + 4 * a[4]);
                if (holiday.effect == SNOW) {
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha((int) (alpha * (0.5f + a[4] / 2)));
                    canvas.drawCircle(x, y, r * 0.7f, paint);
                } else if (holiday.effect == PETALS) {
                    canvas.save();
                    canvas.rotate(t * 90 * speed + a[3] * 360, x, y);
                    paint.setColor(i % 2 == 0 ? 0xFFF9A8D4 : 0xFFFB7185);
                    paint.setAlpha(alpha);
                    canvas.drawOval(new RectF(x - r, y - r * 1.8f, x + r, y + r * 1.8f), paint);
                    canvas.restore();
                } else if (holiday.effect == CONFETTI) {
                    canvas.save();
                    canvas.rotate(t * 220 * speed + a[3] * 360, x, y);
                    canvas.drawRect(x - r, y - r * 0.5f, x + r, y + r * 0.5f, paint);
                    canvas.restore();
                } else if (holiday.effect == BALLOONS) {
                    canvas.drawOval(new RectF(x - dp(16), y - dp(21), x + dp(16), y + dp(21)), paint);
                    paint.setStrokeWidth(dp(1));
                    canvas.drawLine(x, y + dp(21), x + dp(6), y + dp(55), paint);
                } else if (holiday.effect == CODE) {
                    paint.setColor(0xFF4ADE80);
                    paint.setAlpha((int) (alpha * (0.4f + a[4] * 0.6f)));
                    paint.setTextSize(dp(12 + 10 * a[4]));
                    canvas.drawText(i % 5 == 0 ? "</>" : i % 2 == 0 ? "1" : "0", x, y, paint);
                } else {
                    // stars twinkle in place, rising sparks float up
                    float sy = holiday.effect == STARS ? a[1] * h : y;
                    paint.setColor(0xFFFDE047);
                    paint.setAlpha((int) (alpha * Math.abs(Math.sin(t * 2 * speed + a[3] * 6))));
                    float s = r * 1.6f;
                    canvas.drawOval(new RectF(x - s, sy - s * 0.18f, x + s, sy + s * 0.18f), paint);
                    canvas.drawOval(new RectF(x - s * 0.18f, sy - s, x + s * 0.18f, sy + s), paint);
                }
            }
        }
        // picture and greeting in the middle
        float grow = Math.min(1f, t / 0.6f);
        paint.setAlpha(alpha);
        VektorEmoji.draw(canvas, paint, holiday.picture, w / 2, h * 0.36f, dp(140) * grow, passed);
        if (holiday.second >= 0) {
            paint.setAlpha(alpha);
            VektorEmoji.draw(canvas, paint, holiday.second, w / 2 + dp(80), h * 0.36f + dp(40), dp(62) * grow, passed);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(dp(22));
        while (paint.measureText(holiday.greeting) > w - dp(48)) {
            paint.setTextSize(paint.getTextSize() - 1);
        }
        float ty = h * 0.36f + dp(112);
        float half = paint.measureText(holiday.greeting) / 2 + dp(16);
        paint.setColor(0xFF141018);
        paint.setAlpha((int) (alpha * 0.8f));
        canvas.drawRoundRect(new RectF(w / 2 - half, ty - dp(28), w / 2 + half, ty + dp(14)), dp(14), dp(14), paint);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(alpha);
        canvas.drawText(holiday.greeting, w / 2, ty, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setFakeBoldText(false);
        if (passed < LENGTH) {
            postInvalidateOnAnimation();
        }
    }
}
