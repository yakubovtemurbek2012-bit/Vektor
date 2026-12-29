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

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

/** A few seconds of holiday effects over the app. Touches pass through it. */
public class VektorHoliday extends View {

    private static final int SNOW = 0, PETALS = 1, STARS = 2, FIREWORKS = 3, CONFETTI = 4, BALLOONS = 5, RISING = 6, CODE = 7;
    private static final long LENGTH = 6000;
    private static final int[] COLORS = {0xFFF87171, 0xFFFBBF24, 0xFF34D399, 0xFF60A5FA, 0xFFC084FC, 0xFFF472B6};

    private static class Holiday {
        final String date, greeting;
        final boolean yearly;
        final int days, effect, picture, second;

        Holiday(String date, boolean yearly, int days, String greeting, int effect, int picture, int second) {
            this.date = date;
            this.yearly = yearly;
            this.days = days;
            this.greeting = greeting;
            this.effect = effect;
            this.picture = picture;
            this.second = second;
        }

        Holiday(String monthDay, String greeting, int effect, int picture, int second) {
            this("2026-" + monthDay, true, 1, greeting, effect, picture, second);
        }

        static Holiday of(JSONObject o) {
            return new Holiday(o.optString("date"), !"0".equals(o.optString("yearly")), Math.max(1, number(o, "days", 1)),
                    o.optString("greeting"), number(o, "effect", CONFETTI), number(o, "picture", 1), number(o, "second", -1));
        }

        private static int number(JSONObject o, String key, int fallback) {
            try {
                return Integer.parseInt(o.optString(key).trim());
            } catch (Exception e) {
                return fallback;
            }
        }

        boolean today() {
            SimpleDateFormat full = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Calendar c = Calendar.getInstance();
            for (int i = 0; i < days; i++) {
                String day = full.format(c.getTime());
                if (date.length() == 10 && (yearly ? day.substring(5).equals(date.substring(5)) : day.equals(date))) {
                    return true;
                }
                c.add(Calendar.DAY_OF_MONTH, -1);
            }
            return false;
        }
    }

    // used while the admin's list is empty; the admin panel has the same list
    // pictures are indexes in VektorEmojiData
    private static final Holiday[] DEFAULTS = {
            new Holiday("12-31", "Yangi yil muborak!", SNOW, 48, 49),
            new Holiday("01-14", "Vatan himoyachilari kuni muborak!", STARS, 51, -1),
            new Holiday("02-09", "Navoiy tavalludi kuni muborak!", PETALS, 27, 4),
            new Holiday("03-08", "8-mart muborak!", PETALS, 4, -1),
            new Holiday("03-21", "Navro'z muborak!", PETALS, 4, -1),
            new Holiday("04-09", "Amir Temur tavalludi kuni muborak!", STARS, 9, -1),
            new Holiday("04-22", "Yer kuni muborak!", RISING, 52, -1),
            new Holiday("04-23", "Kitob kuni muborak!", RISING, 27, -1),
            new Holiday("05-09", "Xotira va qadrlash kuni", STARS, 10, -1),
            new Holiday("06-01", "Bolalar kuni muborak!", BALLOONS, 32, -1),
            new Holiday("06-30", "Yoshlar kuni muborak!", CONFETTI, 29, -1),
            new Holiday("09-01", "Mustaqillik kuni muborak!", FIREWORKS, 9, -1),
            new Holiday("09-02", "Bilim kuni muborak!", RISING, 53, 27),
            new Holiday("09-13", "Dasturchilar kuni muborak!", CODE, 43, -1),
            new Holiday("10-01", "O'qituvchilar kuni muborak!", PETALS, 4, -1),
            new Holiday("10-21", "O'zbek tili bayrami muborak!", RISING, 27, -1),
            new Holiday("12-08", "Konstitutsiya kuni muborak!", CONFETTI, 27, -1),
    };
    private static final Holiday BIRTHDAY = new Holiday("01-01", "Tug'ilgan kuningiz muborak!", BALLOONS, 54, -1);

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
        if (birthday(account)) {
            show(parent, BIRTHDAY);
            return;
        }
        VektorData.documents("holidays", (list, error) -> {
            String saved = VektorData.prefs().getString("holidays", "[]");
            if (error == null) {
                saved = new JSONArray(list).toString();
                VektorData.prefs().edit().putString("holidays", saved).apply();
            }
            ArrayList<Holiday> all = new ArrayList<>();
            try {
                JSONArray array = new JSONArray(saved);
                for (int i = 0; i < array.length(); i++) {
                    all.add(Holiday.of(array.getJSONObject(i)));
                }
            } catch (Exception ignore) {
            }
            if (all.isEmpty()) {
                all.addAll(Arrays.asList(DEFAULTS));
            }
            for (Holiday h : all) {
                if (h.today()) {
                    show(parent, h);
                    return;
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
