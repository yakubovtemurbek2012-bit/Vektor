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

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!alive) {
                return;
            }
            long pos = video.position(), dur = video.duration();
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
        fullButton = label(context, "\u26F6", 20, TEXT);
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
        TextView channel = row(context, info, item.chat.title + "  \u203A", v -> VektorActions.openChannel(this, item.chat.id));
        channel.setTextColor(accent());
        row(context, info, "\uD83D\uDC4D Like", v -> VektorActions.like(this, item));
        row(context, info, "\uD83D\uDCAC Izohlar", v -> VektorActions.comments(this, item));
        row(context, info, "\u2197\uFE0F Ulashish", v -> VektorActions.share(this, item));
        row(context, info, "\u2795 Obuna bo'lish", v -> VektorActions.subscribe(this, item));
        row(context, info, "\uD83D\uDD16 Saqlash", v -> VektorActions.save(this, item));
        row(context, info, "\uD83D\uDCC2 Ro'yxatga qo'shish", v -> VektorActions.playlist(this, item));
        row(context, info, "\u2B07\uFE0F Yuklab olish", v -> VektorActions.download(this, item));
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
        if (video != null) {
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
