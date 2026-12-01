package com.fadhilmarzuki.myqiblat;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** Penjadual azan asli: satu penggera setAlarmClock untuk item seterusnya (tidak ditangguh oleh Doze / jimat bateri). */
public class AzanScheduler {
    static final String PREF = "myq_azan";
    static final String FIRE = "com.fadhilmarzuki.myqiblat.AZAN_FIRE";
    static final String STOP = "com.fadhilmarzuki.myqiblat.AZAN_STOP";

    static JSONArray load(Context c) {
        try {
            String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("items", null);
            return s == null ? new JSONArray() : new JSONArray(s);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static void save(Context c, JSONArray a) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply();
    }

    /** Ganti keseluruhan jadual (dipanggil oleh app). */
    static void replace(Context c, JSONArray in) {
        long now = System.currentTimeMillis();
        JSONArray keep = new JSONArray();
        for (int i = 0; i < in.length(); i++) {
            JSONObject o = in.optJSONObject(i);
            if (o != null && o.optLong("at") > now + 1000) keep.put(o);
        }
        save(c, keep);
        scheduleNext(c);
    }

    /** Tambah satu item (cth ujian bunyi) tanpa membuang jadual sedia ada. */
    static void add(Context c, JSONObject it) {
        JSONArray a = load(c);
        a.put(it);
        save(c, a);
        scheduleNext(c);
    }

    static long nextAt(Context c) {
        JSONArray a = load(c);
        long now = System.currentTimeMillis(), best = Long.MAX_VALUE;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optBoolean("done")) continue;
            long at = o.optLong("at");
            if (at > now && at < best) best = at;
        }
        return best == Long.MAX_VALUE ? 0 : best;
    }

    static boolean canExact(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= 31) return am.canScheduleExactAlarms();
        return true;
    }

    static PendingIntent fireIntent(Context c) {
        Intent i = new Intent(c, AzanReceiver.class).setAction(FIRE);
        return PendingIntent.getBroadcast(c, 501, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent openApp(Context c, int req) {
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open == null) open = new Intent();
        return PendingIntent.getActivity(c, req, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void scheduleNext(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent op = fireIntent(c);
        long at = nextAt(c);
        if (at == 0) { am.cancel(op); return; }
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, openApp(c, 502)), op);
        } catch (Exception e) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op); }
            catch (Exception e2) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op); }
        }
    }

    /** Dipanggil bila penggera berbunyi: papar semua item yang sudah tiba, kemudian jadualkan seterusnya. */
    static void fireDue(Context c) {
        JSONArray a = load(c), keep = new JSONArray();
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            long at = o.optLong("at");
            boolean done = o.optBoolean("done");
            if (!done && at <= now + 3000) {
                if (now - at < 20 * 60000L) post(c, o);
                try { o.put("done", true); } catch (Exception e) { }
                done = true;
            }
            if (at > now - 86400000L) keep.put(o);
        }
        save(c, keep);
        scheduleNext(c);
        try { MyqWidget.refreshAll(c); } catch (Exception e) { }
    }

    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String[][] ch = {
            {"azan", "Azan", "azan"}, {"azan_subuh", "Azan Subuh", "azan_subuh"},
            {"notif", "Waktu solat (bunyi notifikasi)", ""}, {"nada", "Waktu solat (nada lembut)", "nada"},
            {"getar", "Waktu solat (getar sahaja)", "senyap"}, {"peringatan", "Peringatan awal & sahur", "nada"}};
        for (String[] x : ch) {
            if (nm.getNotificationChannel(x[0]) != null) continue;
            NotificationChannel n = new NotificationChannel(x[0], x[1], x[0].startsWith("azan") ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_DEFAULT);
            n.enableVibration(true);
            n.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            if (x[2].length() > 0) {
                AudioAttributes aa = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
                n.setSound(Uri.parse("android.resource://" + c.getPackageName() + "/raw/" + x[2]), aa);
            }
            nm.createNotificationChannel(n);
        }
    }

    static void post(Context c, JSONObject o) {
        ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        int id = o.optInt("id", (int) (o.optLong("at") / 1000 % 100000));
        String ch = o.optString("ch", "notif");
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_myq)
         .setContentTitle(o.optString("title", "myQiblat"))
         .setContentText(o.optString("body", ""))
         .setWhen(o.optLong("at"))
         .setShowWhen(true)
         .setAutoCancel(true)
         .setCategory(Notification.CATEGORY_ALARM)
         .setVisibility(Notification.VISIBILITY_PUBLIC)
         .setContentIntent(openApp(c, 503));
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MAX);
        Intent stop = new Intent(c, AzanReceiver.class).setAction(STOP).putExtra("nid", id);
        PendingIntent ps = PendingIntent.getBroadcast(c, 600 + (id % 1000), stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(null, "⏹ Hentikan", ps).build());
        nm.notify(id, b.build());
    }
}
