package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BackupImageView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Long videos: cards, categories by hashtag, search. */
public class VektorVideosActivity extends VektorFragment {

    private final ArrayList<VektorData.Item> items = new ArrayList<>();
    private LinearLayout chips, cards;
    private String query = "";
    private boolean loading;

    /** Set when this is one channel's page. */
    private final TLRPC.Chat channel;
    private boolean trend;
    private int topic = -1;
    private int shownAccent;

    public VektorVideosActivity() {
        channel = null;
        inTabs = true;
    }

    public VektorVideosActivity(TLRPC.Chat channel) {
        this.channel = channel;
    }

    @Override
    public View createView(Context context) {
        LinearLayout page = page(context, channel == null ? "Videolar" : channel.title);
        shownAccent = accent();
        if (channel != null) {
            cover(context, page);
            row(context, page, "Kanalni ochish / obuna bo'lish", v -> VektorActions.openChannel(this, channel.id));
        }

        EditText search = input(context, "Qidirish");
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s.toString().toLowerCase(Locale.ROOT);
                render(context);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        page.addView(search, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView scroll = new HorizontalScrollView(context) {
            @Override
            public boolean onTouchEvent(android.view.MotionEvent e) {
                getParent().requestDisallowInterceptTouchEvent(true);
                return super.onTouchEvent(e);
            }
        };
        chips = new LinearLayout(context);
        scroll.addView(chips);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        cards = column(context);
        page.addView(cards, new LinearLayout.LayoutParams(-1, -2));
        load(context, false);
        return fragmentView;
    }

    private void load(Context context, boolean force) {
        if (loading) {
            return;
        }
        loading = true;
        if (items.isEmpty()) {
            cards.removeAllViews();
            cards.addView(label(context, "Yuklanmoqda...", 15, HINT));
        }
        VektorData.Callback<ArrayList<VektorData.Item>> done = (list, error) -> {
            loading = false;
            items.clear();
            for (VektorData.Item i : list) {
                if (channel != null || !i.isShort()) {
                    items.add(i);
                }
            }
            renderChips(context);
            render(context);
            if (error != null) {
                toast("Yuklanmadi: " + error);
            }
        };
        if (channel == null) {
            VektorData.feed(currentAccount, force, done);
        } else {
            VektorData.channelVideos(currentAccount, channel, ChatObject.getPublicUsername(channel), false, done);
        }
    }

    @Override
    public void onBecomeFullyVisible() {
        super.onBecomeFullyVisible();
        if (cards != null && shownAccent != accent()) {
            shownAccent = accent();
            Context context = cards.getContext();
            titleView.setTextColor(shownAccent);
            renderChips(context);
            render(context);
        }
    }

    private void renderChips(Context context) {
        LinkedHashMap<String, Boolean> tags = new LinkedHashMap<>();
        Pattern p = Pattern.compile("#[\\p{L}\\p{N}_]+");
        for (VektorData.Item i : items) {
            Matcher m = p.matcher(i.caption());
            while (m.find() && tags.size() < 20) {
                tags.put(m.group().toLowerCase(Locale.ROOT), true);
            }
        }
        chips.removeAllViews();
        chip(context, "\u21BB Yana yuklash", () -> load(context, true));
        chip(context, "Hammasi", () -> {
            trend = false;
            topic = -1;
            query = "";
            render(context);
        });
        if (channel == null) {
            chip(context, "\uD83D\uDD25 Trend", () -> {
                trend = true;
                query = "";
                render(context);
            });
            chip(context, "\uD83D\uDCE2 Tavsiya kanallar", this::showChannels);
        }
        for (int i = 0; i < VektorData.TOPICS.length; i++) {
            int index = i;
            chip(context, VektorData.TOPICS[i], () -> {
                topic = index;
                trend = false;
                query = "";
                render(context);
            });
        }
        for (String tag : tags.keySet()) {
            chip(context, tag, () -> {
                topic = -1;
                query = tag;
                render(context);
            });
        }
    }

    private String chosen = "Hammasi";

    private void chip(Context context, String text, Runnable action) {
        boolean reload = text.startsWith("\u21BB") || text.endsWith("kanallar");
        TextView t = button(context, text, text.equals(chosen), v -> {
            if (!reload) {
                chosen = text;
                renderChips(context);
            }
            action.run();
        });
        t.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(10);
        chips.addView(t, lp);
    }

    private void render(Context context) {
        cards.removeAllViews();
        int shown = 0;
        ArrayList<VektorData.Item> ordered = new ArrayList<>(items);
        if (trend) {
            long week = System.currentTimeMillis() / 1000 - 7 * 24 * 3600;
            ArrayList<VektorData.Item> recent = new ArrayList<>();
            for (VektorData.Item i : ordered) {
                if (i.msg.messageOwner.date > week) {
                    recent.add(i);
                }
            }
            Collections.sort(recent, (a, b) -> b.msg.messageOwner.views - a.msg.messageOwner.views);
            ordered = recent;
        } else if (channel == null && VektorData.isPremium()) {
            // my feed: chosen topics first, the order inside stays by date
            Collections.sort(ordered, (a, b) -> (VektorData.likesTopic(b.topic()) ? 1 : 0) - (VektorData.likesTopic(a.topic()) ? 1 : 0));
        }
        for (VektorData.Item item : ordered) {
            if (topic >= 0 && item.topic() != topic) {
                continue;
            }
            if (query.length() > 0 && !(item.caption() + " " + item.chat.title).toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            cards.addView(card(context, item));
            if (++shown >= 100) {
                break;
            }
        }
        if (shown == 0) {
            TextView empty = label(context, items.isEmpty() ? "Video topilmadi. \"Yana yuklash\"ni bosing." : "Hech narsa topilmadi", 15, HINT);
            empty.setPadding(0, dp(24), 0, 0);
            cards.addView(empty);
        }
    }

    /** The top of a channel page: the owner's color and emoji. */
    private void cover(Context context, LinearLayout page) {
        LinearLayout box = column(context);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(dp(12), dp(16), dp(12), dp(16));
        box.setBackground(round(CARD, 18));
        page.addView(box, new LinearLayout.LayoutParams(-1, -2));
        box.addView(label(context, channel.title, 18, TEXT));
        String username = ChatObject.getPublicUsername(channel);
        if (username == null) {
            return;
        }
        VektorData.documents("channels", (list, error) -> {
            long ownerId = channel.creator ? VektorData.myId() : 0;
            for (org.json.JSONObject o : list) {
                if (o.optString("_id").equalsIgnoreCase(username)) {
                    try {
                        ownerId = Long.parseLong(o.optString("ownerId"));
                    } catch (Exception ignore) {
                    }
                }
            }
            long ownerIdFinal = ownerId;
            VektorData.look(ownerId, (look, e) -> {
                if (look.color != 0 || look.color2 != 0) {
                    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{look.color != 0 ? look.color : CARD, look.color2 != 0 ? look.color2 : CARD});
                    g.setCornerRadius(dp(18));
                    box.setBackground(g);
                }
                if (VektorEmoji.valid(look.emoji)) {
                    VektorEmoji emoji = new VektorEmoji(context, look.emoji);
                    long shown = ownerIdFinal;
                    emoji.setOnClickListener(v -> VektorEmoji.sheet(this, look.emoji, shown));
                    box.addView(emoji, 0, new LinearLayout.LayoutParams(VektorEmoji.widthFor(look.emoji, dp(96)), dp(96)));
                }
            });
        });
    }

    private void showChannels() {
        toast("Yuklanmoqda...");
        VektorData.connectedChannels(currentAccount, (list, error) -> {
            if (list.isEmpty()) {
                toast("Hali ulangan kanal yo'q");
                return;
            }
            CharSequence[] names = new CharSequence[list.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = (list.get(i).premium ? "\u2B50 " : "") + list.get(i).chat.title;
            }
            choose("Tavsiya kanallar", names, i -> VektorActions.channelPage(this, list.get(i).chat));
        });
    }

    private View card(Context context, VektorData.Item item) {
        LinearLayout card = column(context);
        android.graphics.drawable.GradientDrawable background = round(CARD, 20);
        background.setStroke(dp(1), soft());
        card.setBackground(background);
        card.setPadding(dp(8), dp(8), dp(8), dp(10));

        BackupImageView image = new BackupImageView(context);
        image.setRoundRadius(dp(10));
        TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(item.doc.thumbs, 800);
        if (size != null) {
            image.setImage(ImageLocation.getForDocument(size, item.doc), "400_225", (Drawable) null, item.msg);
        }
        int width = AndroidUtilities.displaySize.x - dp(44);
        android.widget.FrameLayout preview = new android.widget.FrameLayout(context);
        preview.addView(image, new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView length = label(context, VektorPlayerActivity.time(item.duration() * 1000L), 12, TEXT);
        length.setBackground(round(0xCC000000, 8));
        length.setPadding(dp(7), dp(2), dp(7), dp(2));
        android.widget.FrameLayout.LayoutParams lengthParams = new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.RIGHT | android.view.Gravity.BOTTOM);
        lengthParams.setMargins(0, 0, dp(8), dp(8));
        preview.addView(length, lengthParams);
        TextView play = label(context, "\u25B6", 18, TEXT);
        play.setGravity(android.view.Gravity.CENTER);
        play.setBackground(round(0x88000000, 26));
        preview.addView(play, new android.widget.FrameLayout.LayoutParams(dp(52), dp(52), android.view.Gravity.CENTER));
        card.addView(preview, new LinearLayout.LayoutParams(-1, width * 9 / 16));

        TextView title = label(context, (item.premium ? "\u2B50 " : "") + item.title(), 16, TEXT);
        title.setMaxLines(2);
        title.setPadding(dp(4), dp(8), 0, dp(2));
        card.addView(title);

        String date = new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(item.msg.messageOwner.date * 1000L));
        LinearLayout name = nameRow(context, item.chat.title, 13, TEXT, item.ownerId);
        name.setPadding(dp(4), 0, 0, 0);
        card.addView(name);
        TextView sub = label(context, item.msg.messageOwner.views + " ko'rish \u00B7 " + date, 13, HINT);
        sub.setPadding(dp(4), 0, 0, 0);
        card.addView(sub);

        card.setOnClickListener(v -> presentFragment(new VektorPlayerActivity(item)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }
}
