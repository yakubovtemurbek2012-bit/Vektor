package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.HashMap;

/** Comments of a video: the channel's discussion replies. */
public class VektorCommentsActivity extends VektorFragment {

    private final VektorData.Item item;
    private LinearLayout list;
    private EditText input;
    private boolean sending;

    public VektorCommentsActivity(VektorData.Item item) {
        this.item = item;
    }

    @Override
    public View createView(Context context) {
        LinearLayout page = page(context, "Izohlar");
        input = input(context, "Izoh yozing");
        page.addView(input, new LinearLayout.LayoutParams(-1, -2));
        TextView send = button(context, "Yuborish", true, v -> send());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(send, lp);
        list = column(context);
        page.addView(list, new LinearLayout.LayoutParams(-1, -2));
        load(context);
        return fragmentView;
    }

    private void load(Context context) {
        list.removeAllViews();
        list.addView(label(context, "Yuklanmoqda...", 14, HINT));
        TLRPC.TL_messages_getReplies req = new TLRPC.TL_messages_getReplies();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(-item.chat.id);
        req.msg_id = item.id();
        req.limit = 60;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            list.removeAllViews();
            if (!(response instanceof TLRPC.messages_Messages)) {
                list.addView(label(context, "Bu kanalda izohlar yopiq", 14, HINT));
                return;
            }
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            HashMap<Long, String> names = new HashMap<>();
            for (TLRPC.User u : res.users) {
                names.put(u.id, u.first_name == null ? "" : u.first_name);
            }
            for (TLRPC.Chat c : res.chats) {
                names.put(-c.id, c.title);
            }
            int shown = 0;
            for (TLRPC.Message m : res.messages) {
                if (m.message == null || m.message.length() == 0) {
                    continue;
                }
                long from = 0;
                if (m.from_id != null) {
                    from = m.from_id.user_id != 0 ? m.from_id.user_id : -(m.from_id.channel_id != 0 ? m.from_id.channel_id : m.from_id.chat_id);
                }
                String name = names.containsKey(from) ? names.get(from) : "";
                LinearLayout comment = column(context);
                comment.setBackground(round(CARD, 12));
                comment.setPadding(dp(14), dp(9), dp(14), dp(9));
                comment.addView(nameRow(context, name, 13, accent(), from));
                comment.addView(label(context, m.message, 15, TEXT));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                params.topMargin = dp(8);
                list.addView(comment, params);
                shown++;
            }
            if (shown == 0) {
                list.addView(label(context, "Hali izoh yo'q", 14, HINT));
            }
        }));
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.length() == 0 || sending) {
            return;
        }
        sending = true;
        TLRPC.TL_messages_getDiscussionMessage req = new TLRPC.TL_messages_getDiscussionMessage();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(-item.chat.id);
        req.msg_id = item.id();
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(response instanceof TLRPC.TL_messages_discussionMessage)) {
                sending = false;
                toast("Bu kanalda izohlar yopiq");
                return;
            }
            TLRPC.TL_messages_discussionMessage d = (TLRPC.TL_messages_discussionMessage) response;
            MessagesController.getInstance(currentAccount).putUsers(d.users, false);
            MessagesController.getInstance(currentAccount).putChats(d.chats, false);
            if (d.messages.isEmpty() || d.messages.get(0).peer_id == null) {
                sending = false;
                toast("Izoh yuborilmadi");
                return;
            }
            TLRPC.Message root = d.messages.get(0);
            TLRPC.TL_messages_sendMessage msg = new TLRPC.TL_messages_sendMessage();
            msg.peer = MessagesController.getInstance(currentAccount).getInputPeer(-root.peer_id.channel_id);
            TLRPC.TL_inputReplyToMessage reply = new TLRPC.TL_inputReplyToMessage();
            reply.reply_to_msg_id = root.id;
            msg.reply_to = reply;
            msg.flags |= 1;
            msg.message = text;
            msg.random_id = Utilities.random.nextLong();
            ConnectionsManager.getInstance(currentAccount).sendRequest(msg, (r2, e2) -> AndroidUtilities.runOnUIThread(() -> {
                sending = false;
                if (e2 != null) {
                    toast("Yuborilmadi. Avval kanalning muhokama guruhiga qo'shilish kerak bo'lishi mumkin.");
                    return;
                }
                if (r2 instanceof TLRPC.Updates) {
                    MessagesController.getInstance(currentAccount).processUpdates((TLRPC.Updates) r2, false);
                }
                input.setText("");
                load(input.getContext());
            }));
        }));
    }
}
