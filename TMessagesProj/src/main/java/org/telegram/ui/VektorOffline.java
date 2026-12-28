package org.telegram.ui;

import android.content.Context;
import android.net.Uri;
import android.view.View;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

/** Videos kept inside the app for watching without internet (Premium). Also their player. */
public class VektorOffline extends VektorFragment {

    private final File file;
    private VektorVideoView video;

    public VektorOffline(File file) {
        this.file = file;
    }

    @Override
    public View createView(Context context) {
        video = new VektorVideoView(context);
        initPadding(video);
        video.setOnClickListener(v -> video.toggle());
        fragmentView = video;
        video.playFile(Uri.fromFile(file));
        return fragmentView;
    }

    @Override
    public void onPause() {
        super.onPause();
        if (video != null) {
            video.pause();
        }
    }

    @Override
    public void onFragmentDestroy() {
        if (video != null) {
            video.release();
        }
        super.onFragmentDestroy();
    }

    private static File dir() {
        File d = new File(ApplicationLoader.applicationContext.getFilesDir(), "vektor_offline");
        d.mkdirs();
        return d;
    }

    static File fileOf(String key) {
        return new File(dir(), key + ".mp4");
    }

    /** Pairs of key and title, newest first. */
    static ArrayList<String[]> list() {
        ArrayList<String[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(VektorData.prefs().getString("offline", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String key = a.getJSONArray(i).getString(0);
                if (fileOf(key).exists()) {
                    out.add(new String[]{key, a.getJSONArray(i).getString(1)});
                }
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    private static void save(ArrayList<String[]> list) {
        JSONArray a = new JSONArray();
        for (String[] r : list) {
            a.put(new JSONArray().put(r[0]).put(r[1]));
        }
        VektorData.prefs().edit().putString("offline", a.toString()).apply();
    }

    static void remove(String key) {
        fileOf(key).delete();
        ArrayList<String[]> l = list();
        save(l);
    }

    /** Copies an already downloaded video into the collection. */
    static void keep(VektorFragment f, File from, String key, String title) {
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            File part = new File(dir(), key + ".part");
            try (InputStream in = new FileInputStream(from); OutputStream o = new FileOutputStream(part)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    o.write(buf, 0, n);
                }
                ok = true;
            } catch (Exception ignore) {
            }
            boolean done = ok && part.renameTo(fileOf(key));
            AndroidUtilities.runOnUIThread(() -> {
                if (done) {
                    ArrayList<String[]> l = list();
                    for (int i = l.size() - 1; i >= 0; i--) {
                        if (l.get(i)[0].equals(key)) {
                            l.remove(i);
                        }
                    }
                    l.add(0, new String[]{key, title});
                    save(l);
                    f.toast("Oflayn to'plamga qo'shildi");
                } else {
                    part.delete();
                    f.toast("Saqlanmadi: xotirada joy yetmasligi mumkin");
                }
            });
        });
    }
}
