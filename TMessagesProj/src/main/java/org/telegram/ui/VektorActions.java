package org.telegram.ui;

import android.os.Bundle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.ShareAlert;

import java.io.File;
import java.util.ArrayList;

/** What can be done with a video; each action is a normal Telegram action. */
public class VektorActions {

    public static void like(VektorFragment f, VektorData.Item item) {
        int account = f.getCurrentAccount();
        TLRPC.TL_messages_sendReaction req = new TLRPC.TL_messages_sendReaction();
        req.peer = MessagesController.getInstance(account).getInputPeer(-item.chat.id);
        req.msg_id = item.id();
        TLRPC.TL_reactionEmoji r = new TLRPC.TL_reactionEmoji();
        r.emoticon = "\uD83D\uDC4D";
        req.reaction.add(r);
        req.flags |= 1;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null && !"MESSAGE_NOT_MODIFIED".equals(error.text)) {
                f.toast("Like qo'yilmadi: bu kanalda reaksiya yopiq bo'lishi mumkin");
            } else {
                if (response instanceof TLRPC.Updates) {
                    MessagesController.getInstance(account).processUpdates((TLRPC.Updates) response, false);
                }
                f.toast("\uD83D\uDC4D");
            }
        }));
    }

    public static void comments(VektorFragment f, VektorData.Item item) {
        f.presentFragment(ChatActivity.of(-item.chat.id, item.id()));
    }

    public static void share(VektorFragment f, VektorData.Item item) {
        if (f.getParentActivity() != null) {
            f.showDialog(ShareAlert.createShareAlert(f.getParentActivity(), item.msg, item.link(), false, item.link(), false));
        }
    }

    public static void save(VektorFragment f, VektorData.Item item) {
        int account = f.getCurrentAccount();
        VektorData.addToList("saved", item);
        if (!item.chat.noforwards) {
            ArrayList<MessageObject> l = new ArrayList<>();
            l.add(item.msg);
            SendMessagesHelper.getInstance(account).sendMessage(l, UserConfig.getInstance(account).getClientUserId(), false, false, true, 0, 0);
        }
        f.toast("Saqlandi");
    }

    public static void subscribe(VektorFragment f, VektorData.Item item) {
        int account = f.getCurrentAccount();
        TLRPC.Chat chat = MessagesController.getInstance(account).getChat(item.chat.id);
        if (chat == null) {
            chat = item.chat;
        }
        if (!ChatObject.isNotInChat(chat)) {
            f.toast("Siz bu kanalga obuna bo'lgansiz");
            return;
        }
        MessagesController.getInstance(account).addUserToChat(item.chat.id, UserConfig.getInstance(account).getCurrentUser(), 0, null, f, () -> f.toast("Obuna bo'ldingiz"));
    }

    public static void download(VektorFragment f, VektorData.Item item) {
        if (item.chat.noforwards || item.msg.messageOwner.noforwards) {
            f.toast("Kanal egasi yuklab olishga ruxsat bermagan");
            return;
        }
        f.toast("Yuklanyapti...");
        FileLoader.getInstance(f.getCurrentAccount()).loadFile(item.doc, item.msg, FileLoader.PRIORITY_NORMAL, 0);
        waitFile(f, item, 0);
    }

    private static void waitFile(VektorFragment f, VektorData.Item item, int tries) {
        FileLoader loader = FileLoader.getInstance(f.getCurrentAccount());
        File file = loader.getPathToAttach(item.doc, false);
        if (file == null || !file.exists()) {
            file = loader.getPathToAttach(item.doc, true);
        }
        if (file != null && file.exists() && file.length() >= item.doc.size) {
            if (f.getParentActivity() != null) {
                MediaController.saveFile(file.toString(), f.getParentActivity(), 1, null, item.doc.mime_type);
            }
            return;
        }
        if (tries < 900) {
            AndroidUtilities.runOnUIThread(() -> waitFile(f, item, tries + 1), 1000);
        }
    }

    public static void report(VektorFragment f, VektorData.Item item) {
        String[] reasons = {"Haqoratli", "Zo'ravonlik", "18+ kontent", "Firibgarlik", "Mualliflik huquqi", "Boshqa"};
        f.choose("Shikoyat sababi", reasons, i -> VektorData.report(item, reasons[i], (ok, err) -> {
            if (ok) {
                VektorData.hide(item.key());
                f.toast("Shikoyat yuborildi");
            } else {
                f.toast("Yuborilmadi: " + err);
            }
        }));
    }

    public static void playlist(VektorFragment f, VektorData.Item item) {
        ArrayList<String> names = VektorData.playlists();
        CharSequence[] items = new CharSequence[names.size() + 1];
        for (int i = 0; i < names.size(); i++) {
            items[i] = names.get(i);
        }
        items[names.size()] = "+ Yangi ro'yxat";
        f.choose("Ro'yxatga qo'shish", items, i -> {
            if (i < names.size()) {
                VektorData.addToList("pl_" + names.get(i), item);
                f.toast("Qo'shildi");
            } else {
                f.ask("Ro'yxat nomi", name -> {
                    if (name.length() > 0) {
                        VektorData.createPlaylist(name);
                        VektorData.addToList("pl_" + name, item);
                    }
                });
            }
        });
    }

    public static void openChannel(VektorFragment f, long chatId) {
        Bundle args = new Bundle();
        args.putLong("chat_id", chatId);
        f.presentFragment(new ChatActivity(args));
    }
}
