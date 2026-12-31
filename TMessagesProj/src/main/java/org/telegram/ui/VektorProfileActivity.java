package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import org.telegram.ui.Stories.recorder.StoryRecorder;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.R;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ContactsController;
import android.widget.ImageView;
import android.view.ViewOutlineProvider;
import android.graphics.Outline;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/** The Vektor profile tab and its sub-pages. */
public class VektorProfileActivity extends VektorFragment implements NotificationCenter.NotificationCenterDelegate {

    public static final int MAIN = 0, PREMIUM = 1, NEWS = 2, CHANNELS = 3, LIST = 4, EMOJI = 5, FEED = 6, REPORT = 7, OFFLINE = 8, DESIGN = 9, MENU = 10;

    private final int mode;
    private final String listName, listTitle;
    private LinearLayout page;

    // the profile screen: whose it is, which tab is open and what it has loaded
    private long userId;
    private int tab;
    private LinearLayout content, tabs;
    private TextView bio, giftCount, balance;
    private ArrayList<VektorGifts.Received> gifts;
    private String giftsError;
    private StoriesController.StoriesList stories;
    private MessagesController.SavedMusicList music;
    private String shownLook = "";

    public VektorProfileActivity() {
        mode = MAIN;
        listName = null;
        listTitle = null;
        inTabs = true;
    }

    /** Somebody's profile; tab 0 stories, 1 music, 2 gifts. */
    public static VektorProfileActivity of(long userId, int tab) {
        VektorProfileActivity f = new VektorProfileActivity(MAIN, null, null);
        f.userId = userId;
        f.tab = tab;
        return f;
    }

    /** Telegram's profile of a person becomes the Vektor one; "Batafsil" asks for the old page. */
    public static org.telegram.ui.ActionBar.BaseFragment replace(org.telegram.ui.ActionBar.BaseFragment f) {
        if (!(f instanceof ProfileActivity)) {
            return f;
        }
        Bundle a = f.getArguments();
        if (a == null || a.getBoolean("vektor_full") || a.getBoolean("my_profile") || a.getBoolean("saved")
                || a.getBoolean("open_gifts") || a.containsKey("reportReactionMessageId") || a.getLong("chat_id") != 0
                || a.getLong("topic_id") != 0 || org.telegram.messenger.DialogObject.isEncryptedDialog(a.getLong("dialog_id"))) {
            return f;
        }
        long id = a.getLong("user_id");
        TLRPC.User user = id > 0 ? MessagesController.getInstance(f.getCurrentAccount()).getUser(id) : null;
        if (user == null || user.bot || user.deleted || id == 777000 || id == UserObject.VERIFY) {
            return f;
        }
        VektorProfileActivity profile = of(id, 0);
        profile.setCurrentAccount(f.getCurrentAccount());
        return profile;
    }

    private void write() {
        if (getParentLayout() != null) {
            java.util.List<org.telegram.ui.ActionBar.BaseFragment> stack = getParentLayout().getFragmentStack();
            if (stack.size() > 1) {
                org.telegram.ui.ActionBar.BaseFragment before = stack.get(stack.size() - 2);
                if (before instanceof ChatActivity && ((ChatActivity) before).getDialogId() == owner()) {
                    finishFragment();
                    return;
                }
            }
        }
        Bundle args = new Bundle();
        args.putLong("user_id", owner());
        presentFragment(new ChatActivity(args));
    }

    private void details() {
        Bundle args = new Bundle();
        args.putLong("user_id", owner());
        args.putBoolean("vektor_full", true);
        presentFragment(new ProfileActivity(args));
    }

    private long owner() {
        return userId != 0 ? userId : VektorData.myId();
    }

    private boolean mine() {
        return owner() == VektorData.myId();
    }

    private static final int[] EVENTS = {NotificationCenter.storiesListUpdated, NotificationCenter.musicListLoaded,
            NotificationCenter.userInfoDidLoad, NotificationCenter.messagePlayingDidStart,
            NotificationCenter.messagePlayingPlayStateChanged, NotificationCenter.messagePlayingDidReset};

    @Override
    public boolean onFragmentCreate() {
        for (int event : EVENTS) {
            NotificationCenter.getInstance(currentAccount).addObserver(this, event);
        }
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        for (int event : EVENTS) {
            NotificationCenter.getInstance(currentAccount).removeObserver(this, event);
        }
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (content == null) {
            return;
        }
        if (id == NotificationCenter.userInfoDidLoad) {
            showBio();
        } else if (id == NotificationCenter.storiesListUpdated) {
            if (tab == 0) {
                showTab(content.getContext());
            }
        } else if (tab == 1) {
            showTab(content.getContext());
        }
    }

    @Override
    public void onBecomeFullyVisible() {
        super.onBecomeFullyVisible();
        if (mode == MAIN && content != null && !shownLook.equals(lookKey())) {
            rebuild(content.getContext());
        }
    }

    private String lookKey() {
        VektorData.Look l = VektorData.myLook();
        return accent() + " " + l.emoji + " " + l.color + " " + l.color2 + " " + l.frame + " " + VektorData.isPremium();
    }

    private VektorProfileActivity(int mode, String listName, String listTitle) {
        this.mode = mode;
        this.listName = listName;
        this.listTitle = listTitle;
    }

    public static VektorProfileActivity premiumPage() {
        return new VektorProfileActivity(PREMIUM, null, null);
    }

    private void open(int mode) {
        presentFragment(new VektorProfileActivity(mode, null, null));
    }

    private void openList(String name, String title) {
        presentFragment(new VektorProfileActivity(LIST, name, title));
    }

    @Override
    public View createView(Context context) {
        String title = mode == PREMIUM ? "Vektor Premium" : mode == NEWS ? "Yangiliklar" : mode == CHANNELS ? "Kanallarim" : mode == LIST ? listTitle
                : mode == DESIGN ? "Profil dizayni" : mode == MENU ? "Menyu" : mode == EMOJI ? "Vektor belgilari" : mode == FEED ? "Mening lentam" : mode == REPORT ? "Haftalik hisobot" : mode == OFFLINE ? "Oflayn to'plam" : "Profil";
        page = page(context, title);
        if (mode == MAIN) {
            rebuild(context);
        } else if (mode == MENU) {
            buildMenu(context);
        } else if (mode == PREMIUM) {
            buildPremium(context);
        } else if (mode == NEWS) {
            buildNews(context);
        } else if (mode == CHANNELS) {
            buildChannels(context);
        } else if (mode == EMOJI) {
            buildEmoji(context);
        } else if (mode == DESIGN) {
            buildDesign(context);
        } else if (mode == FEED) {
            buildFeed(context);
        } else if (mode == REPORT) {
            buildReport(context);
        } else if (mode == OFFLINE) {
            buildOffline(context);
        } else {
            buildList(context);
        }
        return fragmentView;
    }

    private void rebuild(Context context) {
        shownLook = lookKey();
        page.removeAllViews();
        long id = owner();
        TLRPC.User user = mine() ? UserConfig.getInstance(currentAccount).getCurrentUser() : MessagesController.getInstance(currentAccount).getUser(id);
        String name = user == null ? "Foydalanuvchi" : ContactsController.formatName(user.first_name, user.last_name);

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (!inTabs) {
            View back = corner(context, R.drawable.ic_ab_back, "Orqaga", v -> finishFragment());
            top.addView(back);
        }
        top.addView(VektorArt.image(context, "b/5"), new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView logo = label(context, "Vektor", 21, TEXT);
        logo.setTypeface(AndroidUtilities.bold());
        logo.setPadding(dp(8), 0, 0, 0);
        top.addView(logo, new LinearLayout.LayoutParams(0, -2, 1));
        if (mine()) {
            top.addView(corner(context, R.drawable.msg_notifications, "Yangiliklar", v -> open(NEWS)));
            top.addView(corner(context, R.drawable.msg_settings, "Menyu", v -> open(MENU)));
        }
        page.addView(top, new LinearLayout.LayoutParams(-1, dp(44)));

        head(context, user, name, id);

        if (!mine()) {
            LinearLayout actions = new LinearLayout(context);
            actions.addView(button(context, "Xabar yozish", true, v -> write()), cardParams(false));
            actions.addView(button(context, "Batafsil", false, v -> details()), cardParams(true));
            LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, dp(44));
            actionsParams.topMargin = dp(12);
            page.addView(actions, actionsParams);
        }

        LinearLayout cards = new LinearLayout(context);
        giftCount = label(context, gifts == null ? "..." : gifts.size() + " ta", 13, HINT);
        if (mine()) {
            balance = label(context, "...", 18, TEXT);
            balance.setTypeface(AndroidUtilities.bold());
            cards.addView(card(context, "coin", balance, label(context, "Tanga", 13, HINT), v -> VektorGifts.topUp(this)), cardParams(false));
            VektorData.document("wallets/" + id, (doc, error) -> balance.setText(error != null ? "-" : doc.optString("coins", "0")));
        }
        TextView giftsTitle = label(context, "Sovg'alar", 16, TEXT);
        giftsTitle.setTypeface(AndroidUtilities.bold());
        cards.addView(card(context, "g/1", giftsTitle, giftCount, v -> select(context, 2)), cardParams(mine()));
        if (!mine()) {
            TextView send = label(context, "Yuborish", 16, TEXT);
            send.setTypeface(AndroidUtilities.bold());
            cards.addView(card(context, "g/0", send, label(context, "Sovg'a", 13, HINT), v -> VektorGifts.sheet(this, id, name)), cardParams(true));
        }
        LinearLayout.LayoutParams cardsParams = new LinearLayout.LayoutParams(-1, dp(72));
        cardsParams.topMargin = dp(14);
        page.addView(cards, cardsParams);

        tabs = new LinearLayout(context);
        tabs.setBackground(round(CARD, 16));
        LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(-1, dp(48));
        tabsParams.topMargin = dp(12);
        page.addView(tabs, tabsParams);
        content = column(context);
        page.addView(content, new LinearLayout.LayoutParams(-1, -2));
        select(context, tab);

        VektorData.document("gifts/" + id, (doc, error) -> {
            giftsError = error != null && !error.contains("404") ? error : null;
            gifts = VektorGifts.parse(doc.optString("list"));
            giftCount.setText(gifts.size() + " ta");
            if (tab == 2) {
                showTab(context);
            }
        });
        if (mine()) {
            VektorData.refreshPremium(null);
        }
    }

    private View corner(Context context, int icon, String name, View.OnClickListener click) {
        ImageView view = new ImageView(context);
        view.setImageResource(icon);
        view.setColorFilter(TEXT);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setContentDescription(name);
        view.setOnClickListener(click);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        return view;
    }

    private void head(Context context, TLRPC.User user, String name, long id) {
        FrameLayout head = new FrameLayout(context);
        ImageView cover = VektorArt.image(context, "cover");
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setClipToOutline(true);
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(22));
            }
        });
        head.addView(cover, new FrameLayout.LayoutParams(-1, dp(180)));

        FrameLayout ring = new FrameLayout(context);
        ring.setBackground(frame(0, true));
        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(55));
        if (user != null) {
            avatar.setForUserOrChat(user, new AvatarDrawable(user));
        }
        ring.addView(avatar, new FrameLayout.LayoutParams(dp(110), dp(110), Gravity.CENTER));
        head.addView(ring, new FrameLayout.LayoutParams(dp(118), dp(118), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        page.addView(head, new LinearLayout.LayoutParams(-1, dp(214)));

        LinearLayout nameLine = new LinearLayout(context);
        nameLine.setGravity(Gravity.CENTER);
        TextView title = label(context, name, 26, TEXT);
        title.setTypeface(AndroidUtilities.bold());
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setMaxWidth(AndroidUtilities.displaySize.x - dp(120));
        nameLine.addView(title);
        nameLine.setPadding(0, dp(8), 0, 0);
        page.addView(nameLine, new LinearLayout.LayoutParams(-1, -2));
        VektorData.look(id, (look, error) -> {
            if (VektorEmoji.valid(look.emoji)) {
                VektorEmoji badge = new VektorEmoji(context, look.emoji);
                badge.setOnClickListener(v -> {
                    if (mine()) {
                        open(EMOJI);
                    } else {
                        VektorEmoji.sheet(this, look.emoji, id);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(VektorEmoji.widthFor(look.emoji, dp(32)), dp(32));
                lp.leftMargin = dp(6);
                nameLine.addView(badge, lp);
            }
            // Premium decoration: the owner's own colors and avatar ring
            if (look.color != 0 || look.color2 != 0) {
                cover.setImageDrawable(cover(look, 22));
                cover.setScaleType(ImageView.ScaleType.FIT_XY);
            }
            if (look.frame != 0) {
                ring.setBackground(frame(look.frame, true));
            }
        });

        String username = user == null ? null : UserObject.getPublicUsername(user);
        TextView handle = label(context, username != null ? "@" + username : "ID: " + id, 15, HINT);
        handle.setGravity(Gravity.CENTER);
        handle.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(username != null ? "@" + username : String.valueOf(id));
            toast("Nusxalandi");
        });
        page.addView(handle);

        bio = label(context, "", 15, TEXT);
        bio.setGravity(Gravity.CENTER);
        bio.setPadding(dp(16), dp(6), dp(16), 0);
        page.addView(bio);
        showBio();
        if (user != null) {
            MessagesController.getInstance(currentAccount).loadFullUser(user, classGuid, false);
        }

        TextView online = label(context, "", 13, 0xFF9BE08A);
        online.setGravity(Gravity.CENTER);
        online.setPadding(0, dp(6), 0, 0);
        online.setText(mine() ? "\u25CF  Onlayn" : user == null ? "" : LocaleController.formatUserStatus(currentAccount, user));
        page.addView(online);
    }

    private void showBio() {
        TLRPC.UserFull full = MessagesController.getInstance(currentAccount).getUserFull(owner());
        String about = full == null ? null : full.about;
        if (bio != null) {
            bio.setText(about);
            bio.setVisibility(about == null || about.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    private LinearLayout.LayoutParams cardParams(boolean second) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.leftMargin = second ? dp(8) : 0;
        return lp;
    }

    private View card(Context context, String picture, TextView title, TextView subtitle, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(12), 0, dp(8), 0);
        card.addView(VektorArt.image(context, picture), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = column(context);
        texts.setPadding(dp(10), 0, 0, 0);
        title.setSingleLine(true);
        subtitle.setSingleLine(true);
        texts.addView(title);
        texts.addView(subtitle);
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        card.setOnClickListener(click);
        return card;
    }

    private void select(Context context, int index) {
        tab = index;
        tabs.removeAllViews();
        String[] names = {"Hikoyalar", "Musiqa", "Sovg'alar"};
        for (int i = 0; i < names.length; i++) {
            int which = i;
            LinearLayout cell = column(context);
            cell.setGravity(Gravity.CENTER);
            TextView t = label(context, names[i], 15, i == tab ? TEXT : HINT);
            t.setTypeface(AndroidUtilities.bold());
            t.setGravity(Gravity.CENTER);
            cell.addView(t, new LinearLayout.LayoutParams(-1, 0, 1));
            View line = new View(context);
            line.setBackground(round(i == tab ? accent() : 0, 2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(3));
            cell.addView(line, lp);
            cell.setOnClickListener(v -> select(context, which));
            tabs.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
        showTab(context);
    }

    private void showTab(Context context) {
        content.removeAllViews();
        if (tab == 0) {
            showStories(context);
        } else if (tab == 1) {
            showMusic(context);
        } else {
            showGifts(context);
        }
    }

    private void empty(Context context, String text) {
        TextView t = label(context, text, 14, HINT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(28), dp(10), dp(12));
        content.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Puts views into rows of three. */
    private void grid(Context context, ArrayList<View> cells, int height) {
        LinearLayout row = null;
        for (int i = 0; i < cells.size() || i % 3 != 0; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(context);
                content.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height, 1);
            lp.setMargins(dp(3), dp(6), dp(3), 0);
            row.addView(i < cells.size() ? cells.get(i) : new View(context), lp);
        }
    }

    // ---------- stories kept on the profile ----------

    private void showStories(Context context) {
        if (stories == null) {
            stories = MessagesController.getInstance(currentAccount).getStoriesController()
                    .getStoriesList(owner(), StoriesController.StoriesList.TYPE_PINNED);
            stories.load(false, 30);
        }
        if (mine()) {
            row(context, content, "\u2795 Hikoya joylash", v -> StoryRecorder.getInstance(getParentActivity(), currentAccount).open(null));
        }
        ArrayList<View> cells = new ArrayList<>();
        for (MessageObject message : new ArrayList<>(stories.messageObjects)) {
            TL_stories.StoryItem item = message.storyItem;
            if (item != null) {
                cells.add(storyCell(context, item));
            }
        }
        if (cells.isEmpty()) {
            empty(context, stories.isLoading() ? "Yuklanmoqda..." : mine()
                    ? "Profilga qo'yilgan hikoyalar shu yerda ko'rinadi" : "Profilda hikoya yo'q");
        } else {
            grid(context, cells, dp(180));
        }
    }

    private View storyCell(Context context, TL_stories.StoryItem item) {
        FrameLayout cell = new FrameLayout(context);
        cell.setBackground(round(CARD, 14));
        BackupImageView picture = new BackupImageView(context);
        picture.setRoundRadius(dp(14));
        TLRPC.MessageMedia media = item.media;
        if (media != null && media.photo != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, 320);
            picture.setImage(ImageLocation.getForPhoto(size, media.photo), "120_180", (android.graphics.drawable.Drawable) null, item);
        } else if (media != null && media.document != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(media.document.thumbs, 320);
            picture.setImage(ImageLocation.getForDocument(size, media.document), "120_180", (android.graphics.drawable.Drawable) null, item);
        }
        cell.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout age = new LinearLayout(context);
        age.setGravity(Gravity.CENTER_VERTICAL);
        age.setBackground(round(0x99000000, 14));
        age.setPadding(dp(5), dp(3), dp(8), dp(3));
        View circle = new View(context);
        android.graphics.drawable.GradientDrawable ringShape = new android.graphics.drawable.GradientDrawable();
        ringShape.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        ringShape.setStroke(dp(2), accent());
        circle.setBackground(ringShape);
        age.addView(circle, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView date = label(context, age(item.date), 11, TEXT);
        date.setPadding(dp(5), 0, 0, 0);
        age.addView(date);
        FrameLayout.LayoutParams dateParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
        dateParams.setMargins(dp(6), dp(6), 0, 0);
        cell.addView(age, dateParams);
        if (item.views != null) {
            TextView views = label(context, "\uD83D\uDC41 " + LocaleController.formatShortNumber(item.views.views_count, null), 12, TEXT);
            views.setShadowLayer(dp(3), 0, 0, 0xFF000000);
            FrameLayout.LayoutParams viewsParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
            viewsParams.setMargins(dp(8), 0, 0, dp(6));
            cell.addView(views, viewsParams);
        }
        cell.setOnClickListener(v -> getOrCreateStoryViewer().open(getParentActivity(), item.id, stories, null));
        return cell;
    }

    private static String age(int date) {
        long seconds = Math.max(0, System.currentTimeMillis() / 1000 - date);
        if (seconds < 3600) {
            return Math.max(1, seconds / 60) + " daqiqa";
        }
        if (seconds < 86400) {
            return seconds / 3600 + " soat";
        }
        if (seconds < 30 * 86400) {
            return seconds / 86400 + " kun";
        }
        return new SimpleDateFormat("dd.MM.yy", Locale.US).format(new Date(date * 1000L));
    }

    // ---------- music kept on the profile ----------

    private void showMusic(Context context) {
        if (music == null) {
            music = new MessagesController.SavedMusicList(currentAccount, owner());
            music.load();
        }
        for (MessageObject message : music.list) {
            content.addView(song(context, message));
        }
        if (music.list.isEmpty()) {
            empty(context, music.loading ? "Yuklanmoqda..." : "Profilda musiqa yo'q");
        }
        if (mine()) {
            row(context, content, "\uD83C\uDFB5 Musiqa qo'shish", v -> {
                toast("Qo'shiqni shu yerga yuboring, keyin uni bosib ijro eting va pleyerdagi \u22EE menyudan profilga qo'shing");
                Bundle args = new Bundle();
                args.putLong("user_id", VektorData.myId());
                presentFragment(new ChatActivity(args));
            });
        }
    }

    private View song(Context context, MessageObject message) {
        boolean playing = MediaController.getInstance().isPlayingMessage(message) && !MediaController.getInstance().isMessagePaused();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(CARD, 16));
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        TextView note = label(context, "\u266B", 22, TEXT);
        note.setGravity(Gravity.CENTER);
        note.setBackground(round(soft(), 12));
        row.addView(note, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = column(context);
        texts.setPadding(dp(12), 0, dp(8), 0);
        TextView title = label(context, message.getMusicTitle(), 15, playing ? accent() : TEXT);
        title.setTypeface(AndroidUtilities.bold());
        title.setSingleLine(true);
        TextView author = label(context, message.getMusicAuthor(), 13, HINT);
        author.setSingleLine(true);
        texts.addView(title);
        texts.addView(author);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(label(context, AndroidUtilities.formatShortDuration((int) message.getDuration()), 13, HINT));
        TextView play = label(context, playing ? "\u275A\u275A" : "\u25B6", 15, TEXT);
        play.setGravity(Gravity.CENTER);
        play.setBackground(round(playing ? accent() : 0x22FFFFFF, 20));
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(dp(40), dp(40));
        playParams.leftMargin = dp(10);
        row.addView(play, playParams);
        row.setOnClickListener(v -> {
            MediaController player = MediaController.getInstance();
            if (player.isPlayingMessage(message) && !player.isMessagePaused()) {
                player.pauseMessage(message);
            } else if (player.isPlayingMessage(message)) {
                player.playMessage(message);
            } else {
                player.setPlaylist(new ArrayList<>(music.list), message, 0, false, null);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    // ---------- received gifts, visible to everyone ----------

    private void showGifts(Context context) {
        if (gifts == null || gifts.isEmpty()) {
            empty(context, gifts == null ? "Yuklanmoqda..." : giftsError != null ? "Yuklanmadi" : "Hali sovg'a yo'q");
            return;
        }
        long id = owner();
        TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(id);
        String name = user == null ? "Foydalanuvchi" : user.first_name;
        ArrayList<View> cells = new ArrayList<>();
        for (VektorGifts.Received gift : gifts) {
            LinearLayout cell = column(context);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(round(CARD, 16));
            cell.addView(VektorArt.image(context, "g/" + gift.gift), new LinearLayout.LayoutParams(dp(78), dp(78)));
            LinearLayout from = new LinearLayout(context);
            from.setGravity(Gravity.CENTER);
            from.setPadding(dp(6), dp(6), dp(6), 0);
            from.addView(VektorGifts.avatar(context, gift.fromId, gift.from, 20), new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView who = label(context, gift.from.length() > 0 ? gift.from : "Kimdir", 12, TEXT);
            who.setSingleLine(true);
            who.setEllipsize(android.text.TextUtils.TruncateAt.END);
            who.setPadding(dp(5), 0, 0, 0);
            from.addView(who);
            cell.addView(from);
            cell.setOnClickListener(v -> VektorGifts.detail(this, gift, id, name));
            cells.add(cell);
        }
        grid(context, cells, dp(122));
    }

    // ---------- the menu behind the gear ----------

    private void buildMenu(Context context) {
        row(context, page, "\u2795 Video joylash", v -> presentFragment(new VektorUploadActivity()));
        row(context, page, "\uD83D\uDCE2 Kanallarim, kanal ulash va statistika", v -> open(CHANNELS));
        row(context, page, "\uD83D\uDD16 Saqlanganlar", v -> openList("saved", "Saqlanganlar"));
        row(context, page, "\u23F3 Keyinroq ko'rish", v -> openList("later", "Keyinroq ko'rish"));
        row(context, page, "\uD83D\uDD52 Tarix", v -> openList("history", "Tarix"));
        row(context, page, "\uD83D\uDCC2 Ro'yxatlar (playlist)", v -> {
            ArrayList<String> names = VektorData.playlists();
            if (names.isEmpty()) {
                toast("Hali ro'yxat yo'q. Video ostidan qo'shing.");
                return;
            }
            choose("Ro'yxatlar", names.toArray(new CharSequence[0]), i -> openList("pl_" + names.get(i), names.get(i)));
        });
        row(context, page, "\uD83D\uDC8E Vektor Premium", v -> open(PREMIUM));
        row(context, page, "\u2B50 Telegram Premium", v -> presentFragment(new PremiumPreviewFragment("settings")));
        row(context, page, "\uD83D\uDCF0 Yangiliklar va tabriklar", v -> open(NEWS));
        row(context, page, "\uD83C\uDFA8 Rang tanlash", v -> pickColor());
        row(context, page, "\uD83D\uDE0E Vektor belgisi (100 ta)", v -> open(EMOJI));
        row(context, page, "\uD83D\uDDBC Profil dizayni (Premium)", v -> open(DESIGN));
        row(context, page, "\uD83C\uDF81 Sovg'alarim", v -> presentFragment(of(VektorData.myId(), 2)));
        row(context, page, "\uD83C\uDFAF Mening lentam (Premium)", v -> open(FEED));
        row(context, page, "\uD83D\uDCCA Haftalik hisobot (Premium)", v -> open(REPORT));
        row(context, page, "\uD83D\uDCE5 Oflayn to'plam", v -> open(OFFLINE));
        toggle(context, "saver", false, "\uD83D\uDCF6 Trafik tejash");
        toggle(context, "known_only", false, "\uD83D\uDEE1 Faqat obuna va ulangan kanallar");
        toggle(context, "background", true, "\uD83C\uDFA7 Fonda ovoz (Premium)");
        row(context, page, "\u23F1 Bugun ko'rilgan Shorts: " + VektorData.countShort(false), null);
        row(context, page, "\uD83D\uDC64 Akkaunt profilim", v -> {
            Bundle args = new Bundle();
            args.putLong("user_id", VektorData.myId());
            args.putBoolean("my_profile", true);
            presentFragment(new ProfileActivity(args));
        });
        row(context, page, "\uD83D\uDCD2 Kontaktlar", v -> {
            Bundle args = new Bundle();
            args.putBoolean("needPhonebook", true);
            presentFragment(new ContactsActivity(args));
        });
        row(context, page, "\u2699\uFE0F Sozlamalar", v -> presentFragment(new SettingsActivity(new Bundle())));
    }

    private void toggle(Context context, String key, boolean byDefault, String name) {
        TextView t = row(context, page, "", null);
        Runnable update = () -> VektorIcon.set(t, name + ": " + (VektorData.prefs().getBoolean(key, byDefault) ? "yoqilgan" : "o'chiq"), accent(), false);
        update.run();
        t.setOnClickListener(v -> {
            VektorData.prefs().edit().putBoolean(key, !VektorData.prefs().getBoolean(key, byDefault)).apply();
            update.run();
            if ("known_only".equals(key)) {
                VektorData.forgetFeed();
            }
        });
    }

    private void copyId() {
        AndroidUtilities.addToClipboard(String.valueOf(VektorData.myId()));
        toast("ID nusxalandi");
    }

    private static final int[] COLORS = {0xFFA855F7, 0xFF3B82F6, 0xFF16A34A, 0xFFDC2626, 0xFFEA580C, 0xFF06B6D4, 0xFF6366F1, 0xFF84CC16,
            0xFFEC4899, 0xFFB8860B, 0xFF0D9488, 0xFF7C3AED, 0xFF1D4ED8, 0xFF065F46, 0xFF9F1239, 0xFFC2410C, 0xFF475569, 0xFF92400E, 0xFFDB2777, 0xFF0F766E};
    private static final String[] COLOR_NAMES = {"Binafsha", "Ko'k", "Yashil", "Qizil", "To'q sariq", "Moviy", "Indigo", "Och yashil",
            "Pushti", "Oltin", "Feruza", "To'q binafsha", "To'q ko'k", "Zumrad", "Anor rang", "G'isht rang", "Kulrang", "Jigarrang", "Malina", "Dengiz rang"};
    private static final int FREE_COLORS = 8;

    private static android.graphics.drawable.GradientDrawable cover(VektorData.Look look, int radius) {
        int a = look.color != 0 ? look.color : CARD;
        int b = look.color2 != 0 ? look.color2 : CARD;
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{a, b});
        g.setCornerRadius(dp(radius));
        return g;
    }

    /** The ring around the avatar. */
    private static android.graphics.drawable.GradientDrawable frame(int style, boolean premium) {
        int[][] styles = {{premium ? 0xFFFFC53D : CARD, premium ? 0xFFFFC53D : CARD}, {0xFFFFF3C4, 0xFF8C6415}, {0xFFFFFFFF, 0xFF5B6472},
                {0xFF22D3EE, 0xFFA855F7}, {0xFFFDE047, 0xFFDC2626}, {0xFF4ADE80, 0xFF1D4ED8}};
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, styles[Math.max(0, Math.min(style, styles.length - 1))]);
        g.setCornerRadius(dp(48));
        return g;
    }

    private void buildDesign(Context context) {
        page.addView(label(context, "Profilingiz va kanal sahifangiz bezagi. Boshqalarga ham ko'rinadi.", 14, HINT));
        row(context, page, "\uD83C\uDFA8 Fonning birinchi rangi", v -> design(0));
        row(context, page, "\uD83C\uDFA8 Fonning ikkinchi rangi (gradient)", v -> design(1));
        row(context, page, "\uD83D\uDC64 Avatar ramkasi", v -> design(2));
        row(context, page, "\u21BB Oddiy holatga qaytarish", v -> design(3));
    }

    /** With a server the account is confirmed once before anything is saved. */
    private void secured(Runnable then) {
        if (VektorServer.configured()) {
            VektorServer.login(this, then);
        } else {
            then.run();
        }
    }

    private void design(int part) {
        secured(() -> designNow(part));
    }

    private void designNow(int part) {
        if (!VektorData.isPremium()) {
            toast("Profil dizayni Vektor Premium'da");
            return;
        }
        VektorData.Look look = VektorData.myLook();
        VektorData.Callback<Boolean> saved = (ok, error) -> toast(ok ? "Saqlandi" : "Telefonda saqlandi, serverga yuborilmadi: " + error);
        if (part == 3) {
            look.color = look.color2 = look.frame = 0;
            VektorData.saveLook(look, saved);
        } else if (part == 2) {
            choose("Avatar ramkasi", new CharSequence[]{"Oddiy", "Oltin", "Kumush", "Neon", "Olov", "Shimol yog'dusi"}, i -> {
                look.frame = i;
                VektorData.saveLook(look, saved);
            });
        } else {
            pickAny(part == 0 ? "Birinchi rang" : "Ikkinchi rang", color -> {
                if (part == 0) {
                    look.color = color;
                } else {
                    look.color2 = color;
                }
                VektorData.saveLook(look, saved);
            });
        }
    }

    private interface ColorChoice {
        void pick(int color);
    }

    /** The ready colors, and any other color for Premium. */
    private void pickAny(String title, ColorChoice done) {
        CharSequence[] names = new CharSequence[COLOR_NAMES.length + 1];
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            android.text.SpannableString s = new android.text.SpannableString("\u25CF  " + COLOR_NAMES[i] + (i >= FREE_COLORS && !VektorData.isPremium() ? "  (Premium)" : ""));
            s.setSpan(new android.text.style.ForegroundColorSpan(COLORS[i]), 0, 1, 0);
            names[i] = s;
        }
        names[COLOR_NAMES.length] = "O'zim tanlayman (Premium)";
        choose(title, names, i -> {
            if (i >= FREE_COLORS && !VektorData.isPremium()) {
                toast("Bu rang Vektor Premium'da");
            } else if (i < COLOR_NAMES.length) {
                done.pick(COLORS[i]);
            } else {
                mixColor(title, done);
            }
        });
    }

    private void mixColor(String title, ColorChoice done) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        LinearLayout box = column(context);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        View sample = new View(context);
        box.addView(sample, new LinearLayout.LayoutParams(-1, dp(56)));
        int[] rgb = {168, 85, 247};
        Runnable paint = () -> sample.setBackground(round(0xFF000000 | rgb[0] << 16 | rgb[1] << 8 | rgb[2], 12));
        paint.run();
        int[] tints = {0xFFEF4444, 0xFF22C55E, 0xFF3B82F6};
        for (int k = 0; k < 3; k++) {
            int channel = k;
            android.widget.SeekBar bar = new android.widget.SeekBar(context);
            bar.setMax(255);
            bar.setProgress(rgb[k]);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(tints[k]));
            bar.setThumbTintList(android.content.res.ColorStateList.valueOf(tints[k]));
            bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                    rgb[channel] = progress;
                    paint.run();
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                }
            });
            box.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));
        }
        showDialog(new android.app.AlertDialog.Builder(context, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Tanlash", (d, w) -> done.pick(0xFF000000 | rgb[0] << 16 | rgb[1] << 8 | rgb[2]))
                .setNegativeButton("Bekor", null)
                .create());
    }

    private void buildEmoji(Context context) {
        page.addView(label(context, "Birinchi " + VektorEmoji.FREE + " tasi tekin, qolganlari Vektor Premium'da. Belgi ismingiz va kanalingiz yonida hamma Vektor foydalanuvchilariga ko'rinadi.", 14, HINT));
        row(context, page, "\u2716 Belgisiz qolish", v -> chooseBadge(-1));
        section(context, "Belgilar");
        grid(context, 0, VektorEmojiData.PICTURES, 4);
        section(context, "Yozuvli belgilar");
        grid(context, VektorEmojiData.PICTURES, VektorEmojiData.COUNT, 2);
    }

    private void section(Context context, String name) {
        TextView t = label(context, name, 17, TEXT);
        t.setPadding(0, dp(16), 0, 0);
        page.addView(t);
    }

    private void grid(Context context, int from, int to, int columns) {
        LinearLayout line = null;
        boolean premium = VektorData.isPremium();
        for (int i = from; i < to; i++) {
            if ((i - from) % columns == 0) {
                line = new LinearLayout(context);
                page.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            int id = i;
            FrameLayout cell = new FrameLayout(context);
            cell.setBackground(round(id == VektorData.myEmoji() ? soft() : CARD, 16));
            int height = VektorEmoji.isWord(id) ? dp(46) : dp(60);
            cell.addView(new VektorEmoji(context, id), new FrameLayout.LayoutParams(VektorEmoji.widthFor(id, height), height, Gravity.CENTER));
            if (id >= VektorEmoji.FREE && !premium) {
                TextView lock = label(context, "", 10, HINT);
                VektorIcon.set(lock, "\uD83D\uDD12", HINT, false);
                cell.addView(lock, new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT | Gravity.BOTTOM));
            }
            cell.setOnClickListener(v -> chooseBadge(id));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(columns == 4 ? 80 : 62), 1);
            lp.setMargins(dp(4), dp(8), dp(4), 0);
            line.addView(cell, lp);
        }
    }

    private void chooseBadge(int id) {
        secured(() -> chooseBadgeNow(id));
    }

    private void chooseBadgeNow(int id) {
        if (id >= VektorEmoji.FREE && !VektorData.isPremium()) {
            toast(VektorEmoji.name(id) + " \u2014 Vektor Premium'da");
            return;
        }
        VektorData.Look look = VektorData.myLook();
        look.emoji = id;
        VektorData.saveLook(look, (ok, error) -> toast(ok ? "Saqlandi" : "Telefonda saqlandi, serverga yuborilmadi: " + error));
        finishFragment();
    }

    private void buildFeed(Context context) {
        if (!VektorData.isPremium()) {
            page.addView(label(context, "Qiziqqan mavzularingizni tanlab, ularni lentada birinchi ko'rish Vektor Premium'da.", 15, HINT));
            row(context, page, "Vektor Premium", v -> open(PREMIUM));
            return;
        }
        page.addView(label(context, "Tanlangan mavzular lentada birinchi chiqadi.", 14, HINT));
        for (int i = 0; i < VektorData.TOPICS.length; i++) {
            toggle(context, "like_topic" + i, false, VektorData.TOPICS[i]);
        }
    }

    private void buildReport(Context context) {
        if (!VektorData.isPremium()) {
            page.addView(label(context, "Haftada qancha va nima ko'rganingizni bilish Vektor Premium'da.", 15, HINT));
            row(context, page, "Vektor Premium", v -> open(PREMIUM));
            return;
        }
        int[] minutes = new int[7], shorts = new int[7];
        String[] days = new String[7];
        int total = 0;
        for (int i = 0; i < 7; i++) {
            int ago = 6 - i;
            minutes[i] = (VektorData.watchSeconds(ago) + 59) / 60;
            shorts[i] = VektorData.shortsCount(ago);
            days[i] = new SimpleDateFormat("dd.MM", Locale.US).format(new Date(System.currentTimeMillis() - ago * 86400000L));
            total += VektorData.watchSeconds(ago);
        }
        page.addView(label(context, "7 kunda jami: " + total / 60 + " daqiqa", 17, TEXT));
        chart(context, "Daqiqalar", minutes, days);
        chart(context, "Shorts soni", shorts, days);
        page.addView(label(context, "\nMavzular bo'yicha:", 16, TEXT));
        for (int i = 0; i < VektorData.TOPICS.length; i++) {
            int s = VektorData.topicSeconds(i);
            if (s >= 60) {
                row(context, page, VektorData.TOPICS[i] + ": " + s / 60 + " daqiqa", null);
            }
        }
    }

    private void chart(Context context, String name, int[] values, String[] labels) {
        TextView t = label(context, name, 14, HINT);
        t.setPadding(0, dp(14), 0, 0);
        page.addView(t);
        page.addView(new VektorChart(context, values, labels), new LinearLayout.LayoutParams(-1, dp(140)));
    }

    private void buildOffline(Context context) {
        ArrayList<String[]> list = VektorOffline.list();
        if (list.isEmpty()) {
            page.addView(label(context, "Bo'sh. Video ostidagi \"Oflayn to'plamga\" tugmasi bilan qo'shiladi (Premium).", 15, HINT));
            return;
        }
        for (String[] e : list) {
            row(context, page, e[1], v -> choose(e[1], new CharSequence[]{"Ko'rish", "O'chirish"}, i -> {
                if (i == 0) {
                    presentFragment(new VektorOffline(VektorOffline.fileOf(e[0])));
                } else {
                    VektorOffline.remove(e[0]);
                    finishFragment();
                }
            }));
        }
    }

    private void pickColor() {
        pickAny("Ilova rangi", color -> {
            VektorData.prefs().edit().putInt("accent", color).apply();
            if (VektorFragment.accentChanged != null) {
                VektorFragment.accentChanged.run();
            }
            Context context = page.getContext();
            page.removeAllViews();
            titleView.setTextColor(accent());
            page.addView(titleView);
            buildMenu(context);
        });
    }

    private void buildPremium(Context context) {
        ImageView crown = VektorArt.image(context, "g/7");
        page.addView(crown, new LinearLayout.LayoutParams(-1, dp(170)));
        TextView state = label(context, "", 15, HINT);
        state.setGravity(Gravity.CENTER);
        state.setPadding(0, dp(4), 0, dp(8));
        page.addView(state);
        Runnable update = () -> state.setText(VektorData.isPremium()
                ? "Faol: " + new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(VektorData.premiumUntil())) + " gacha"
                : "Ko'proq imkoniyatlar siz uchun");
        update.run();
        VektorData.refreshPremium(update);
        benefit(context, "b/0", "Premium belgilar", "Ismingiz yonida 95 ta qo'shimcha belgi va emoji");
        benefit(context, "b/11", "Profil dizayni", "O'z ranglaringiz va avatar ramkasi");
        benefit(context, "b/16", "Kanalingiz o'ssin", "Ko'proq tavsiya, videoni qadash, rejali joylash, muqova, grafik");
        benefit(context, "b/6", "Qulayliklar", "Oflayn to'plam, fonda ovoz, uyqu taymeri, A-B takrorlash, xatcho'p");
        benefit(context, "b/9", "Sizga moslab", "Mening lentam va haftalik hisobot");
        TextView buy = button(context, "\uD83D\uDC8E Premium olish", true, v -> {
            copyId();
            MessagesController.getInstance(currentAccount).openByUserName(VektorData.SUPPORT_USERNAME, this, 1);
        });
        buy.setTextSize(17);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        page.addView(buy, lp);
        TextView hint = label(context, "ID nusxalanadi va yozishma ochiladi", 12, HINT);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(6), 0, 0);
        page.addView(hint);
        row(context, page, "Holatni yangilash", v -> VektorData.refreshPremium(update));
    }

    private void benefit(Context context, String picture, String title, String text) {
        TextView t = label(context, title, 15, TEXT);
        t.setTypeface(AndroidUtilities.bold());
        TextView d = label(context, text, 13, HINT);
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(VektorArt.image(context, picture), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = column(context);
        texts.setPadding(dp(12), 0, 0, 0);
        texts.addView(t);
        texts.addView(d);
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(card, lp);
    }

    private void buildNews(Context context) {
        TextView wait = label(context, "Yuklanmoqda...", 15, HINT);
        page.addView(wait);
        VektorData.documents("news", (list, error) -> {
            if (list.isEmpty()) {
                wait.setText(error != null ? "Yuklanmadi: " + error : "Hozircha yangilik yo'q");
                return;
            }
            page.removeView(wait);
            Collections.sort(list, (a, b) -> b.optString("createdAt").compareTo(a.optString("createdAt")));
            for (JSONObject n : list) {
                row(context, page, ("holiday".equals(n.optString("type")) ? "\uD83C\uDF89 " : "\uD83D\uDCF0 ") + n.optString("title") + "\n\n" + n.optString("body"), null);
            }
        });
    }

    private void buildChannels(Context context) {
        page.addView(label(context, "Kanalingiz videolari boshqalarga ham chiqishi uchun kanal ochiq (public) bo'lsin va pastdan bosib ulang.", 14, HINT));
        ArrayList<TLRPC.Chat> list = VektorUploadActivity.myChannels(currentAccount);
        if (list.isEmpty()) {
            row(context, page, "Ochiq kanalingiz topilmadi", null);
        }
        for (TLRPC.Chat chat : list) {
            TextView r = row(context, page, chat.title + "  @" + ChatObject.getPublicUsername(chat), null);
            r.setOnClickListener(v -> choose(chat.title, new CharSequence[]{"Vektor'ga ulash", "Statistika", "Kanalni ochish", "Videoni qadash (Premium)"}, i -> {
                if (i == 0) {
                    connect(chat);
                } else if (i == 1) {
                    statistics(context, chat);
                } else if (i == 2) {
                    VektorActions.openChannel(this, chat.id);
                } else {
                    pin(chat);
                }
            }));
        }
    }

    private void connect(TLRPC.Chat chat) {
        VektorData.registerChannel(ChatObject.getPublicUsername(chat), (done, err) -> {
            if (done) {
                VektorData.forgetFeed();
            }
            toast(done ? "Kanal ulandi \u2705" : "Ulanmadi (avval ulangan bo'lishi mumkin): " + err);
        });
    }

    private void statistics(Context context, TLRPC.Chat chat) {
        toast("Hisoblanyapti...");
        VektorData.channelVideos(currentAccount, chat, ChatObject.getPublicUsername(chat), false, (items, error) -> {
            int videos = 0, shorts = 0, views = 0, shares = 0;
            for (VektorData.Item i : items) {
                if (i.isShort()) {
                    shorts++;
                } else {
                    videos++;
                }
                views += i.msg.messageOwner.views;
                shares += i.msg.messageOwner.forwards;
            }
            choose(chat.title, new CharSequence[]{"Oxirgi videolar: " + videos, "Shorts: " + shorts, "Ko'rishlar: " + views,
                    "Ulashishlar: " + shares, "\uD83D\uDCCA Ko'rishlar grafigi (Premium)"}, i -> {
                if (i != 4) {
                    return;
                }
                if (!VektorData.isPremium()) {
                    toast("Grafik Vektor Premium'da");
                    return;
                }
                int count = Math.min(8, items.size());
                int[] values = new int[count];
                String[] labels = new String[count];
                for (int k = 0; k < count; k++) {
                    // oldest on the left
                    VektorData.Item item = items.get(count - 1 - k);
                    values[k] = item.msg.messageOwner.views;
                    labels[k] = new SimpleDateFormat("dd.MM", Locale.US).format(new Date(item.msg.messageOwner.date * 1000L));
                }
                page.removeAllViews();
                page.addView(titleView);
                chart(context, chat.title + ": oxirgi videolar ko'rishlari", values, labels);
                row(context, page, "Orqaga", v -> {
                    page.removeAllViews();
                    page.addView(titleView);
                    buildChannels(context);
                });
            });
        });
    }

    private void pin(TLRPC.Chat chat) {
        if (!VektorData.isPremium()) {
            toast("Videoni qadash Vektor Premium'da");
            return;
        }
        ask("Qadaladigan post raqami (havola oxiridagi son)", value -> {
            try {
                MessagesController.getInstance(currentAccount).pinMessage(chat, null, Integer.parseInt(value), false, false, true);
                toast("Qadaldi");
            } catch (Exception e) {
                toast("Faqat raqam yozing");
            }
        });
    }

    private void buildList(Context context) {
        ArrayList<String[]> list = VektorData.list(listName);
        if (list.isEmpty()) {
            page.addView(label(context, "Bo'sh", 15, HINT));
            return;
        }
        row(context, page, "\uD83D\uDDD1 Tozalash", v -> {
            VektorData.clearList(listName);
            finishFragment();
        });
        for (String[] e : list) {
            row(context, page, e[2] + "\n@" + e[0], v -> VektorData.loadOne(currentAccount, e[0], Integer.parseInt(e[1]), (item, error) -> {
                if (item == null) {
                    toast(error);
                } else {
                    presentFragment(new VektorPlayerActivity(item));
                }
            }));
        }
    }
}
