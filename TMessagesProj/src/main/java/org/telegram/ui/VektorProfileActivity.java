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

    public static final int MAIN = 0, PREMIUM = 1, NEWS = 2, CHANNELS = 3, LIST = 4;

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

    private void open(int mode) {
        presentFragment(new VektorProfileActivity(mode, null, null));
    }

    private void openList(String name, String title) {
        presentFragment(new VektorProfileActivity(LIST, name, title));
    }

    @Override
    public View createView(Context context) {
        String title = mode == PREMIUM ? "Vektor Premium" : mode == NEWS ? "Yangiliklar" : mode == CHANNELS ? "Kanallarim" : mode == LIST ? listTitle : "Profil";
        page = page(context, title);
        if (mode == MAIN) {
            buildMain(context);
        } else if (mode == PREMIUM) {
            buildPremium(context);
        } else if (mode == NEWS) {
            buildNews(context);
        } else if (mode == CHANNELS) {
            buildChannels(context);
        } else {
            buildList(context);
        }
        return fragmentView;
    }

    private void buildMain(Context context) {
        TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();
        FrameLayout ring = new FrameLayout(context);
        ring.setBackground(round(VektorData.isPremium() ? 0xFFFFC53D : CARD, 48));
        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(42));
        if (user != null) {
            avatar.setForUserOrChat(user, new AvatarDrawable(user));
        }
        ring.addView(avatar, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(92), dp(92));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(ring, lp);
        TextView name = label(context, (user == null ? "" : user.first_name) + (VektorData.isPremium() ? " \uD83D\uDC8E" : ""), 19, TEXT);
        name.setGravity(Gravity.CENTER);
        page.addView(name);
        TextView id = label(context, "ID: " + VektorData.myId() + "  (nusxalash)", 13, HINT);
        id.setGravity(Gravity.CENTER);
        id.setOnClickListener(v -> copyId());
        page.addView(id);

        row(context, page, "\u2795 Video joylash", v -> presentFragment(new VektorUploadActivity()));
        row(context, page, "\uD83D\uDCE2 Kanallarim, kanal ulash va statistika", v -> open(CHANNELS));
        row(context, page, "\uD83D\uDD16 Saqlanganlar", v -> openList("saved", "Saqlanganlar"));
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
        row(context, page, "\uD83D\uDC64 Telegram profilim", v -> {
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

    private void copyId() {
        AndroidUtilities.addToClipboard(String.valueOf(VektorData.myId()));
        toast("ID nusxalandi");
    }

    private void pickColor() {
        String[] names = {"Binafsha", "Ko'k", "Yashil", "Qizil", "To'q sariq", "Pushti \uD83D\uDC8E", "Oltin \uD83D\uDC8E", "Feruza \uD83D\uDC8E"};
        int[] colors = {0xFFA855F7, 0xFF3B82F6, 0xFF16A34A, 0xFFDC2626, 0xFFEA580C, 0xFFEC4899, 0xFFB8860B, 0xFF0D9488};
        choose("Vektor sahifalari rangi", names, i -> {
            if (i >= 5 && !VektorData.isPremium()) {
                toast("Bu rang Vektor Premium'da");
                return;
            }
            VektorData.prefs().edit().putInt("accent", colors[i]).apply();
            toast("Rang saqlandi. Ilovani qayta ochganda hamma sahifada ko'rinadi.");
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
                + "Hammaga:\n\u2022 maxsus ranglar\n\u2022 profil ramkasi va \uD83D\uDC8E belgi\n\u2022 like effekti\n\u2022 uyqu taymeri\n", 15, HINT);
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
        page.addView(label(context, "Kanalingiz Vektor lentasiga chiqishi uchun:\n1) kanal ochiq (public) bo'lsin;\n2) kanal tavsifiga " + VektorData.OPT_IN_TAG + " deb yozing;\n3) pastdan kanalni bosib ulang.", 14, HINT));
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
                    statistics(chat);
                } else if (i == 2) {
                    VektorActions.openChannel(this, chat.id);
                } else {
                    pin(chat);
                }
            }));
        }
    }

    private void connect(TLRPC.Chat chat) {
        VektorData.prefs().edit().remove("optin_" + chat.id).apply();
        VektorData.checkOptIn(currentAccount, chat, (ok, error) -> {
            if (!ok) {
                toast("Kanal tavsifida " + VektorData.OPT_IN_TAG + " topilmadi. Uni yozib, qayta urining.");
                return;
            }
            VektorData.registerChannel(ChatObject.getPublicUsername(chat), (done, err) ->
                    toast(done ? "Kanal ulandi \u2705" : "Ulanmadi (avval ulangan bo'lishi mumkin): " + err));
        });
    }

    private void statistics(TLRPC.Chat chat) {
        toast("Hisoblanyapti...");
        VektorData.feed(currentAccount, true, (items, error) -> {
            int videos = 0, shorts = 0, views = 0, shares = 0;
            for (VektorData.Item i : items) {
                if (i.chat.id == chat.id) {
                    if (i.isShort()) {
                        shorts++;
                    } else {
                        videos++;
                    }
                    views += i.msg.messageOwner.views;
                    shares += i.msg.messageOwner.forwards;
                }
            }
            choose(chat.title, new CharSequence[]{"Videolar: " + videos, "Shorts: " + shorts, "Ko'rishlar: " + views, "Ulashishlar: " + shares}, i -> {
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
