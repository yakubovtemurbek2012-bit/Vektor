package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/** Vektor coins and gifts of one user. The admin confirms every gift. */
public class VektorGifts extends VektorFragment {

    // the admin panel has the same list in the same order
    static final String[] GIFTS = {"Lola", "Anor", "Do'ppi", "Kubok", "Olmos", "Oltin toj"};
    static final int[] PRICES = {10, 25, 50, 100, 250, 500};
    private static final int[] ART = {4, 8, 11, 46, 7, 6};

    private final long userId;
    private final String name;
    private LinearLayout page;

    private VektorGifts(long userId, String name) {
        this.userId = userId;
        this.name = name;
    }

    public static VektorGifts of(long userId, String name) {
        return new VektorGifts(userId, name);
    }

    private boolean mine() {
        return userId == VektorData.myId();
    }

    @Override
    public View createView(Context context) {
        page = page(context, mine() ? "Tanga va sovg'alar" : name.length() > 0 ? name + ": sovg'alar" : "Sovg'alar");
        if (mine()) {
            buildWallet(context);
        }
        heading(context, mine() ? "Sizga kelgan sovg'alar" : "Kelgan sovg'alar");
        LinearLayout received = column(context);
        page.addView(received, new LinearLayout.LayoutParams(-1, -2));
        received.addView(label(context, "Yuklanmoqda...", 14, HINT));
        VektorData.document("gifts/" + userId, (doc, error) -> {
            received.removeAllViews();
            int count = 0;
            // lines "gift \t sender"
            for (String line : doc.optString("list").split("\n")) {
                String[] p = line.split("\t", 2);
                try {
                    int gift = Integer.parseInt(p[0]);
                    received.addView(giftRow(context, gift, GIFTS[gift] + (p.length > 1 ? "  \u00B7  " + p[1] : ""), null));
                    count++;
                } catch (Exception ignore) {
                }
            }
            if (count == 0) {
                received.addView(label(context, error != null ? "Yuklanmadi" : "Hali sovg'a yo'q", 14, HINT));
            }
        });
        if (!mine()) {
            heading(context, "Sovg'a yuborish");
            buildCatalog(context);
        }
        return fragmentView;
    }

    private void heading(Context context, String text) {
        TextView t = label(context, text, 17, TEXT);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(0, dp(18), 0, dp(4));
        page.addView(t);
    }

    private void buildWallet(Context context) {
        TextView balance = label(context, "Tangalar: ...", 22, TEXT);
        balance.setGravity(Gravity.CENTER);
        balance.setPadding(0, dp(10), 0, dp(10));
        balance.setBackground(round(CARD, 16));
        page.addView(balance, new LinearLayout.LayoutParams(-1, -2));
        VektorData.document("wallets/" + userId, (doc, error) ->
                balance.setText(error != null ? "Balans yuklanmadi" : "Tangalar: " + doc.optString("coins", "0")));
        TextView price = label(context, "", 14, HINT);
        page.addView(price);
        VektorData.document("config/coin", (doc, error) -> price.setText(doc.optString("text")));
        row(context, page, "\uD83E\uDE99 Tanga olish (ID nusxalanadi)", v -> {
            AndroidUtilities.addToClipboard(String.valueOf(userId));
            MessagesController.getInstance(currentAccount).openByUserName(VektorData.SUPPORT_USERNAME, this, 1);
        });
        row(context, page, "\uD83D\uDD12 Maxfiy kodni kiritish", v -> ask("Admin bergan maxfiy kod", value -> {
            VektorData.prefs().edit().putString("pin_" + userId, value).apply();
            toast("Saqlandi");
        }));
        row(context, page, "\uD83C\uDF81 Sovg'a yuborish", v -> pickReceiver());
    }

    private void pickReceiver() {
        MessagesController controller = MessagesController.getInstance(currentAccount);
        ArrayList<TLRPC.User> users = new ArrayList<>();
        for (TLRPC.Dialog d : controller.getAllDialogs()) {
            TLRPC.User u = d.id > 0 ? controller.getUser(d.id) : null;
            if (u != null && !u.bot && !u.self && !u.deleted && users.size() < 100) {
                users.add(u);
            }
        }
        if (users.isEmpty()) {
            toast("Shaxsiy yozishmalaringiz yo'q");
            return;
        }
        CharSequence[] names = new CharSequence[users.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = users.get(i).first_name + (users.get(i).last_name == null ? "" : " " + users.get(i).last_name);
        }
        choose("Kimga?", names, i -> presentFragment(of(users.get(i).id, String.valueOf(names[i]))));
    }

    private View giftRow(Context context, int gift, String text, Runnable click) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(CARD, 14));
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        row.addView(new VektorEmoji(context, ART[gift]), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = label(context, text, 15, TEXT);
        t.setPadding(dp(12), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (click != null) {
            row.setOnClickListener(v -> click.run());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private void buildCatalog(Context context) {
        for (int i = 0; i < GIFTS.length; i++) {
            int gift = i;
            page.addView(giftRow(context, gift, GIFTS[gift] + "  \u00B7  " + PRICES[gift] + " tanga", () -> send(gift)));
        }
    }

    private void send(int gift) {
        VektorData.document("wallets/" + VektorData.myId(), (doc, error) -> {
            int coins = 0;
            try {
                coins = Integer.parseInt(doc.optString("coins", "0"));
            } catch (Exception ignore) {
            }
            if (error != null || coins < PRICES[gift]) {
                toast(error != null ? "Balans yuklanmadi" : "Tanga yetarli emas. Profil \u2192 Tanga va sovg'alar.");
                return;
            }
            String pin = VektorData.prefs().getString("pin_" + VektorData.myId(), "");
            if (pin.length() == 0) {
                ask("Admin bergan maxfiy kod", value -> {
                    VektorData.prefs().edit().putString("pin_" + VektorData.myId(), value).apply();
                    order(gift, value);
                });
            } else {
                order(gift, pin);
            }
        });
    }

    private void order(int gift, String pin) {
        TLRPC.User me = UserConfig.getInstance(currentAccount).getCurrentUser();
        VektorData.orderGift(userId, gift, me == null ? "" : me.first_name, pin, (ok, error) ->
                toast(ok ? "So'rov yuborildi. Admin tasdiqlagach sovg'a yetib boradi." : "Yuborilmadi: " + error));
    }
}
