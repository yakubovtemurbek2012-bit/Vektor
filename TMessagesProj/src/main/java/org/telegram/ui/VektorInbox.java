package org.telegram.ui;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

import java.util.ArrayList;

/** Watches for new gifts: on the screen while the app is open, as a notification otherwise. */
public class VektorInbox {

    private static final int JOB = 9100;

    private interface Lines {
        void got(ArrayList<String[]> lines);
    }

    // lines "gift \t sender \t sender id \t seconds"
    private static void load(Lines then) {
        long id = VektorData.myId();
        if (id == 0) {
            then.got(null);
            return;
        }
        VektorData.document("gifts/" + id, (doc, error) -> {
            // a missing document means no gifts yet
            if (error != null && !error.contains("404")) {
                then.got(null);
                return;
            }
            ArrayList<String[]> out = new ArrayList<>();
            for (String line : doc.optString("list").split("\n")) {
                if (line.length() > 0) {
                    out.add(line.split("\t"));
                }
            }
            then.got(out);
        });
    }

    private static int gift(String[] line) {
        try {
            int g = Integer.parseInt(line[0]);
            return g >= 0 && g < VektorGifts.GIFTS.length ? g : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String sender(String[] line) {
        return line.length > 1 && line[1].length() > 0 ? line[1] : "Kimdir";
    }

    /** Called when the main screen is built and when the app comes back. */
    public static void check(Activity activity) {
        schedule();
        VektorServer.refresh(null);
        String key = "gifts_seen_" + VektorData.myId();
        load(lines -> {
            if (lines == null) {
                return;
            }
            int seen = VektorData.prefs().getInt(key, -1);
            VektorData.prefs().edit().putInt(key, lines.size()).putInt("gifts_told_" + VektorData.myId(), lines.size()).apply();
            if (seen >= 0 && lines.size() > seen) {
                String[] last = lines.get(lines.size() - 1);
                int g = gift(last);
                if (g >= 0) {
                    VektorGiftView.open(activity, g, sender(last) + " sizga sovg'a yubordi",
                            VektorGifts.GIFTS[g] + " \u00B7 +" + VektorGifts.PRICES[g] + " tanga");
                }
            }
        });
    }

    private static void schedule() {
        Context context = ApplicationLoader.applicationContext;
        JobScheduler jobs = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (jobs != null) {
            jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(context, VektorInboxJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60000L)
                    .build());
        }
    }

    /** The background half. With a server the bot already sends a message, so nothing is shown here. */
    static void background(Runnable done) {
        String key = "gifts_told_" + VektorData.myId();
        VektorServer.refresh(() -> load(lines -> {
            if (lines != null) {
                int told = VektorData.prefs().getInt(key, -1);
                VektorData.prefs().edit().putInt(key, lines.size()).apply();
                if (told >= 0 && !VektorServer.configured()) {
                    for (int i = told; i < lines.size(); i++) {
                        notify(i, lines.get(i));
                    }
                }
            }
            done.run();
        }));
    }

    private static void notify(int number, String[] line) {
        int g = gift(line);
        if (g < 0) {
            return;
        }
        Context context = ApplicationLoader.applicationContext;
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel("vektor_gifts", "Sovg'alar", NotificationManager.IMPORTANCE_HIGH));
            builder = new Notification.Builder(context, "vektor_gifts");
        } else {
            builder = new Notification.Builder(context);
        }
        Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        builder.setSmallIcon(R.drawable.vektor_notif)
                .setContentTitle(sender(line) + " sizga sovg'a yubordi")
                .setContentText(VektorGifts.GIFTS[g] + " \u00B7 " + VektorGifts.PRICES[g] + " tanga")
                .setContentIntent(PendingIntent.getActivity(context, JOB, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true);
        manager.notify(JOB + number, builder.build());
    }
}
