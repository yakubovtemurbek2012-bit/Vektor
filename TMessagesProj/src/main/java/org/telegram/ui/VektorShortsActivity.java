package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;
import java.util.Locale;

/** Short videos, one per screen. Swipe up and down. */
public class VektorShortsActivity extends VektorFragment {

    private final ArrayList<VektorData.Item> all = new ArrayList<>();
    private final ArrayList<VektorData.Item> items = new ArrayList<>();
    private int index;
    private VektorVideoView video;
    private TextView info, hint, heart;
    private LinearLayout owner;
    private long shownAt;
    private LinearLayout side;
    private boolean loading, visible, onScreen, fast;

    public VektorShortsActivity() {
        inTabs = true;
    }

    @Override
    public android.view.View createView(Context context) {
        FrameLayout root = new FrameLayout(context) {
            @Override
            public boolean onTouchEvent(MotionEvent e) {
                return true;
            }
        };
        initPadding(root);

        video = new VektorVideoView(context);
        video.listener = () -> show(index + 1, 1);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));

        GestureDetector gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (!video.hasPlayer() && current() != null) {
                    hint.setText("");
                    video.play(currentAccount, current(), 0);
                } else {
                    video.toggle();
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (current() != null) {
                    VektorActions.like(VektorShortsActivity.this, current());
                    animateHeart();
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                fast = true;
                video.setSpeed(2f);
            }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (Math.abs(vy) > Math.abs(vx) && Math.abs(vy) > dp(300)) {
                    show(index + (vy < 0 ? 1 : -1), vy < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
        video.setOnTouchListener((v, e) -> {
            gestures.onTouchEvent(e);
            if (fast && (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)) {
                fast = false;
                video.setSpeed(1f);
            }
            return true;
        });

        hint = label(context, "", 15, HINT);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(32), 0, dp(32), 0);
        // clickable only while there is nothing to show; otherwise touches reach the video
        hint.setOnClickListener(v -> load(true));
        root.addView(hint, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        heart = label(context, "\u2665", 96, 0xFFF43F5E);
        heart.setAlpha(0);
        root.addView(heart, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        info = label(context, "", 14, TEXT);
        info.setShadowLayer(dp(3), 0, 0, 0xFF000000);
        info.setMaxLines(4);
        info.setOnClickListener(v -> {
            if (current() != null) {
                VektorActions.channelPage(this, current().chat);
            }
        });
        FrameLayout.LayoutParams infoParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        infoParams.leftMargin = dp(14);
        infoParams.rightMargin = dp(80);
        infoParams.bottomMargin = dp(10);
        root.addView(info, infoParams);

        owner = new LinearLayout(context);
        FrameLayout.LayoutParams ownerParams = new FrameLayout.LayoutParams(-2, dp(44), Gravity.TOP | Gravity.LEFT);
        ownerParams.leftMargin = dp(14);
        ownerParams.topMargin = dp(8);
        root.addView(owner, ownerParams);

        side = column(context);
        sideButton(context, "\uD83D\uDC4D", "Like", () -> {
            VektorActions.like(this, current());
            animateHeart();
        });
        sideButton(context, "\uD83D\uDCAC", "Izoh", () -> VektorActions.comments(this, current()));
        sideButton(context, "\u2197\uFE0F", "Ulashish", () -> VektorActions.share(this, current()));
        sideButton(context, "\uD83D\uDD16", "Saqlash", () -> VektorActions.save(this, current()));
        sideButton(context, "\u2795", "Obuna", () -> VektorActions.subscribe(this, current()));
        sideButton(context, "\u22EF", "Yana", this::more);
        FrameLayout.LayoutParams sideParams = new FrameLayout.LayoutParams(dp(64), -2, Gravity.RIGHT | Gravity.BOTTOM);
        sideParams.rightMargin = dp(6);
        sideParams.bottomMargin = dp(10);
        root.addView(side, sideParams);

        TextView search = label(context, "", 22, TEXT);
        VektorIcon.set(search, "\uD83D\uDD0D", TEXT, false);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setOnClickListener(v -> ask("Qidirish yoki #heshtag", this::filter));
        root.addView(search, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT));

        fragmentView = root;
        load(false);
        return fragmentView;
    }

    private void sideButton(Context context, String icon, String name, Runnable action) {
        TextView t = label(context, "", 12, TEXT);
        VektorIcon.set(t, icon + "\n" + name, TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(dp(3), 0, 0, 0xFF000000);
        t.setPadding(0, dp(8), 0, dp(8));
        t.setTag("side");
        t.setOnClickListener(v -> {
            if (current() != null) {
                action.run();
            }
        });
        side.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    private void more() {
        VektorData.Item item = current();
        choose("Video", new CharSequence[]{"Qiziq emas", "Bu kanalni ko'rsatma", "Yuklab olish", "Ro'yxatga qo'shish", "Shikoyat qilish", "Yangilash", "Keyinroq ko'rish"}, i -> {
            if (i == 0 || i == 1) {
                VektorData.hide(i == 0 ? item.key() : "c" + item.chat.id);
                load(false);
            } else if (i == 2) {
                VektorActions.download(this, item);
            } else if (i == 3) {
                VektorActions.playlist(this, item);
            } else if (i == 4) {
                VektorActions.report(this, item);
            } else if (i == 5) {
                load(true);
            } else {
                VektorActions.later(this, item);
            }
        });
    }

    private void animateHeart() {
        heart.setAlpha(1f);
        heart.setScaleX(VektorData.isPremium() ? 0.3f : 0.8f);
        heart.setScaleY(VektorData.isPremium() ? 0.3f : 0.8f);
        heart.animate().alpha(0).scaleX(VektorData.isPremium() ? 2.4f : 1.3f).scaleY(VektorData.isPremium() ? 2.4f : 1.3f)
                .rotationBy(VektorData.isPremium() ? 360 : 0).setDuration(700).start();
    }

    private void load(boolean force) {
        if (loading) {
            return;
        }
        loading = true;
        all.clear();
        items.clear();
        index = -1;
        hint.setText("Yuklanmoqda...");
        VektorData.feed(currentAccount, force, this::merge);
    }

    /** Adds the Shorts that are new; starts playing when nothing was shown yet. */
    private void merge(ArrayList<VektorData.Item> list, String error) {
        loading = false;
        java.util.HashSet<String> have = new java.util.HashSet<>();
        for (VektorData.Item i : all) {
            have.add(i.key());
        }
        ArrayList<VektorData.Item> fresh = new ArrayList<>();
        for (VektorData.Item i : list) {
            if (i.isShort() && !have.contains(i.key())) {
                fresh.add(i);
            }
        }
        all.addAll(fresh);
        items.addAll(VektorData.mix(fresh));
        if (index >= 0) {
            return;
        }
        if (items.isEmpty()) {
            video.release();
            info.setText("");
            side.setVisibility(android.view.View.GONE);
            hint.setClickable(true);
            hint.setText(error != null ? "Yuklanmadi. Qayta urinish uchun bosing." : "Shorts topilmadi.\nBoshqa kanallarni ko'rish uchun bosing.");
        } else {
            hint.setText("");
            side.setVisibility(android.view.View.VISIBLE);
            show(0, 1);
        }
    }

    /** Near the end: bring videos from further channels. */
    private void appendMore() {
        if (loading) {
            return;
        }
        loading = true;
        VektorData.feed(currentAccount, true, this::merge);
    }

    /** Starts downloading the next Short before it is needed. */
    private void preload() {
        if (index + 1 < items.size() && !VektorData.saveTraffic()) {
            VektorData.Item next = items.get(index + 1);
            if (next.playDoc().size < 15 * 1024 * 1024) {
                org.telegram.messenger.FileLoader.getInstance(currentAccount).loadFile(next.playDoc(), next.msg, org.telegram.messenger.FileLoader.PRIORITY_LOW, 0);
            }
        }
    }

    private void filter(String q) {
        String query = q.toLowerCase(Locale.ROOT);
        ArrayList<VektorData.Item> found = new ArrayList<>();
        for (VektorData.Item i : all) {
            if ((i.caption() + " " + i.chat.title).toLowerCase(Locale.ROOT).contains(query)) {
                found.add(i);
            }
        }
        if (found.isEmpty()) {
            toast("Hech narsa topilmadi");
            return;
        }
        items.clear();
        items.addAll(found);
        index = -1;
        show(0, 1);
    }

    private VektorData.Item current() {
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    private void show(int i, int direction) {
        if (items.isEmpty()) {
            return;
        }
        if (i < 0) {
            return;
        }
        if (i >= items.size()) {
            i = 0;
        }
        countWatched();
        index = i;
        hint.setClickable(false);
        if (i >= items.size() - 3) {
            appendMore();
        }
        VektorData.Item item = items.get(i);
        info.setText((item.premium ? "\u2B50 Tavsiya\n" : "") + item.chat.title + "\n" + item.caption());
        countWatched();
        shownAt = visible ? android.os.SystemClock.elapsedRealtime() : 0;
        owner.removeAllViews();
        long shownOwner = item.ownerId;
        VektorData.look(shownOwner, (look, error) -> {
            if (current() == item && VektorEmoji.valid(look.emoji) && owner.getChildCount() == 0) {
                VektorEmoji e = new VektorEmoji(owner.getContext(), look.emoji);
                e.setOnClickListener(v -> VektorEmoji.sheet(this, look.emoji, shownOwner));
                owner.addView(e, new LinearLayout.LayoutParams(VektorEmoji.widthFor(look.emoji, dp(44)), dp(44)));
            }
        });
        video.setLoop(false);
        video.setTranslationY(direction * AndroidUtilities.displaySize.y / 3f);
        video.animate().translationY(0).setDuration(220).start();
        if (visible) {
            VektorData.addToList("history", item);
            int today = VektorData.countShort(true);
            if (today % 30 == 0) {
                toast("Bugun " + today + " ta Shorts ko'rdingiz. Biroz dam oling \uD83D\uDE42");
            }
            if (VektorData.saveTraffic()) {
                video.release();
                hint.setText("Trafik tejash: ko'rish uchun bosing");
            } else {
                hint.setText("");
                video.play(currentAccount, item, 0);
                preload();
            }
        } else {
            video.release();
        }
    }

    /** Adds the time spent on the Short just shown to the weekly report. */
    private void countWatched() {
        if (shownAt > 0 && current() != null) {
            VektorData.watched(current(), (int) Math.min(180, (android.os.SystemClock.elapsedRealtime() - shownAt) / 1000));
        }
        shownAt = 0;
    }

    private void appear() {
        if (visible) {
            return;
        }
        visible = true;
        if (video == null) {
            return;
        }
        for (int i = 0; i < side.getChildCount(); i++) {
            ((TextView) side.getChildAt(i)).setTextColor(accent());
        }
        if (video.hasPlayer()) {
            video.resume();
        } else if (current() != null && !VektorData.saveTraffic()) {
            video.play(currentAccount, current(), 0);
        } else {
            load(false);
        }
    }

    @Override
    public void onBecomeFullyVisible() {
        super.onBecomeFullyVisible();
        onScreen = true;
        appear();
    }

    @Override
    public void onBecomeFullyHidden() {
        super.onBecomeFullyHidden();
        onScreen = false;
        visible = false;
        countWatched();
        if (video != null) {
            video.pause();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (onScreen) {
            appear();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        visible = false;
        if (video != null) {
            video.pause();
        }
    }

    @Override
    public void onFragmentDestroy() {
        if (video != null) {
            video.release();
        }
        super.onFragmentDestroy();
    }
}
