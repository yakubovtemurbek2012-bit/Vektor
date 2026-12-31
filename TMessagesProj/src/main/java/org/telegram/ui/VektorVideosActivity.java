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
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.ui.Stories.recorder.StoryRecorder;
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
public class VektorVideosActivity extends VektorFragment implements NotificationCenter.NotificationCenterDelegate {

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

        if (channel == null) {
            HorizontalScrollView storyScroll = new HorizontalScrollView(context) {
                @Override
                public boolean onTouchEvent(android.view.MotionEvent e) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return super.onTouchEvent(e);
                }
            };
            storyScroll.setHorizontalScrollBarEnabled(false);
            stories = new LinearLayout(context);
            storyScroll.addView(stories);
            page.addView(storyScroll, 1, new LinearLayout.LayoutParams(-1, -2));
            renderStories(context);
        }

        cards = column(context);
        page.addView(cards, new LinearLayout.LayoutParams(-1, -2));
        load(context, false);
        return fragmentView;
    }

    // ---------- stories ----------

    private LinearLayout stories;

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.storiesUpdated);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.storiesReadUpdated);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.storiesUpdated);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.storiesReadUpdated);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (stories != null) {
            renderStories(stories.getContext());
        }
    }

    private void renderStories(Context context) {
        stories.removeAllViews();
        StoriesController controller = MessagesController.getInstance(currentAccount).getStoriesController();
        long me = UserConfig.getInstance(currentAccount).getClientUserId();
        boolean own = controller.hasSelfStories();
        stories.addView(story(context, me, "Hikoyam", own, own && controller.hasUnreadStories(me), () -> {
            if (controller.hasSelfStories()) {
                ArrayList<Long> ids = new ArrayList<>();
                ids.add(me);
                openStories(ids, 0);
            } else {
                record();
            }
        }));
        ArrayList<Long> ids = new ArrayList<>();
        for (TL_stories.PeerStories peer : controller.getDialogListStories()) {
            long id = DialogObject.getPeerDialogId(peer.peer);
            if (id != me) {
                ids.add(id);
            }
        }
        for (int i = 0; i < ids.size() && i < 60; i++) {
            long id = ids.get(i);
            int position = i;
            TLRPC.User user = id > 0 ? MessagesController.getInstance(currentAccount).getUser(id) : null;
            TLRPC.Chat chat = id < 0 ? MessagesController.getInstance(currentAccount).getChat(-id) : null;
            String name = user != null ? user.first_name : chat != null ? chat.title : "";
            stories.addView(story(context, id, name, true, controller.hasUnreadStories(id), () -> openStories(new ArrayList<>(ids), position)));
        }
    }

    private View story(Context context, long id, String name, boolean has, boolean unread, Runnable click) {
        LinearLayout cell = column(context);
        cell.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        android.widget.FrameLayout circle = new android.widget.FrameLayout(context);
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (has) {
            ring.setStroke(dp(2), unread ? accent() : 0xFF4A4456);
        }
        circle.setBackground(ring);
        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(27));
        TLObject peer = id > 0 ? MessagesController.getInstance(currentAccount).getUser(id) : MessagesController.getInstance(currentAccount).getChat(-id);
        if (peer != null) {
            AvatarDrawable drawable = new AvatarDrawable();
            drawable.setInfo(currentAccount, peer);
            avatar.setForUserOrChat(peer, drawable);
        }
        circle.addView(avatar, new android.widget.FrameLayout.LayoutParams(dp(54), dp(54), android.view.Gravity.CENTER));
        if (id == UserConfig.getInstance(currentAccount).getClientUserId()) {
            TextView plus = label(context, "+", 15, TEXT);
            plus.setGravity(android.view.Gravity.CENTER);
            plus.setIncludeFontPadding(false);
            plus.setBackground(round(accent(), 11));
            plus.setOnClickListener(v -> record());
            circle.addView(plus, new android.widget.FrameLayout.LayoutParams(dp(22), dp(22), android.view.Gravity.RIGHT | android.view.Gravity.BOTTOM));
        }
        cell.addView(circle, new LinearLayout.LayoutParams(dp(62), dp(62)));
        TextView title = label(context, name, 11, HINT);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(android.view.Gravity.CENTER);
        title.setPadding(0, dp(3), 0, 0);
        cell.addView(title, new LinearLayout.LayoutParams(-1, -2));
        cell.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(68), -2);
        lp.bottomMargin = dp(10);
        cell.setLayoutParams(lp);
        return cell;
    }

    private void openStories(ArrayList<Long> ids, int position) {
        getOrCreateStoryViewer().open(getParentActivity(), null, ids, position, null, null, null, false);
    }

    private void record() {
        StoryRecorder.getInstance(getParentActivity(), currentAccount).open(null);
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
        LinearLayout row = null;
        for (VektorData.Item item : ordered) {
            if (topic >= 0 && item.topic() != topic) {
                continue;
            }
            if (query.length() > 0 && !(item.caption() + " " + item.chat.title).toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            if (shown % 2 == 0) {
                row = new LinearLayout(context);
                cards.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            View card = card(context, item);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
            cell.topMargin = dp(8);
            cell.leftMargin = shown % 2 == 0 ? 0 : dp(8);
            row.addView(card, cell);
            if (++shown >= 100) {
                break;
            }
        }
        if (shown % 2 == 1) {
            row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
            ((LinearLayout.LayoutParams) row.getChildAt(1).getLayoutParams()).leftMargin = dp(8);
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
        android.graphics.drawable.GradientDrawable background = round(CARD, 14);
        background.setStroke(dp(1), soft());
        card.setBackground(background);
        card.setPadding(dp(5), dp(5), dp(5), dp(8));

        BackupImageView image = new BackupImageView(context);
        image.setRoundRadius(dp(10));
        TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(item.doc.thumbs, 800);
        if (size != null) {
            image.setImage(ImageLocation.getForDocument(size, item.doc), "400_225", (Drawable) null, item.msg);
        }
        int width = (AndroidUtilities.displaySize.x - dp(28 + 8)) / 2 - dp(10);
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
        play.setBackground(round(0x88000000, 18));
        preview.addView(play, new android.widget.FrameLayout.LayoutParams(dp(36), dp(36), android.view.Gravity.CENTER));
        card.addView(preview, new LinearLayout.LayoutParams(-1, width * 9 / 16));

        TextView title = label(context, (item.premium ? "\u2B50 " : "") + item.title(), 13, TEXT);
        title.setLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(dp(4), dp(8), 0, dp(2));
        card.addView(title);

        String date = new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(item.msg.messageOwner.date * 1000L));
        LinearLayout name = nameRow(context, item.chat.title, 12, TEXT, item.ownerId);
        name.setPadding(dp(4), 0, 0, 0);
        card.addView(name);
        TextView sub = label(context, item.msg.messageOwner.views + " ko'rish \u00B7 " + date, 11, HINT);
        sub.setSingleLine(true);
        sub.setPadding(dp(4), 0, 0, 0);
        card.addView(sub);

        card.setOnClickListener(v -> presentFragment(new VektorPlayerActivity(item)));
        return card;
    }
}
