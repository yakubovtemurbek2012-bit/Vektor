package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Posting a video to one's own channel. */
public class VektorUploadActivity extends VektorFragment {

    private static final int PICK_VIDEO = 7101;
    private static final int PICK_COVER = 7102;

    private String videoPath, coverPath;
    private boolean shorts = true;
    private TLRPC.Chat channel;
    private int schedule;
    private TextView videoRow, coverRow, typeRow, channelRow, timeRow;
    private EditText title, description, tags;

    @Override
    public View createView(Context context) {
        LinearLayout page = page(context, "Video joylash");
        videoRow = row(context, page, "\uD83C\uDFAC Video tanlash", v -> pick("video/*", PICK_VIDEO));
        typeRow = row(context, page, "Turi: Shorts", v -> {
            shorts = !shorts;
            typeRow.setText("Turi: " + (shorts ? "Shorts" : "Video"));
        });
        title = input(context, "Sarlavha");
        description = input(context, "Tavsif");
        tags = input(context, "#heshteglar");
        for (EditText e : new EditText[]{title, description, tags}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            page.addView(e, lp);
        }
        coverRow = row(context, page, "\uD83D\uDDBC Muqova (Premium)", v -> {
            if (VektorData.isPremium()) {
                pick("image/*", PICK_COVER);
            } else {
                toast("O'z muqovangiz Vektor Premium'da");
            }
        });
        channelRow = row(context, page, "\uD83D\uDCE2 Kanalni tanlang", v -> pickChannel());
        timeRow = row(context, page, "\u23F0 Hozir joylash", v -> pickTime());
        TextView send = button(context, "Joylash", true, v -> send());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        page.addView(send, lp);
        return fragmentView;
    }

    private void pick(String type, int code) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType(type);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, code);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        boolean video = requestCode == PICK_VIDEO;
        (video ? videoRow : coverRow).setText("Tayyorlanmoqda...");
        Utilities.globalQueue.postRunnable(() -> {
            String path = MediaController.copyFileToCache(uri, video ? "mp4" : "jpg");
            AndroidUtilities.runOnUIThread(() -> {
                if (video) {
                    videoPath = path;
                    videoRow.setText(path != null ? "\u2705 Video tanlandi" : "Video ochilmadi");
                } else {
                    coverPath = path;
                    coverRow.setText(path != null ? "\u2705 Muqova tanlandi" : "Rasm ochilmadi");
                }
            });
        });
    }

    public static ArrayList<TLRPC.Chat> myChannels(int account) {
        ArrayList<TLRPC.Chat> out = new ArrayList<>();
        ArrayList<TLRPC.Dialog> dialogs = org.telegram.messenger.MessagesController.getInstance(account).getAllDialogs();
        for (int i = 0; i < dialogs.size(); i++) {
            long id = dialogs.get(i).id;
            if (id < 0) {
                TLRPC.Chat chat = org.telegram.messenger.MessagesController.getInstance(account).getChat(-id);
                if (ChatObject.isChannelAndNotMegaGroup(chat) && ChatObject.canPost(chat) && ChatObject.getPublicUsername(chat) != null) {
                    out.add(chat);
                }
            }
        }
        return out;
    }

    private void pickChannel() {
        ArrayList<TLRPC.Chat> list = myChannels(currentAccount);
        if (list.isEmpty()) {
            toast("Sizda ochiq (public) kanal topilmadi. Avval Chat bo'limida kanal yarating.");
            return;
        }
        CharSequence[] names = new CharSequence[list.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = list.get(i).title;
        }
        choose("Kanal", names, i -> {
            channel = list.get(i);
            channelRow.setText("\uD83D\uDCE2 " + channel.title);
        });
    }

    private void pickTime() {
        if (!VektorData.isPremium()) {
            toast("Rejalashtirib joylash Vektor Premium'da");
            return;
        }
        Calendar c = Calendar.getInstance();
        showDialog(new DatePickerDialog(getParentActivity(), AlertDialog.THEME_DEVICE_DEFAULT_DARK, (d, y, m, day) -> {
            TimePickerDialog time = new TimePickerDialog(getParentActivity(), AlertDialog.THEME_DEVICE_DEFAULT_DARK, (t, h, min) -> {
                c.set(y, m, day, h, min, 0);
                if (c.getTimeInMillis() < System.currentTimeMillis() + 60000) {
                    schedule = 0;
                    timeRow.setText("\u23F0 Hozir joylash");
                } else {
                    schedule = (int) (c.getTimeInMillis() / 1000);
                    timeRow.setText("\u23F0 " + new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date(c.getTimeInMillis())));
                }
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true);
            time.show();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)));
    }

    private void send() {
        if (videoPath == null || channel == null) {
            toast("Video va kanalni tanlang");
            return;
        }
        StringBuilder caption = new StringBuilder(title.getText().toString().trim());
        String d = description.getText().toString().trim();
        String t = tags.getText().toString().trim();
        if (shorts) {
            t = (t + " #shorts").trim();
        }
        for (String part : new String[]{d, t}) {
            if (part.length() > 0) {
                if (caption.length() > 0) {
                    caption.append("\n\n");
                }
                caption.append(part);
            }
        }
        if (caption.length() > 1024) {
            toast("Matn juda uzun (1024 belgigacha)");
            return;
        }
        SendMessagesHelper.prepareSendingVideo(AccountInstance.getInstance(currentAccount), videoPath, null, coverPath, null,
                -channel.id, null, null, null, null, null, 0, null, true, schedule, 0, false, false,
                caption.toString(), null, 0, 0);
        toast("Yuborilyapti. Kanalda ko'rinadi. Lentada chiqishi uchun kanal Profil \u2192 Kanal ulash orqali ulangan bo'lsin.");
        finishFragment();
    }
}
