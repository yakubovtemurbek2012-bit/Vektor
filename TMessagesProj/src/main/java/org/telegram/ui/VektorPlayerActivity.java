package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

import java.util.Locale;

/** A long video with its actions. Continues from where it was left. */
public class VektorPlayerActivity extends VektorFragment {

    private final VektorData.Item item;
    private VektorVideoView video;
    private SeekBar bar;
    private TextView time, speedButton, fullButton;
    private boolean dragging, alive, full;
    private Runnable sleep;
    private float speed = 1f;
    private long repeatFrom = -1, repeatTo = -1, lastTick;
    private int watchedMillis;
    private TextView repeatButton;
    private LinearLayout marks;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!alive) {
                return;
            }
            long pos = video.position(), dur = video.duration();
            long now = android.os.SystemClock.elapsedRealtime();
            if (video.isPlaying() && lastTick > 0) {
                watchedMillis += (int) Math.min(2000, now - lastTick);
                if (watchedMillis >= 5000) {
                    VektorData.watched(item, watchedMillis / 1000);
                    watchedMillis %= 1000;
                }
            }
            lastTick = now;
            if (repeatTo > 0 && pos >= repeatTo) {
                video.seek(repeatFrom);
            }
            if (dur > 0) {
                if (!dragging) {
                    bar.setProgress((int) (pos * 1000 / dur));
                }
                time.setText(time(pos) + " / " + time(dur));
                VektorData.prefs().edit().putLong("pos_" + item.key(), pos > dur - 5000 ? 0 : pos).apply();
            }
            AndroidUtilities.runOnUIThread(this, 700);
        }
    };

    public VektorPlayerActivity(VektorData.Item item) {
        this.item = item;
    }

    public static String time(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override
    public View createView(Context context) {
        LinearLayout root = column(context);
        initPadding(root);
        alive = true;

        video = new VektorVideoView(context);
        video.setOnClickListener(v -> video.toggle());
        root.addView(video, new LinearLayout.LayoutParams(-1, AndroidUtilities.displaySize.x * 9 / 16));

        bar = new SeekBar(context);
        bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent()));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                dragging = false;
                video.seek(video.duration() * seekBar.getProgress() / 1000);
            }
        });
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(context);
        controls.setPadding(dp(10), dp(4), dp(10), dp(4));
        time = label(context, "0:00", 13, HINT);
        controls.addView(time, new LinearLayout.LayoutParams(0, -2, 1));
        speedButton = label(context, "1x", 15, TEXT);
        speedButton.setPadding(dp(14), dp(4), dp(14), dp(4));
        speedButton.setOnClickListener(v -> {
            float[] speeds = {0.5f, 1f, 1.25f, 1.5f, 2f};
            choose("Tezlik", new CharSequence[]{"0.5x", "1x", "1.25x", "1.5x", "2x"}, i -> {
                speed = speeds[i];
                video.setSpeed(speed);
                speedButton.setText(speed + "x");
            });
        });
        controls.addView(speedButton);
        TextView quality = label(context, "Sifat", 15, TEXT);
        quality.setPadding(dp(14), dp(4), dp(14), dp(4));
        quality.setOnClickListener(v -> pickQuality());
        controls.addView(quality);
        repeatButton = label(context, "A-B", 15, TEXT);
        repeatButton.setPadding(dp(14), dp(4), dp(14), dp(4));
        repeatButton.setOnClickListener(v -> repeat());
        controls.addView(repeatButton);
        fullButton = label(context, "", 20, TEXT);
        VektorIcon.set(fullButton, "\u26F6", TEXT, false);
        fullButton.setPadding(dp(14), 0, dp(6), 0);
        controls.addView(fullButton);
        root.addView(controls);

        ScrollView scroll = new ScrollView(context);
        LinearLayout info = column(context);
        info.setPadding(dp(14), dp(6), dp(14), dp(20));
        scroll.addView(info);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        fullButton.setOnClickListener(v -> {
            if (getParentActivity() == null) {
                return;
            }
            full = !full;
            getParentActivity().setRequestedOrientation(full ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            scroll.setVisibility(full ? View.GONE : View.VISIBLE);
            video.setLayoutParams(new LinearLayout.LayoutParams(-1, full ? 0 : AndroidUtilities.displaySize.y > 0 ? Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y) * 9 / 16 : dp(210), full ? 1 : 0));
        });

        info.addView(label(context, item.title(), 18, TEXT));
        LinearLayout channel = nameRow(context, item.chat.title + "  \u203A", 16, accent(), item.ownerId);
        channel.setBackground(round(CARD, 12));
        channel.setPadding(dp(14), dp(9), dp(14), dp(9));
        channel.setOnClickListener(v -> VektorActions.channelPage(this, item.chat));
        LinearLayout.LayoutParams channelParams = new LinearLayout.LayoutParams(-1, -2);
        channelParams.topMargin = dp(8);
        info.addView(channel, channelParams);
        row(context, info, "\uD83D\uDC4D Like", v -> VektorActions.like(this, item));
        row(context, info, "\uD83D\uDCAC Izohlar", v -> VektorActions.comments(this, item));
        row(context, info, "\u2197\uFE0F Ulashish", v -> VektorActions.share(this, item));
        row(context, info, "\u2795 Obuna bo'lish", v -> VektorActions.subscribe(this, item));
        row(context, info, "\uD83D\uDD16 Saqlash", v -> VektorActions.save(this, item));
        row(context, info, "\uD83D\uDD52 Keyinroq ko'rish", v -> VektorActions.later(this, item));
        row(context, info, "\uD83D\uDCC2 Ro'yxatga qo'shish", v -> VektorActions.playlist(this, item));
        row(context, info, "\u2B07\uFE0F Yuklab olish", v -> VektorActions.download(this, item));
        row(context, info, "\uD83D\uDCE5 Oflayn to'plamga (Premium)", v -> VektorActions.offline(this, item));
        row(context, info, "\uD83D\uDCCC Shu joyga xatcho'p (Premium)", v -> addMark());
        marks = column(context);
        info.addView(marks);
        renderMarks(context);
        row(context, info, "\uD83D\uDE34 Uyqu taymeri (Premium)", v -> sleepTimer());
        row(context, info, "\uD83D\uDEA9 Shikoyat qilish", v -> VektorActions.report(this, item));
        TextView description = label(context, item.caption(), 14, HINT);
        description.setPadding(0, dp(14), 0, 0);
        info.addView(description);

        fragmentView = root;
        video.play(currentAccount, item, VektorData.prefs().getLong("pos_" + item.key(), 0));
        VektorData.addToList("history", item);
        AndroidUtilities.runOnUIThread(tick, 700);
        return fragmentView;
    }

    private void repeat() {
        if (!VektorData.isPremium()) {
            toast("A-B takrorlash Vektor Premium'da");
            return;
        }
        if (repeatFrom < 0) {
            repeatFrom = video.position();
            repeatButton.setText("A...");
            toast("Boshi belgilandi. Oxirida yana bosing.");
        } else if (repeatTo < 0 && video.position() > repeatFrom + 1000) {
            repeatTo = video.position();
            repeatButton.setText("A-B \u2713");
        } else {
            repeatFrom = repeatTo = -1;
            repeatButton.setText("A-B");
        }
    }

    private void addMark() {
        if (!VektorData.isPremium()) {
            toast("Xatcho'plar Vektor Premium'da");
            return;
        }
        long at = video.position();
        ask("Izoh (" + time(at) + ")", note -> {
            VektorData.addMark(item.key(), at, note);
            renderMarks(marks.getContext());
        });
    }

    private void renderMarks(Context context) {
        marks.removeAllViews();
        java.util.ArrayList<String[]> list = VektorData.marks(item.key());
        for (String[] m : list) {
            long at = Long.parseLong(m[0]);
            row(context, marks, "\u25B6 " + time(at) + "  " + m[1], v -> video.seek(at)).setTextColor(accent());
        }
        if (!list.isEmpty()) {
            row(context, marks, "Xatcho'plarni tozalash", v -> {
                VektorData.clearMarks(item.key());
                renderMarks(context);
            });
        }
    }

    private void pickQuality() {
        if (item.qualities.isEmpty()) {
            toast("Bu videoda faqat bitta sifat bor");
            return;
        }
        CharSequence[] names = new CharSequence[item.qualities.size() + 1];
        names[0] = "Asl sifat";
        for (int i = 0; i < item.qualities.size(); i++) {
            names[i + 1] = VektorData.videoAttribute(item.qualities.get(i)).h + "p \u00B7 "
                    + AndroidUtilities.formatFileSize(item.qualities.get(i).size);
        }
        choose("Video sifati", names, i -> {
            long at = video.position();
            item.chosen = i == 0 ? item.doc : item.qualities.get(i - 1);
            video.play(currentAccount, item, at);
        });
    }

    private void sleepTimer() {
        if (!VektorData.isPremium()) {
            toast("Uyqu taymeri Vektor Premium'da");
            return;
        }
        int[] minutes = {10, 20, 30, 60};
        choose("Uyqu taymeri", new CharSequence[]{"10 daqiqa", "20 daqiqa", "30 daqiqa", "60 daqiqa"}, i -> {
            if (sleep != null) {
                AndroidUtilities.cancelRunOnUIThread(sleep);
            }
            sleep = () -> video.pause();
            AndroidUtilities.runOnUIThread(sleep, minutes[i] * 60000L);
            toast("Qo'yildi");
        });
    }

    @Override
    public void onPause() {
        super.onPause();
        // Premium: the sound goes on in the background
        if (video != null && !(VektorData.isPremium() && VektorData.prefs().getBoolean("background", true))) {
            video.pause();
        }
    }

    @Override
    public void onFragmentDestroy() {
        alive = false;
        if (sleep != null) {
            AndroidUtilities.cancelRunOnUIThread(sleep);
        }
        if (full && getParentActivity() != null) {
            getParentActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
        if (video != null) {
            video.release();
        }
        super.onFragmentDestroy();
    }
}
