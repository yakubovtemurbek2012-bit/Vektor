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
    /** Videos up to this many seconds are Shorts. */
    public static final int SHORT_SECONDS = 180;

    public static final String[] TOPICS = {"Ta'lim", "Texnologiya", "Sport", "Kulgi", "Musiqa", "Yangiliklar", "O'yinlar", "Oshpazlik", "Ma'rifat", "Bolalar"};
    private static final String[][] WORDS = {
            {"ta'lim", "talim", "dars", "maktab", "universitet", "o'rgan", "kurs", "matematika", "ingliz", "english", "ielts", "урок", "обучен"},
            {"texno", "tech", "dastur", "kod", "python", "java", "android", "iphone", "telefon", "komp", "sun'iy", "startap", "it ", "технолог", "програм"},
            {"sport", "futbol", "football", "boks", "kurash", "gol ", "liga", "ufc", "shaxmat", "футбол", "спорт"},
            {"kulgi", "hazil", "prikol", "komed", "latifa", "meme", "mem ", "юмор", "прикол"},
            {"musiqa", "qo'shiq", "qoshiq", "music", "klip", "konsert", "audio", "muzika", "музык", "песн"},
            {"yangilik", "xabar", "news", "rasmiy", "новост", "kun.uz", "daryo"},
            {"o'yin", "oyin", "game", "pubg", "minecraft", "roblox", "stream", "игр"},
            {"oshpaz", "retsept", "taom", "ovqat", "pishir", "shirinlik", "food", "рецепт", "кухня"},
            {"ma'rifat", "marifat", "hadis", "qur'on", "quron", "islom", "ziyo", "maruza", "ma'ruza", "ustoz", "kitob", "hikmat"},
            {"bolalar", "multfilm", "multik", "ertak", "kids", "мульт", "дет"},
    };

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
        /** Vektor account of the channel's owner, 0 when not connected. */
        public long ownerId;
        private int topic = -2;
        public ArrayList<TLRPC.Document> qualities = new ArrayList<>();
        /** The chosen quality; null means automatic. */
        public TLRPC.Document chosen;

        public TLRPC.Document playDoc() {
            if (chosen != null) {
                return chosen;
            }
            if (saveTraffic()) {
                TLRPC.Document small = doc;
                for (TLRPC.Document d : qualities) {
                    if (d.size < small.size) {
                        small = d;
                    }
                }
                return small;
            }
            return doc;
        }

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
            return duration() <= SHORT_SECONDS;
        }

        /** Index in TOPICS guessed from the words, or -1. */
        public int topic() {
            if (topic == -2) {
                topic = -1;
                String text = (chat.title + " " + username + " " + caption() + " ").toLowerCase(Locale.ROOT)
                        .replace('\u2019', '\'').replace('\u2018', '\'').replace('\u02BB', '\'').replace('\u02BC', '\'');
                int best = 0;
                for (int i = 0; i < WORDS.length; i++) {
                    int score = 0;
                    for (String word : WORDS[i]) {
                        if ((" " + text).contains((word.length() <= 4 ? " " : "") + word)) {
                            score++;
                        }
                    }
                    if (score > best) {
                        best = score;
                        topic = i;
                    }
                }
            }
            return topic;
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

    /** Data saver is on and the phone is not on Wi-Fi. */
    public static boolean saveTraffic() {
        return prefs().getBoolean("saver", false) && !ApplicationLoader.isConnectedToWiFi();
    }

    public static boolean knownOnly() {
        return prefs().getBoolean("known_only", false);
    }

    /** Counts Shorts opened today. */
    public static int countShort(boolean add) {
        String key = "seen_" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        int n = prefs().getInt(key, 0);
        if (add) {
            prefs().edit().putInt(key, ++n).apply();
        }
        return n;
    }

    public static void forgetFeed() {
        feedCache = null;
        feedTime = 0;
        used.clear();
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

    // ---------- Vektor profiles (emoji and cover color) ----------

    public static class Look {
        public int emoji = -1;
        public int color;
    }

    private static final HashMap<Long, Look> looks = new HashMap<>();

    private static final HashMap<Long, ArrayList<Callback<Look>>> asking = new HashMap<>();

    /** Call on the UI thread; many cards of one owner share a single request. */
    public static void look(long ownerId, Callback<Look> cb) {
        Look known = looks.get(ownerId);
        if (known != null) {
            cb.done(known, null);
            return;
        }
        if (ownerId <= 0) {
            cb.done(new Look(), null);
            return;
        }
        ArrayList<Callback<Look>> queue = asking.get(ownerId);
        if (queue != null) {
            queue.add(cb);
            return;
        }
        ArrayList<Callback<Look>> first = new ArrayList<>();
        first.add(cb);
        asking.put(ownerId, first);
        io.execute(() -> {
            Look look = new Look();
            String error = null;
            try {
                JSONObject f = new JSONObject(http("GET", BASE + "/profiles/" + ownerId + "?key=" + KEY, null)).optJSONObject("fields");
                if (f != null) {
                    look.emoji = Integer.parseInt(f.getJSONObject("emoji").optString("stringValue", "-1"));
                    look.color = Integer.parseInt(f.getJSONObject("color").optString("stringValue", "0"));
                    // premium emojis and covers are shown only while Premium lasts
                    if ((look.emoji >= VektorEmoji.FREE || look.color != 0) && !premiumOwner(String.valueOf(ownerId))) {
                        look.color = 0;
                        if (look.emoji >= VektorEmoji.FREE) {
                            look.emoji = -1;
                        }
                    }
                }
            } catch (Exception e) {
                error = String.valueOf(e.getMessage());
            }
            String failed = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (failed == null) {
                    looks.put(ownerId, look);
                }
                asking.remove(ownerId);
                for (Callback<Look> c : first) {
                    c.done(look, failed);
                }
            });
        });
    }

    public static int myEmoji() {
        return prefs().getInt("emoji_" + myId(), -1);
    }

    public static int myCover() {
        return prefs().getInt("cover_" + myId(), 0);
    }

    public static void saveLook(int emoji, int color, Callback<Boolean> cb) {
        final long id = myId();
        prefs().edit().putInt("emoji_" + id, emoji).putInt("cover_" + id, color).apply();
        looks.remove(id);
        io.execute(() -> {
            try {
                JSONObject f = new JSONObject().put("emoji", str(String.valueOf(emoji))).put("color", str(String.valueOf(color)));
                JSONObject write = new JSONObject()
                        .put("update", new JSONObject().put("name", PROJECT + "/profiles/" + id).put("fields", f))
                        .put("updateTransforms", new JSONArray().put(new JSONObject().put("fieldPath", "updatedAt").put("setToServerValue", "REQUEST_TIME")));
                http("POST", BASE + ":commit?key=" + KEY, new JSONObject().put("writes", new JSONArray().put(write)).toString());
                post(cb, true, null);
            } catch (Exception e) {
                post(cb, false, String.valueOf(e.getMessage()));
            }
        });
    }

    // ---------- bookmarks inside a video ----------

    /** Lines "milliseconds \t note". */
    public static ArrayList<String[]> marks(String key) {
        ArrayList<String[]> out = new ArrayList<>();
        for (String line : prefs().getString("marks_" + key, "").split("\n")) {
            String[] p = line.split("\t", 2);
            if (p.length == 2) {
                out.add(p);
            }
        }
        return out;
    }

    public static void addMark(String key, long at, String note) {
        String old = prefs().getString("marks_" + key, "");
        prefs().edit().putString("marks_" + key, old + at + "\t" + note.replace('\n', ' ').replace('\t', ' ') + "\n").apply();
    }

    public static void clearMarks(String key) {
        prefs().edit().remove("marks_" + key).apply();
    }

    // ---------- watch report ----------

    private static String day(int ago) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(System.currentTimeMillis() - ago * 86400000L));
    }

    public static void watched(Item item, int seconds) {
        String d = day(0);
        SharedPreferences.Editor e = prefs().edit();
        e.putInt("watch_" + d, prefs().getInt("watch_" + d, 0) + seconds);
        if (item.topic() >= 0) {
            String k = "topic" + item.topic() + "_" + d;
            e.putInt(k, prefs().getInt(k, 0) + seconds);
        }
        e.apply();
    }

    public static int watchSeconds(int daysAgo) {
        return prefs().getInt("watch_" + day(daysAgo), 0);
    }

    public static int shortsCount(int daysAgo) {
        return prefs().getInt("seen_" + day(daysAgo), 0);
    }

    public static int topicSeconds(int topic) {
        int sum = 0;
        for (int i = 0; i < 7; i++) {
            sum += prefs().getInt("topic" + topic + "_" + day(i), 0);
        }
        return sum;
    }

    /** Topics chosen for "my feed" (Premium). */
    public static boolean likesTopic(int topic) {
        return topic >= 0 && prefs().getBoolean("like_topic" + topic, false);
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
            for (TLRPC.Document d : m.media.alt_documents) {
                TLRPC.TL_documentAttributeVideo a = videoAttribute(d);
                if (a != null && d.mime_type != null && d.mime_type.startsWith("video/")
                        && (a.video_codec == null || !a.video_codec.startsWith("av"))) {
                    item.qualities.add(d);
                }
            }
            item.username = username;
            item.premium = premium;
            Long owner = owners.get(username.toLowerCase(Locale.ROOT));
            item.ownerId = owner != null ? owner : chat.creator ? myId() : 0;
            out.add(item);
        }
        return out;
    }

    static void channelVideos(int account, TLRPC.Chat chat, String username, boolean premium, Callback<ArrayList<Item>> cb) {
        TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = MessagesController.getInstance(account).getInputPeer(-chat.id);
        req.q = "";
        req.filter = new TLRPC.TL_inputMessagesFilterVideo();
        req.limit = 50;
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

    private static class Source {
        TLRPC.Chat chat;
        String username;
        boolean premium;
    }

    /** Owner of every connected channel, by lower-case username. */
    private static final HashMap<String, Long> owners = new HashMap<>();

    /** Channels already shown in this session, so that the next load brings others. */
    private static final HashSet<Long> used = new HashSet<>();

    private static void addSource(LinkedHashMap<Long, Source> into, TLRPC.Chat chat, boolean premium) {
        if (chat == null || !ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.getPublicUsername(chat) == null) {
            return;
        }
        Source s = into.get(chat.id);
        if (s == null) {
            s = new Source();
            s.chat = chat;
            s.username = ChatObject.getPublicUsername(chat);
            into.put(chat.id, s);
        }
        s.premium |= premium;
    }

    /** Up to max channels: not yet shown ones first, in random order. */
    private static ArrayList<Source> pick(LinkedHashMap<Long, Source> from, int max) {
        ArrayList<Source> all = new ArrayList<>(from.values());
        Collections.shuffle(all);
        Collections.sort(all, (a, b) -> (used.contains(a.chat.id) ? 1 : 0) - (used.contains(b.chat.id) ? 1 : 0));
        return new ArrayList<>(all.subList(0, Math.min(max, all.size())));
    }

    /**
     * Videos of public channels: the ones the user follows, the ones Telegram recommends,
     * and the ones connected to Vektor. A forced load adds more channels to what is already there.
     */
    public static void feed(int account, boolean force, Callback<ArrayList<Item>> cb) {
        if (feedAccount != account) {
            feedCache = null;
            feedTime = 0;
            used.clear();
        }
        if (!force && feedCache != null && System.currentTimeMillis() - feedTime < 5 * 60 * 1000) {
            cb.done(visible(feedCache), null);
            return;
        }
        if (waiting != null) {
            waiting.add(cb);
            return;
        }
        waiting = new ArrayList<>();
        waiting.add(cb);
        feedAccount = account;
        refreshPremium(null);
        documents("blocked", (blocked, e1) -> {
            HashSet<String> blockedIds = new HashSet<>();
            for (JSONObject b : blocked) {
                blockedIds.add(b.optString("_id"));
            }
            popularSources(account, popular -> connectedSources(account, connected -> {
                MessagesController controller = MessagesController.getInstance(account);
                LinkedHashMap<Long, Source> followed = new LinkedHashMap<>();
                ArrayList<TLRPC.Dialog> dialogs = controller.getAllDialogs();
                for (int i = 0; i < dialogs.size(); i++) {
                    if (dialogs.get(i).id < 0) {
                        addSource(followed, controller.getChat(-dialogs.get(i).id), false);
                    }
                }
                ConnectionsManager.getInstance(account).sendRequest(new TLRPC.TL_channels_getChannelRecommendations(), (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                    LinkedHashMap<Long, Source> recommended = new LinkedHashMap<>();
                    if (response instanceof TLRPC.messages_Chats) {
                        ArrayList<TLRPC.Chat> chats = ((TLRPC.messages_Chats) response).chats;
                        controller.putChats(chats, false);
                        for (TLRPC.Chat chat : chats) {
                            addSource(recommended, chat, false);
                        }
                    }
                    LinkedHashMap<Long, Source> chosen = new LinkedHashMap<>();
                    for (LinkedHashMap<Long, Source> group : java.util.Arrays.asList(connected, followed, popular, recommended)) {
                        if ((group == recommended || group == popular) && knownOnly()) {
                            continue;
                        }
                        for (Source s : pick(group, group == followed ? 10 : 8)) {
                            addSource(chosen, s.chat, s.premium);
                        }
                    }
                    load(account, new ArrayList<>(chosen.values()), blockedIds);
                }));
            }));
        });
    }

    /** Channels whose owners connected them, Premium ones first. */
    public static void connectedChannels(int account, Callback<ArrayList<Item>> cb) {
        connectedSources(account, sources -> {
            ArrayList<Item> out = new ArrayList<>();
            for (Source s : sources.values()) {
                Item i = new Item();
                i.chat = s.chat;
                i.username = s.username;
                i.premium = s.premium;
                out.add(i);
            }
            Collections.sort(out, (a, b) -> (b.premium ? 1 : 0) - (a.premium ? 1 : 0));
            cb.done(out, null);
        });
    }

    private interface Sources {
        void accept(LinkedHashMap<Long, Source> sources);
    }

    /** Finds the channels by username; a slow answer does not hold back the rest for more than 8 s. */
    private static void resolveAll(int account, ArrayList<String> names, ArrayList<Boolean> premium, Sources done) {
        LinkedHashMap<Long, Source> out = new LinkedHashMap<>();
        if (names.isEmpty()) {
            done.accept(out);
            return;
        }
        int[] left = {names.size()};
        boolean[] sent = {false};
        Runnable finish = () -> {
            if (!sent[0]) {
                sent[0] = true;
                done.accept(out);
            }
        };
        AndroidUtilities.runOnUIThread(finish, 8000);
        for (int i = 0; i < names.size(); i++) {
            boolean isPremium = premium != null && premium.get(i);
            resolveChannel(account, names.get(i), (chat, err) -> {
                if (chat != null && !sent[0]) {
                    addSource(out, chat, isPremium);
                }
                if (--left[0] == 0) {
                    finish.run();
                }
            });
        }
    }

    /** Popular channels chosen in the admin panel. */
    private static void popularSources(int account, Sources done) {
        documents("popular", (list, e) -> {
            Collections.shuffle(list);
            ArrayList<String> names = new ArrayList<>();
            for (int i = 0; i < list.size() && names.size() < 10; i++) {
                String name = list.get(i).optString("username");
                if (name.length() > 0) {
                    names.add(name);
                }
            }
            resolveAll(account, names, null, done);
        });
    }

    private static void connectedSources(int account, Sources done) {
        documents("channels", (channels, e) -> {
            for (JSONObject c : channels) {
                try {
                    owners.put(c.optString("_id"), Long.parseLong(c.optString("ownerId")));
                } catch (Exception ignore) {
                }
            }
            Collections.shuffle(channels);
            int count = Math.min(channels.size(), 8);
            io.execute(() -> {
                ArrayList<String> names = new ArrayList<>();
                ArrayList<Boolean> premium = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    names.add(channels.get(i).optString("username"));
                    premium.add(premiumOwner(channels.get(i).optString("ownerId")));
                }
                AndroidUtilities.runOnUIThread(() -> resolveAll(account, names, premium, done));
            });
        });
    }

    private static void load(int account, ArrayList<Source> sources, HashSet<String> blocked) {
        LinkedHashMap<String, Item> found = new LinkedHashMap<>();
        if (sources.isEmpty()) {
            finishFeed(account, found, blocked);
            return;
        }
        int[] left = {sources.size()};
        boolean[] sent = {false};
        Runnable finish = () -> {
            if (!sent[0]) {
                sent[0] = true;
                finishFeed(account, found, blocked);
            }
        };
        // a slow channel (flood wait) must not hold back the others
        AndroidUtilities.runOnUIThread(finish, 10000);
        for (Source s : sources) {
            used.add(s.chat.id);
            channelVideos(account, s.chat, s.username, s.premium, (items, error) -> {
                for (Item it : items) {
                    found.put(it.key(), it);
                }
                if (--left[0] == 0) {
                    finish.run();
                }
            });
        }
    }

    private static void finishFeed(int account, LinkedHashMap<String, Item> found, HashSet<String> blocked) {
        boolean nothingNew = found.isEmpty();
        if (feedCache != null) {
            for (Item it : feedCache) {
                if (!found.containsKey(it.key()) && found.size() < 1500) {
                    found.put(it.key(), it);
                }
            }
        }
        ArrayList<Item> items = new ArrayList<>(found.values());
        for (int i = items.size() - 1; i >= 0; i--) {
            if (blocked.contains(items.get(i).key())) {
                items.remove(i);
            }
        }
        Collections.sort(items, (a, b) -> b.msg.messageOwner.date - a.msg.messageOwner.date);
        if (feedAccount == account && !items.isEmpty()) {
            feedCache = items;
            feedTime = System.currentTimeMillis();
        }
        ArrayList<Callback<ArrayList<Item>>> w = waiting;
        waiting = null;
        if (w != null) {
            for (Callback<ArrayList<Item>> c : w) {
                c.done(visible(items), nothingNew && items.isEmpty() ? "Video topilmadi" : null);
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
        if (isPremium()) {
            Collections.sort(normal, (a, b) -> (likesTopic(b.topic()) ? 1 : 0) - (likesTopic(a.topic()) ? 1 : 0));
        }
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
