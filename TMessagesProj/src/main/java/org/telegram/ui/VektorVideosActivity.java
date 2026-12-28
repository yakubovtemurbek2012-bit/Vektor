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
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BackupImageView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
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

    public VektorVideosActivity() {
        inTabs = true;
    }

    @Override
    public View createView(Context context) {
        LinearLayout page = page(context, "Videolar");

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
        VektorData.feed(currentAccount, force, (list, error) -> {
            loading = false;
            items.clear();
            for (VektorData.Item i : list) {
                if (!i.isShort()) {
                    items.add(i);
                }
            }
            renderChips(context);
            render(context);
            if (error != null) {
                toast("Yuklanmadi: " + error);
            }
        });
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
        chip(context, "\u21BB Yangilash", () -> load(context, true));
        chip(context, "Hammasi", () -> {
            query = "";
            render(context);
        });
        for (String tag : tags.keySet()) {
            chip(context, tag, () -> {
                query = tag;
                render(context);
            });
        }
    }

    private void chip(Context context, String text, Runnable action) {
        TextView t = button(context, text, false, v -> action.run());
        t.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(10);
        chips.addView(t, lp);
    }

    private void render(Context context) {
        cards.removeAllViews();
        int shown = 0;
        for (VektorData.Item item : items) {
            if (query.length() > 0 && !(item.caption() + " " + item.chat.title).toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            cards.addView(card(context, item));
            if (++shown >= 40) {
                break;
            }
        }
        if (shown == 0) {
            TextView empty = label(context, items.isEmpty() ? "Hozircha video yo'q. Profil \u2192 Kanal ulash orqali qo'shing." : "Hech narsa topilmadi", 15, HINT);
            empty.setPadding(0, dp(24), 0, 0);
            cards.addView(empty);
        }
    }

    private View card(Context context, VektorData.Item item) {
        LinearLayout card = column(context);
        card.setBackground(round(CARD, 14));
        card.setPadding(dp(8), dp(8), dp(8), dp(10));

        BackupImageView image = new BackupImageView(context);
        image.setRoundRadius(dp(10));
        TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(item.doc.thumbs, 800);
        if (size != null) {
            image.setImage(ImageLocation.getForDocument(size, item.doc), "400_225", (Drawable) null, item.msg);
        }
        int width = AndroidUtilities.displaySize.x - dp(44);
        card.addView(image, new LinearLayout.LayoutParams(-1, width * 9 / 16));

        TextView title = label(context, (item.premium ? "\u2B50 " : "") + item.title(), 16, TEXT);
        title.setMaxLines(2);
        title.setPadding(dp(4), dp(8), 0, dp(2));
        card.addView(title);

        String date = new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(item.msg.messageOwner.date * 1000L));
        TextView sub = label(context, item.chat.title + " \u00B7 " + VektorPlayerActivity.time(item.duration() * 1000L)
                + " \u00B7 " + item.msg.messageOwner.views + " ko'rish \u00B7 " + date, 13, HINT);
        sub.setPadding(dp(4), 0, 0, 0);
        card.addView(sub);

        card.setOnClickListener(v -> presentFragment(new VektorPlayerActivity(item)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }
}
