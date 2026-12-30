package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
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

/** Gifts: the list of them, the sheet that sends one and the card of a received one. */
class VektorGifts {

    // the admin panel and the server have the same list in the same order
    static final String[] GIFTS = {"Ayiqcha", "Sovg'a qutisi", "Atirgul", "Guldasta", "Sharlar", "Tort",
            "Yurak shar", "Oltin toj", "Olmos", "Kubok", "Qizil sportkar", "Qora sportkar",
            "Qasr", "Tangalar", "Sehrli shar", "Naushnik", "Soat", "Ko'zoynak",
            "Atir", "Bantik", "Mushukcha", "Qizil yurak", "Oq guldasta", "Fonar",
            "Archa", "Raketa", "Shokolad ayiq", "Popkorn", "Ichimlik", "Muzqaymoq"};
    static final int[] PRICES = {15, 30, 25, 50, 50, 50, 25, 250, 150, 100, 750, 750, 1000, 500, 300, 150, 200, 100, 100, 15, 40, 20, 60, 75, 80, 400, 35, 15, 10, 10};

    private static final String[] GROUPS = {"Barchasi", "Mashhurlar", "Gullar", "Sovg'alar", "Premium"};
    private static final int[][] GROUP_ITEMS = {null, {0, 2, 6, 3, 5, 1}, {2, 3, 22}, {0, 1, 4, 5, 19, 20, 21, 26}, {7, 8, 10, 11, 12, 13, 14, 25}};

    static class Received {
        int gift;
        String from = "";
        long fromId, time;
    }

    /** Newest first. Lines "gift \t sender \t sender id \t seconds". */
    static ArrayList<Received> parse(String list) {
        ArrayList<Received> out = new ArrayList<>();
        for (String line : list.split("\n")) {
            String[] p = line.split("\t");
            try {
                Received r = new Received();
                r.gift = Integer.parseInt(p[0]);
                if (r.gift < 0 || r.gift >= GIFTS.length) {
                    continue;
                }
                r.from = p.length > 1 ? p[1] : "";
                r.fromId = p.length > 2 ? Long.parseLong(p[2]) : 0;
                r.time = p.length > 3 ? Long.parseLong(p[3]) : 0;
                out.add(r);
            } catch (Exception ignore) {
            }
        }
        Collections.reverse(out);
        return out;
    }

    static BackupImageView avatar(Context context, long userId, String name, int size) {
        BackupImageView image = new BackupImageView(context);
        image.setRoundRadius(dp(size / 2f));
        TLRPC.User user = userId > 0 ? MessagesController.getInstance(UserConfig.selectedAccount).getUser(userId) : null;
        if (user != null) {
            image.setForUserOrChat(user, new AvatarDrawable(user));
        } else {
            AvatarDrawable letter = new AvatarDrawable();
            letter.setInfo(userId, name, "");
            image.setImageDrawable(letter);
        }
        return image;
    }

    private static Dialog bottom(Context context, View content) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        dialog.show();
        w.setLayout(-1, -2);
        return dialog;
    }

    private static GradientDrawable sheetBackground() {
        GradientDrawable background = VektorFragment.round(0xFF0E0A18, 0);
        background.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        background.setStroke(dp(1), VektorFragment.soft());
        return background;
    }

    /** A coin picture with a number beside it. */
    static LinearLayout coins(Context context, String text, int size, int color) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        row.addView(VektorArt.image(context, "coin"), new LinearLayout.LayoutParams(dp(size + 4), dp(size + 4)));
        TextView t = VektorFragment.label(context, text, size, color);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(dp(5), 0, 0, 0);
        row.addView(t);
        return row;
    }

    /** Who gave it, to whom, when and for how much. */
    static void detail(VektorFragment f, Received r, long ownerId, String ownerName) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        LinearLayout box = VektorFragment.column(context);
        box.setPadding(dp(20), dp(16), dp(20), dp(20));
        box.setBackground(sheetBackground());
        box.addView(new VektorGiftView(context, r.gift), new LinearLayout.LayoutParams(-1, dp(170)));
        TextView title = VektorFragment.label(context, GIFTS[r.gift], 20, VektorFragment.TEXT);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(AndroidUtilities.bold());
        title.setPadding(0, 0, 0, dp(8));
        box.addView(title);
        box.addView(person(context, "Kimdan:", r.fromId, r.from.length() > 0 ? r.from : "Noma'lum"));
        box.addView(person(context, "Kimga:", ownerId, ownerName));
        if (r.time > 0) {
            box.addView(line(context, "Sana:", new SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.US).format(new Date(r.time * 1000))));
        }
        box.addView(line(context, "Narxi:", PRICES[r.gift] + " tanga"));
        Dialog[] dialog = new Dialog[1];
        if (ownerId != VektorData.myId()) {
            TextView send = VektorFragment.button(context, "\uD83C\uDF81 Sovg'a yuborish", true, v -> {
                dialog[0].dismiss();
                sheet(f, ownerId, ownerName);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(14);
            box.addView(send, lp);
        }
        dialog[0] = bottom(context, box);
    }

    private static View person(Context context, String label, long id, String name) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        row.addView(VektorFragment.label(context, label, 15, VektorFragment.HINT), new LinearLayout.LayoutParams(dp(84), -2));
        row.addView(avatar(context, id, name, 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView t = VektorFragment.label(context, name, 16, VektorFragment.TEXT);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(dp(10), 0, 0, 0);
        row.addView(t);
        return row;
    }

    private static View line(Context context, String label, String value) {
        LinearLayout row = new LinearLayout(context);
        row.setPadding(0, dp(5), 0, dp(5));
        row.addView(VektorFragment.label(context, label, 15, VektorFragment.HINT), new LinearLayout.LayoutParams(dp(84), -2));
        row.addView(VektorFragment.label(context, value, 15, VektorFragment.TEXT));
        return row;
    }

    /** The shop: pick a gift, then send it to this user. */
    static void sheet(VektorFragment f, long to, String name) {
        Context context = f.getParentActivity();
        if (context == null || to <= 0 || to == VektorData.myId()) {
            return;
        }
        VektorServer.refresh(null);
        LinearLayout box = VektorFragment.column(context);
        box.setPadding(dp(12), dp(14), dp(12), dp(14));
        box.setBackground(sheetBackground());
        TextView title = VektorFragment.label(context, name.length() > 0 ? "Sovg'a yuborish: " + name : "Sovg'a yuborish", 19, VektorFragment.TEXT);
        title.setTypeface(AndroidUtilities.bold());
        title.setSingleLine(true);
        box.addView(title);

        LinearLayout wallet = new LinearLayout(context);
        wallet.setGravity(Gravity.CENTER_VERTICAL);
        wallet.setBackground(VektorFragment.round(VektorFragment.CARD, 16));
        wallet.setPadding(dp(12), dp(8), dp(8), dp(8));
        wallet.addView(VektorArt.image(context, "coin"), new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView balance = VektorFragment.label(context, "Mening balansim: ...", 15, VektorFragment.TEXT);
        balance.setPadding(dp(10), 0, 0, 0);
        wallet.addView(balance, new LinearLayout.LayoutParams(0, -2, 1));
        wallet.addView(VektorFragment.button(context, "To'ldirish +", false, v -> topUp(f)));
        LinearLayout.LayoutParams walletParams = new LinearLayout.LayoutParams(-1, -2);
        walletParams.topMargin = dp(10);
        box.addView(wallet, walletParams);
        VektorData.document("wallets/" + VektorData.myId(), (doc, error) ->
                balance.setText(error != null ? "Balans yuklanmadi" : "Mening balansim: " + doc.optString("coins", "0")));

        LinearLayout chips = new LinearLayout(context);
        HorizontalScrollView scrollChips = new HorizontalScrollView(context);
        scrollChips.setHorizontalScrollBarEnabled(false);
        scrollChips.addView(chips);
        box.addView(scrollChips, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout grid = VektorFragment.column(context);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(grid);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, (int) (AndroidUtilities.displaySize.y * 0.46f)));

        int[] picked = {-1}, group = {0};
        Dialog[] dialog = new Dialog[1];
        TextView send = VektorFragment.button(context, "\uD83C\uDF81 Yuborish", true, v -> {
            if (picked[0] < 0) {
                f.toast("Avval sovg'ani tanlang");
                return;
            }
            dialog[0].dismiss();
            send(f, to, picked[0]);
        });
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(-1, -2);
        sendParams.topMargin = dp(10);
        box.addView(send, sendParams);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            chips.removeAllViews();
            for (int i = 0; i < GROUPS.length; i++) {
                int index = i;
                TextView chip = VektorFragment.button(context, GROUPS[i], i == group[0], v -> {
                    group[0] = index;
                    render[0].run();
                });
                chip.setTextSize(13);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = dp(8);
                lp.topMargin = dp(10);
                lp.bottomMargin = dp(4);
                chips.addView(chip, lp);
            }
            ArrayList<Integer> order = new ArrayList<>();
            if (GROUP_ITEMS[group[0]] == null) {
                for (int i = 0; i < GIFTS.length; i++) {
                    order.add(i);
                }
            } else {
                for (int i : GROUP_ITEMS[group[0]]) {
                    order.add(i);
                }
            }
            Collections.sort(order, (a, b) -> PRICES[a] - PRICES[b]);
            grid.removeAllViews();
            LinearLayout row = null;
            for (int i = 0; i < order.size() || i % 3 != 0; i++) {
                if (i % 3 == 0) {
                    row = new LinearLayout(context);
                    grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(128), 1);
                lp.setMargins(dp(4), dp(8), dp(4), 0);
                if (i >= order.size()) {
                    row.addView(new View(context), lp);
                    continue;
                }
                int gift = order.get(i);
                LinearLayout cell = VektorFragment.column(context);
                cell.setGravity(Gravity.CENTER);
                GradientDrawable background = VektorFragment.round(VektorFragment.CARD, 18);
                background.setStroke(dp(gift == picked[0] ? 2 : 1), gift == picked[0] ? VektorFragment.accent() : 0x33FFFFFF);
                cell.setBackground(background);
                ImageView picture = VektorArt.image(context, "g/" + gift);
                cell.addView(picture, new LinearLayout.LayoutParams(dp(86), dp(86)));
                cell.addView(coins(context, String.valueOf(PRICES[gift]), 13, 0xFFFFD45A));
                cell.setContentDescription(GIFTS[gift]);
                cell.setOnClickListener(v -> {
                    picked[0] = gift;
                    int y = scroll.getScrollY();
                    render[0].run();
                    scroll.post(() -> scroll.scrollTo(0, y));
                });
                row.addView(cell, lp);
            }
        };
        render[0].run();
        dialog[0] = bottom(context, box);
    }

    static void topUp(VektorFragment f) {
        f.choose("Tanga", new CharSequence[]{"Tanga olish (ID nusxalanadi)", "Maxfiy kodni kiritish (serversiz)"}, i -> {
            if (i == 0) {
                AndroidUtilities.addToClipboard(String.valueOf(VektorData.myId()));
                MessagesController.getInstance(UserConfig.selectedAccount).openByUserName(VektorData.SUPPORT_USERNAME, f, 1);
            } else {
                f.ask("Admin bergan maxfiy kod", value -> {
                    VektorData.prefs().edit().putString("pin_" + VektorData.myId(), value).apply();
                    f.toast("Saqlandi");
                });
            }
        });
    }

    private static String myName() {
        TLRPC.User me = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
        return me == null ? "" : me.first_name;
    }

    /** With a server the gift arrives at once; without one the admin confirms it. */
    private static void send(VektorFragment f, long to, int gift) {
        VektorServer.refresh(() -> {
            if (!VektorServer.configured()) {
                request(f, to, gift);
                return;
            }
            VektorServer.login(f, () -> {
                try {
                    org.json.JSONObject body = new org.json.JSONObject().put("to", String.valueOf(to)).put("gift", gift).put("fromName", myName());
                    VektorServer.send("/gift", body, error -> {
                        if (error != null) {
                            f.toast(error);
                        } else {
                            VektorGiftView.open(f.getParentActivity(), gift, "Sovg'a yuborildi", GIFTS[gift] + " \u00B7 " + PRICES[gift] + " tanga");
                        }
                    });
                } catch (org.json.JSONException ignore) {
                }
            });
        });
    }

    private static void request(VektorFragment f, long to, int gift) {
        VektorData.document("wallets/" + VektorData.myId(), (doc, error) -> {
            int coins = 0;
            try {
                coins = Integer.parseInt(doc.optString("coins", "0"));
            } catch (Exception ignore) {
            }
            if (error != null || coins < PRICES[gift]) {
                f.toast(error != null ? "Balans yuklanmadi" : "Tanga yetarli emas");
                return;
            }
            String pin = VektorData.prefs().getString("pin_" + VektorData.myId(), "");
            if (pin.length() == 0) {
                f.ask("Admin bergan maxfiy kod", value -> {
                    VektorData.prefs().edit().putString("pin_" + VektorData.myId(), value).apply();
                    order(f, to, gift, value);
                });
            } else {
                order(f, to, gift, pin);
            }
        });
    }

    private static void order(VektorFragment f, long to, int gift, String pin) {
        VektorData.orderGift(to, gift, myName(), pin, (ok, error) ->
                f.toast(ok ? "So'rov yuborildi. Admin tasdiqlagach sovg'a yetib boradi." : "Yuborilmadi: " + error));
    }
}
