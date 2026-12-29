package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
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
public class VektorProfileActivity extends VektorFragment {

    public static final int MAIN = 0, PREMIUM = 1, NEWS = 2, CHANNELS = 3, LIST = 4, EMOJI = 5, FEED = 6, REPORT = 7, OFFLINE = 8, DESIGN = 9;

    private final int mode;
    private final String listName, listTitle;
    private LinearLayout page;

    public VektorProfileActivity() {
        mode = MAIN;
        listName = null;
        listTitle = null;
        inTabs = true;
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
                : mode == DESIGN ? "Profil dizayni" : mode == EMOJI ? "Vektor belgilari" : mode == FEED ? "Mening lentam" : mode == REPORT ? "Haftalik hisobot" : mode == OFFLINE ? "Oflayn to'plam" : "Profil";
        page = page(context, title);
        if (mode == MAIN) {
            buildMain(context);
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

    private void buildMain(Context context) {
        TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();
        FrameLayout ring = new FrameLayout(context);
        VektorData.Look mine = VektorData.myLook();
        boolean premium = VektorData.isPremium();
        ring.setBackground(frame(premium ? mine.frame : 0, premium));
        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(42));
        if (user != null) {
            avatar.setForUserOrChat(user, new AvatarDrawable(user));
        }
        ring.addView(avatar, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(92), dp(92));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        LinearLayout header = column(context);
        header.setPadding(dp(10), dp(16), dp(10), dp(12));
        header.setBackground(cover(premium ? mine : new VektorData.Look(), 22));
        header.addView(ring, lp);
        page.addView(header, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout name = new LinearLayout(context);
        name.setGravity(Gravity.CENTER);
        name.addView(label(context, user == null ? "" : user.first_name, 19, TEXT));
        if (VektorEmoji.valid(mine.emoji) && (mine.emoji < VektorEmoji.FREE || premium)) {
            VektorEmoji badge = new VektorEmoji(context, mine.emoji);
            badge.setOnClickListener(v -> open(EMOJI));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(VektorEmoji.widthFor(mine.emoji, dp(34)), dp(34));
            badgeParams.leftMargin = dp(6);
            name.addView(badge, badgeParams);
        }
        header.addView(name, new LinearLayout.LayoutParams(-1, -2));
        TextView id = label(context, "ID: " + VektorData.myId() + "  (nusxalash)", 13, HINT);
        id.setGravity(Gravity.CENTER);
        id.setOnClickListener(v -> copyId());
        header.addView(id);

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
        row(context, page, "\uD83E\uDE99 Tanga va sovg'alar", v -> presentFragment(VektorGifts.of(VektorData.myId(), "")));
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
        VektorData.refreshPremium(null);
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
            buildMain(context);
        });
    }

    private void buildPremium(Context context) {
        TextView state = label(context, "", 16, TEXT);
        page.addView(state);
        Runnable update = () -> state.setText(VektorData.isPremium()
                ? "\uD83D\uDC8E Faol: " + new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(VektorData.premiumUntil())) + " gacha"
                : "Sizda hali Premium yo'q");
        update.run();
        VektorData.refreshPremium(update);
        TextView info = label(context, "\nKanal egalariga:\n\u2022 videolar ko'proq tavsiya qilinadi\n\u2022 videoni qadash\n\u2022 rejalashtirib joylash\n\u2022 o'z muqovasi\n\n"
                + "\u2022 profil va kanal sahifasi dizayni\n\u2022 ko'rishlar grafigi\n\nHammaga:\n\u2022 95 ta qo'shimcha belgi (Vektor belgisi ham)\n\u2022 o'z belgingiz bilan like yomg'iri va ochilish ekrani\n\u2022 videoga xatcho'p va izoh\n\u2022 A-B takrorlash\n\u2022 oflayn to'plam\n\u2022 mening lentam\n\u2022 haftalik hisobot\n\u2022 fonda ovoz\n\u2022 maxsus ranglar va profil ramkasi\n\u2022 uyqu taymeri\n", 15, HINT);
        page.addView(info);
        row(context, page, "Premium olish (ID nusxalanadi va yozishma ochiladi)", v -> {
            copyId();
            MessagesController.getInstance(currentAccount).openByUserName(VektorData.SUPPORT_USERNAME, this, 1);
        });
        row(context, page, "Holatni yangilash", v -> VektorData.refreshPremium(update));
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
