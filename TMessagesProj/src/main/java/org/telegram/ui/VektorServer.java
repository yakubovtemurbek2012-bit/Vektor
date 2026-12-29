package org.telegram.ui;

import android.app.AlertDialog;
import android.content.Context;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/** The optional Vektor server: the bot proves who the user is, then the server writes for them. */
public class VektorServer {

    /** error is null on success. */
    public interface Result {
        void done(String error);
    }

    public static boolean configured() {
        return url().length() > 0;
    }

    private static String url() {
        return VektorData.prefs().getString("server_url", "");
    }

    private static String token() {
        return VektorData.prefs().getString("server_token_" + VektorData.myId(), "");
    }

    /** The admin panel sets the address and the bot name. */
    public static void refresh(Runnable then) {
        VektorData.document("config/server", (doc, error) -> {
            if (error == null) {
                String url = doc.optString("url");
                VektorData.prefs().edit().putString("server_url", url.startsWith("https://") ? url : "")
                        .putString("server_bot", doc.optString("bot")).apply();
            }
            if (then != null) {
                then.run();
            }
        });
    }

    private static JSONObject request(String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url() + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        java.io.InputStream in = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n; in != null && (n = in.read(buffer)) > 0; ) {
            bytes.write(buffer, 0, n);
        }
        return new JSONObject(bytes.toString("UTF-8"));
    }

    private static String explain(String error) {
        switch (error) {
            case "coins":
                return "Tanga yetarli emas";
            case "premium":
                return "Bu Vektor Premium'da";
            case "login":
                VektorData.prefs().edit().remove("server_token_" + VektorData.myId()).apply();
                return "Qaytadan tasdiqlang";
            default:
                return "Server xatosi, keyinroq urinib ko'ring";
        }
    }

    /** A signed request of the logged in user. */
    public static void send(String path, JSONObject body, Result result) {
        new Thread(() -> {
            String error;
            try {
                JSONObject answer = request(path, body.put("token", token()));
                error = answer.has("error") ? explain(answer.optString("error")) : null;
            } catch (Exception e) {
                error = "Internetni tekshiring";
            }
            String message = error;
            AndroidUtilities.runOnUIThread(() -> result.done(message));
        }).start();
    }

    /** Runs then, after confirming the account through the bot if that was not done yet. */
    public static void login(VektorFragment f, Runnable then) {
        if (token().length() > 0) {
            then.run();
            return;
        }
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        f.showDialog(new AlertDialog.Builder(context, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Akkauntni tasdiqlash")
                .setMessage("Xavfsizlik uchun Vektor botiga bir marta \"/start\" xabari yuboriladi. Shunda sizning nomingizdan boshqa odam ish qila olmaydi.")
                .setPositiveButton("Tasdiqlash", (d, w) -> sendStart(f, then))
                .setNegativeButton("Bekor", null)
                .create());
    }

    private static void sendStart(VektorFragment f, Runnable then) {
        int account = UserConfig.selectedAccount;
        org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername req = new org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername();
        req.username = VektorData.prefs().getString("server_bot", "");
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(response instanceof TLRPC.TL_contacts_resolvedPeer) || ((TLRPC.TL_contacts_resolvedPeer) response).users.isEmpty()) {
                f.toast("Bot topilmadi");
                return;
            }
            TLRPC.TL_contacts_resolvedPeer peer = (TLRPC.TL_contacts_resolvedPeer) response;
            MessagesController.getInstance(account).putUsers(peer.users, false);
            byte[] random = new byte[24];
            new SecureRandom().nextBytes(random);
            String nonce = android.util.Base64.encodeToString(random, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of("/start " + nonce,
                    peer.users.get(0).id, null, null, null, false, null, null, null, true, 0, 0, null, false));
            f.toast("Tasdiqlanmoqda...");
            waitFor(f, nonce, then);
        }));
    }

    private static void waitFor(VektorFragment f, String nonce, Runnable then) {
        long id = VektorData.myId();
        new Thread(() -> {
            String token = "";
            for (int i = 0; i < 20 && token.length() == 0; i++) {
                try {
                    Thread.sleep(1500);
                    token = request("/session", new JSONObject().put("nonce", nonce)).optString("token");
                } catch (Exception ignore) {
                }
            }
            String found = token;
            AndroidUtilities.runOnUIThread(() -> {
                if (found.startsWith(id + ".")) {
                    VektorData.prefs().edit().putString("server_token_" + id, found).apply();
                    then.run();
                } else {
                    f.toast("Tasdiqlanmadi, yana urinib ko'ring");
                }
            });
        }).start();
    }
}
