package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/**
 * Vektor emojis inside messages. A message carries an ordinary emoji (or the word) with a marked link,
 * so other Telegram apps show that, and Vektor draws the living picture over it.
 */
public class VektorText {

    private static final String PREFIX = "https://t.me/" + VektorData.SUPPORT_USERNAME + "?ve=";

    // what other apps show for the picture badges, in the order of VektorEmojiData
    private static final String[] PLAIN = ("⚡ ⭐ ❤ 🍎 🌷 ✌ 👑 💎 🍒 🕌 🔥 🎓 ☁ 🦅 🫖 🍈 💘 🌌 🍇 🫐 🍉 🍞 🍵 🍚 🥟 🎸 🥁 📚 ✏ 🚀 "
            + "☄ 🌙 ☀ ⛰ 🌊 🌳 🦋 🐟 🐱 🦉 🐫 🕊 🪐 💻 🎮 🎧 🏆 🎁 🎄 ❄ ⚛ 🛡 🌍 🔔 🎂 🔑 🧭 🎤 📷 🌀").split(" ");

    public static class Span extends ReplacementSpan {
        private final int id;
        private final boolean alone;
        private final Paint own = new Paint(Paint.ANTI_ALIAS_FLAG);

        Span(int id, boolean alone) {
            this.id = id;
            this.alone = alone;
        }

        private int height(Paint paint) {
            return alone ? dp(VektorEmoji.isWord(id) ? 52 : 96) : (int) (paint.getTextSize() * 1.45f);
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            int h = height(paint);
            if (fm != null) {
                fm.ascent = fm.top = -(int) (h * 0.8f);
                fm.descent = fm.bottom = h - (int) (h * 0.8f);
            }
            return VektorEmoji.widthFor(id, h);
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            int h = height(paint);
            VektorEmoji.draw(canvas, own, id, x + VektorEmoji.widthFor(id, h) / 2f, (top + bottom) / 2f, h, SystemClock.uptimeMillis());
        }
    }

    /** Puts the picture over a marked link; false for every other link. */
    public static boolean apply(Spannable text, String url, int start, int end) {
        if (url == null || !url.startsWith(PREFIX)) {
            return false;
        }
        int id;
        try {
            id = Integer.parseInt(url.substring(PREFIX.length()));
        } catch (NumberFormatException e) {
            return false;
        }
        if (!VektorEmoji.valid(id)) {
            return false;
        }
        // the phone's own emoji picture would otherwise be drawn there
        for (ReplacementSpan old : text.getSpans(start, end, ReplacementSpan.class)) {
            text.removeSpan(old);
        }
        text.setSpan(new Span(id, start == 0 && end == text.length()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return true;
    }

    /** True when the message has to be redrawn to stay alive. */
    public static boolean animated(CharSequence text) {
        return text instanceof Spanned && ((Spanned) text).getSpans(0, text.length(), Span.class).length > 0;
    }

    /** The picker of the chat menu; a tap sends one emoji. */
    public static void pick(ChatActivity chat) {
        Context context = chat.getParentActivity();
        if (context == null) {
            return;
        }
        if (chat.getCurrentChat() != null && !ChatObject.canSendMessages(chat.getCurrentChat())) {
            Toast.makeText(context, "Bu chatga yozib bo'lmaydi", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = VektorFragment.column(context);
        box.setPadding(dp(8), dp(4), dp(8), dp(12));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(context, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Vektor emojilari")
                .setView(scroll)
                .create();
        boolean premium = VektorData.isPremium();
        LinearLayout line = null;
        int columns = 5;
        for (int i = 0; i < VektorEmojiData.COUNT; i++) {
            int id = i;
            if (i == VektorEmojiData.PICTURES) {
                columns = 2;
            }
            if (i < VektorEmojiData.PICTURES ? i % columns == 0 : (i - VektorEmojiData.PICTURES) % columns == 0) {
                line = new LinearLayout(context);
                box.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            FrameLayout cell = new FrameLayout(context);
            int h = dp(VektorEmoji.isWord(id) ? 40 : 46);
            cell.addView(new VektorEmoji(context, id), new FrameLayout.LayoutParams(VektorEmoji.widthFor(id, h), h, Gravity.CENTER));
            boolean locked = id >= VektorEmoji.FREE && !premium;
            cell.setAlpha(locked ? 0.4f : 1f);
            cell.setOnClickListener(v -> {
                if (locked) {
                    Toast.makeText(context, "Bu emoji Vektor Premium'da", Toast.LENGTH_SHORT).show();
                    return;
                }
                dialog.dismiss();
                send(chat, id);
            });
            line.addView(cell, new LinearLayout.LayoutParams(0, dp(54), 1));
        }
        chat.showDialog(dialog);
    }

    private static void send(ChatActivity chat, int id) {
        String text = VektorEmoji.isWord(id) ? VektorEmoji.name(id) : PLAIN[id];
        TLRPC.TL_messageEntityTextUrl entity = new TLRPC.TL_messageEntityTextUrl();
        entity.offset = 0;
        entity.length = text.length();
        entity.url = PREFIX + id;
        ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
        entities.add(entity);
        SendMessagesHelper.getInstance(chat.getCurrentAccount()).sendMessage(SendMessagesHelper.SendMessageParams.of(text,
                chat.getDialogId(), null, chat.getThreadMessage(), null, false, entities, null, null, true, 0, 0, null, false));
    }
}
