package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Vektor server (Firestore), Telegram channel feed and local lists. */
public class VektorData {

    private static final String PROJECT = "projects/vektor-aee6f/databases/(default)/documents";
    private static final String BASE = "https://firestore.googleapis.com/v1/" + PROJECT;
    private static final String KEY = "AIzaSyC9G2kKO1K7f6c89MjoKqfy32eSozRprBo";
    public static final String SUPPORT_USERNAME = "logotipshop10";
    public static final String OPT_IN_TAG = "#vektor";

    private static final ExecutorService io = Executors.newFixedThreadPool(2);

    public interface Callback<T> {
        void done(T value, String error);
    }

    public static class Item {
        public MessageObject msg;
        public TLRPC.Chat chat;
        public TLRPC.Document doc;
        public String username;
        public boolean premium;

        public int id() {
            return msg.messageOwner.id;
        }

        public String key() {
            return chat.id + "_" + id();
        }

        public String caption() {
            return msg.messageOwner.message == null ? "" : msg.messageOwner.message;
        }

        public String title() {
            String c = caption().trim();
            if (c.length() == 0) {
                return chat.title;
            }
            int n = c.indexOf('\n');
            return n > 0 ? c.substring(0, n) : c;
        }

        public String link() {
            return "https://t.me/" + username + "/" + id();
        }

        public int duration() {
            TLRPC.TL_documentAttributeVideo a = videoAttribute(doc);
            return a == null ? 0 : (int) a.duration;
        }

        public boolean isShort() {
            if (caption().toLowerCase(Locale.ROOT).contains("#shorts")) {
                return true;
            }
            TLRPC.TL_documentAttributeVideo a = videoAttribute(doc);
            return a != null && a.h > a.w && a.duration <= 90;
        }
    }

    public static TLRPC.TL_documentAttributeVideo videoAttribute(TLRPC.Document doc) {
        if (doc != null) {
            for (int i = 0; i < doc.attributes.size(); i++) {
                if (doc.attributes.get(i) instanceof TLRPC.TL_documentAttributeVideo) {
                    return (TLRPC.TL_documentAttributeVideo) doc.attributes.get(i);
                }
            }
        }
        return null;
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("vektor", Context.MODE_PRIVATE);
    }

    public static long myId() {
        return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
    }

    // ---------- local lists: lines "username \t messageId \t title" ----------

    public static ArrayList<String[]> list(String name) {
        ArrayList<String[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs().getString("list_" + name, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONArray r = a.getJSONArray(i);
                out.add(new String[]{r.getString(0), r.getString(1), r.getString(2)});
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    public static void addToList(String name, Item item) {
        ArrayList<String[]> l = list(name);
        String id = String.valueOf(item.id());
        for (int i = l.size() - 1; i >= 0; i--) {
            if (l.get(i)[0].equals(item.username) && l.get(i)[1].equals(id)) {
                l.remove(i);
            }
        }
        l.add(0, new String[]{item.username, id, item.title()});
        while (l.size() > 100) {
            l.remove(l.size() - 1);
        }
        JSONArray a = new JSONArray();
        for (String[] r : l) {
            a.put(new JSONArray().put(r[0]).put(r[1]).put(r[2]));
        }
        prefs().edit().putString("list_" + name, a.toString()).apply();
    }

    public static void clearList(String name) {
        prefs().edit().remove("list_" + name).apply();
    }

    public static ArrayList<String> playlists() {
        ArrayList<String> out = new ArrayList<>();
        for (String s : prefs().getString("playlists", "").split("\n")) {
            if (s.length() > 0) {
                out.add(s);
            }
        }
        return out;
    }

    public static void createPlaylist(String name) {
        ArrayList<String> p = playlists();
        name = name.replace("\n", " ").trim();
        if (name.length() > 0 && !p.contains(name)) {
            p.add(name);
            prefs().edit().putString("playlists", TextUtils.join("\n", p)).apply();
        }
    }

    public static void hide(String key) {
        HashSet<String> s = new HashSet<>(prefs().getStringSet("hidden", new HashSet<String>()));
        s.add(key);
        prefs().edit().putStringSet("hidden", s).apply();
    }

    // ---------- Firestore REST ----------

    private static String http(String method, String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestMethod(method);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
        }
        int code = c.getResponseCode();
        if (code == 404 && "GET".equals(method)) {
            return "{}";
        }
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                b.write(buf, 0, n);
            }
            in.close();
        }
        if (code >= 400) {
            throw new Exception("Server: " + code);
        }
        return b.toString("UTF-8");
    }

    private static <T> void post(Callback<T> cb, T value, String error) {
        AndroidUtilities.runOnUIThread(() -> cb.done(value, error));
    }

    /** Documents of a collection; "_id" holds the document id, the other keys are plain strings. */
    public static void documents(String collection, Callback<ArrayList<JSONObject>> cb) {
        io.execute(() -> {
            try {
                ArrayList<JSONObject> out = new ArrayList<>();
                JSONObject res = new JSONObject(http("GET", BASE + "/" + collection + "?pageSize=300&key=" + KEY, null));
                JSONArray docs = res.optJSONArray("documents");
                for (int i = 0; docs != null && i < docs.length(); i++) {
                    JSONObject d = docs.getJSONObject(i);
                    String name = d.getString("name");
                    JSONObject o = new JSONObject();
                    o.put("_id", name.substring(name.lastIndexOf('/') + 1));
                    JSONObject f = d.optJSONObject("fields");
                    if (f != null) {
                        for (java.util.Iterator<String> it = f.keys(); it.hasNext(); ) {
                            String k = it.next();
                            JSONObject v = f.getJSONObject(k);
                            o.put(k, v.optString(v.keys().next()));
                        }
                    }
                    out.add(o);
                }
                post(cb, out, null);
            } catch (Exception e) {
                post(cb, new ArrayList<JSONObject>(), String.valueOf(e.getMessage()));
            }
        });
    }

    private static JSONObject str(String s) throws Exception {
        return new JSONObject().put("stringValue", s);
    }

    /** Creates a document with a server-side createdAt, as the security rules require. */
    private static void create(String path, JSONObject fields, Callback<Boolean> cb) {
        io.execute(() -> {
            try {
                JSONObject write = new JSONObject()
                        .put("update", new JSONObject().put("name", PROJECT + "/" + path).put("fields", fields))
                        .put("updateTransforms", new JSONArray().put(new JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME")))
                        .put("currentDocument", new JSONObject().put("exists", false));
                http("POST", BASE + ":commit?key=" + KEY, new JSONObject().put("writes", new JSONArray().put(write)).toString());
                post(cb, true, null);
            } catch (Exception e) {
                post(cb, false, String.valueOf(e.getMessage()));
            }
        });
    }

    public static void report(Item item, String reason, Callback<Boolean> cb) {
        try {
            JSONObject f = new JSONObject()
                    .put("channelId", str(String.valueOf(item.chat.id)))
                    .put("messageId", str(String.valueOf(item.id())))
                    .put("reason", str(reason));
            create("reports/" + System.currentTimeMillis() + "_" + new Random().nextInt(1000000), f, cb);
        } catch (Exception e) {
            cb.done(false, e.getMessage());
        }
    }

    public static void registerChannel(String username, Callback<Boolean> cb) {
        try {
            JSONObject f = new JSONObject()
                    .put("username", str(username))
                    .put("ownerId", str(String.valueOf(myId())));
            create("channels/" + username.toLowerCase(Locale.ROOT), f, (ok, error) -> {
                feedTime = 0;
                cb.done(ok, error);
            });
        } catch (Exception e) {
            cb.done(false, e.getMessage());
        }
    }

    // ---------- Premium ----------

    private static long parseTime(String iso) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = f.parse(iso);
            return d == null ? 0 : d.getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    public static boolean isPremium() {
        return prefs().getLong("premium_" + myId(), 0) > System.currentTimeMillis();
    }

    public static long premiumUntil() {
        return prefs().getLong("premium_" + myId(), 0);
    }

    public static void refreshPremium(Runnable done) {
        final long id = myId();
        io.execute(() -> {
            try {
                JSONObject d = new JSONObject(http("GET", BASE + "/premium/" + id + "?key=" + KEY, null));
                JSONObject f = d.optJSONObject("fields");
                long until = 0;
                if (f != null && f.optJSONObject("until") != null) {
                    until = parseTime(f.getJSONObject("until").optString("timestampValue"));
                }
                prefs().edit().putLong("premium_" + id, until).apply();
            } catch (Exception ignore) {
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    private static boolean premiumOwner(String ownerId) {
        try {
            JSONObject d = new JSONObject(http("GET", BASE + "/premium/" + Long.parseLong(ownerId) + "?key=" + KEY, null));
            JSONObject f = d.optJSONObject("fields");
            return f != null && f.optJSONObject("until") != null
                    && parseTime(f.getJSONObject("until").optString("timestampValue")) > System.currentTimeMillis();
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- Telegram ----------

    public static void resolveChannel(int account, String username, Callback<TLRPC.Chat> cb) {
        Object cached = MessagesController.getInstance(account).getUserOrChat(username);
        if (cached instanceof TLRPC.Chat && !((TLRPC.Chat) cached).min) {
            cb.done((TLRPC.Chat) cached, null);
            return;
        }
        TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
        req.username = username;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_contacts_resolvedPeer) {
                TLRPC.TL_contacts_resolvedPeer peer = (TLRPC.TL_contacts_resolvedPeer) response;
                MessagesController.getInstance(account).putUsers(peer.users, false);
                MessagesController.getInstance(account).putChats(peer.chats, false);
                if (!peer.chats.isEmpty()) {
                    cb.done(peer.chats.get(0), null);
                    return;
                }
            }
            cb.done(null, error != null ? error.text : "Kanal topilmadi");
        }));
    }

    /** The owner opts a channel in by writing #vektor in its description. */
    public static void checkOptIn(int account, TLRPC.Chat chat, Callback<Boolean> cb) {
        String key = "optin_" + chat.id;
        if (System.currentTimeMillis() - prefs().getLong(key, 0) < 6 * 3600 * 1000L) {
            cb.done(true, null);
            return;
        }
        TLRPC.TL_channels_getFullChannel req = new TLRPC.TL_channels_getFullChannel();
        req.channel = MessagesController.getInputChannel(chat);
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            boolean ok = false;
            if (response instanceof TLRPC.TL_messages_chatFull) {
                String about = ((TLRPC.TL_messages_chatFull) response).full_chat.about;
                ok = about != null && about.toLowerCase(Locale.ROOT).contains(OPT_IN_TAG);
            }
            if (ok) {
                prefs().edit().putLong(key, System.currentTimeMillis()).apply();
            }
            cb.done(ok, error != null ? error.text : null);
        }));
    }

    private static ArrayList<Item> toItems(int account, TLRPC.messages_Messages res, TLRPC.Chat chat, String username, boolean premium) {
        ArrayList<Item> out = new ArrayList<>();
        MessagesController.getInstance(account).putUsers(res.users, false);
        MessagesController.getInstance(account).putChats(res.chats, false);
        for (int i = 0; i < res.messages.size(); i++) {
            TLRPC.Message m = res.messages.get(i);
            if (m.media == null || m.media.document == null || videoAttribute(m.media.document) == null) {
                continue;
            }
            Item item = new Item();
            item.msg = new MessageObject(account, m, false, true);
            item.chat = chat;
            item.doc = m.media.document;
            item.username = username;
            item.premium = premium;
            out.add(item);
        }
        return out;
    }

    private static void channelVideos(int account, TLRPC.Chat chat, String username, boolean premium, Callback<ArrayList<Item>> cb) {
        TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = MessagesController.getInstance(account).getInputPeer(-chat.id);
        req.q = "";
        req.filter = new TLRPC.TL_inputMessagesFilterVideo();
        req.limit = 30;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.messages_Messages) {
                cb.done(toItems(account, (TLRPC.messages_Messages) response, chat, username, premium), null);
            } else {
                cb.done(new ArrayList<Item>(), error != null ? error.text : null);
            }
        }));
    }

    /** Opens one saved entry. */
    public static void loadOne(int account, String username, int messageId, Callback<Item> cb) {
        resolveChannel(account, username, (chat, err) -> {
            if (chat == null) {
                cb.done(null, err);
                return;
            }
            TLRPC.TL_channels_getMessages req = new TLRPC.TL_channels_getMessages();
            req.channel = MessagesController.getInputChannel(chat);
            req.id.add(messageId);
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                ArrayList<Item> l = response instanceof TLRPC.messages_Messages
                        ? toItems(account, (TLRPC.messages_Messages) response, chat, username, false) : new ArrayList<Item>();
                cb.done(l.isEmpty() ? null : l.get(0), l.isEmpty() ? "Video topilmadi" : null);
            }));
        });
    }

    // ---------- feed ----------

    private static ArrayList<Item> feedCache;
    private static long feedTime;
    private static int feedAccount = -1;
    private static ArrayList<Callback<ArrayList<Item>>> waiting;

    /** All videos of the opted-in channels, subscribed or not. */
    public static void feed(int account, boolean force, Callback<ArrayList<Item>> cb) {
        if (!force && feedCache != null && feedAccount == account && System.currentTimeMillis() - feedTime < 5 * 60 * 1000) {
            cb.done(visible(feedCache), null);
            return;
        }
        if (waiting != null) {
            waiting.add(cb);
            return;
        }
        waiting = new ArrayList<>();
        waiting.add(cb);
        refreshPremium(null);
        documents("blocked", (blocked, e1) -> {
            HashSet<String> blockedIds = new HashSet<>();
            for (JSONObject b : blocked) {
                blockedIds.add(b.optString("_id"));
            }
            documents("channels", (channels, e2) -> {
                if (channels.isEmpty()) {
                    finishFeed(account, new ArrayList<Item>(), blockedIds, e2);
                    return;
                }
                Collections.shuffle(channels);
                int count = Math.min(channels.size(), 25);
                io.execute(() -> {
                    HashMap<String, Boolean> premium = new HashMap<>();
                    for (int i = 0; i < count; i++) {
                        String owner = channels.get(i).optString("ownerId");
                        if (!premium.containsKey(owner)) {
                            premium.put(owner, premiumOwner(owner));
                        }
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        LinkedHashMap<String, Item> all = new LinkedHashMap<>();
                        int[] left = {count};
                        Runnable one = () -> {
                            if (--left[0] == 0) {
                                finishFeed(account, new ArrayList<>(all.values()), blockedIds, null);
                            }
                        };
                        for (int i = 0; i < count; i++) {
                            String username = channels.get(i).optString("username");
                            boolean isPremium = Boolean.TRUE.equals(premium.get(channels.get(i).optString("ownerId")));
                            resolveChannel(account, username, (chat, err) -> {
                                if (chat == null || !ChatObject.isChannel(chat)) {
                                    one.run();
                                    return;
                                }
                                checkOptIn(account, chat, (ok, err2) -> {
                                    if (!ok) {
                                        one.run();
                                        return;
                                    }
                                    channelVideos(account, chat, username, isPremium, (items, err3) -> {
                                        for (Item it : items) {
                                            all.put(it.key(), it);
                                        }
                                        one.run();
                                    });
                                });
                            });
                        }
                    });
                });
            });
        });
    }

    private static void finishFeed(int account, ArrayList<Item> items, HashSet<String> blocked, String error) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (blocked.contains(items.get(i).key())) {
                items.remove(i);
            }
        }
        Collections.sort(items, (a, b) -> b.msg.messageOwner.date - a.msg.messageOwner.date);
        if (error == null) {
            feedCache = items;
            feedTime = System.currentTimeMillis();
            feedAccount = account;
        }
        ArrayList<Callback<ArrayList<Item>>> w = waiting;
        waiting = null;
        if (w != null) {
            for (Callback<ArrayList<Item>> c : w) {
                c.done(visible(items), error);
            }
        }
    }

    private static ArrayList<Item> visible(ArrayList<Item> items) {
        HashSet<String> hidden = new HashSet<>(prefs().getStringSet("hidden", new HashSet<String>()));
        ArrayList<Item> out = new ArrayList<>();
        for (Item i : items) {
            if (!hidden.contains(i.key()) && !hidden.contains("c" + i.chat.id)) {
                out.add(i);
            }
        }
        return out;
    }

    /** Random order, with about every fifth video taken from a Premium channel when there are any. */
    public static ArrayList<Item> mix(ArrayList<Item> items) {
        ArrayList<Item> normal = new ArrayList<>();
        ArrayList<Item> premium = new ArrayList<>();
        for (Item i : items) {
            (i.premium ? premium : normal).add(i);
        }
        Collections.shuffle(normal);
        Collections.shuffle(premium);
        ArrayList<Item> out = new ArrayList<>();
        int n = 0, p = 0;
        while (n < normal.size() || p < premium.size()) {
            if (p < premium.size() && (out.size() % 5 == 0 || n >= normal.size())) {
                out.add(premium.get(p++));
            } else {
                out.add(normal.get(n++));
            }
        }
        return out;
    }
}
