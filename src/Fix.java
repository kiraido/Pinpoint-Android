package cn.local.pinpoint;

import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import static android.Manifest.permission.*;

public class Fix extends Service {
    private static Session current;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static Session session(Context context) {
        if (current == null) current = new Session(new AndroidProviders(context.getApplicationContext()));
        return current;
    }

    static boolean allowed(Context c) {
        try {
            return c.getSystemService(AppOpsManager.class).checkOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(),
                    c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException failure) { return false; }
    }

    static boolean enabled(Context c) {
        try {
            LocationManager m = c.getSystemService(LocationManager.class);
            return Build.VERSION.SDK_INT >= 28 ? m.isLocationEnabled() : m.isProviderEnabled("gps");
        } catch (RuntimeException failure) { return false; }
    }

    static boolean permitted(Context c) {
        return c.checkSelfPermission(ACCESS_COARSE_LOCATION) == 0 ||
                c.checkSelfPermission(ACCESS_FINE_LOCATION) == 0;
    }

    private String problem() {
        return Session.problem(allowed(this), enabled(this), permitted(this));
    }

    public IBinder onBind(Intent intent) { return null; }

    private final Runnable update = new Runnable() {
        public void run() {
            if (session(Fix.this).tick(problem())) handler.postDelayed(this, 1000);
            else finishService();
        }
    };

    private void foreground(String x, String y) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("fix", "模拟定位", NotificationManager.IMPORTANCE_LOW));
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, Main.class), flags);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, Fix.class).setAction("stop"), flags);
        startForeground(7, new Notification.Builder(this, "fix")
                .setSmallIcon(R.drawable.pin).setContentTitle("定点定位 · 正在模拟")
                .setContentText("经度 " + x + "   纬度 " + y)
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_pause, "停止模拟", stop).build());
    }

    public int onStartCommand(Intent intent, int flags, int id) {
        handler.removeCallbacks(update);
        Session s = session(this);
        if (intent == null || "stop".equals(intent.getAction())) {
            s.stop(Session.STOPPED);
        } else {
            try {
                String x = intent.getStringExtra("x"), y = intent.getStringExtra("y");
                foreground(x, y);
                String issue = problem();
                if (!issue.isEmpty()) s.stop(issue);
                else if (s.begin(x, y, SystemClock.elapsedRealtime(), () -> remember(intent, s))) {
                    handler.postDelayed(update, 1000);
                    return START_NOT_STICKY;
                }
            } catch (RuntimeException failure) {
                s.stop("无法启动前台服务，请在应用内检查定位开关和位置权限");
            }
        }
        finishService();
        return START_NOT_STICKY;
    }

    // Only called after the first successful publish for a start/update command.
    // A tick, a permission prompt or a failed command must not create a record.
    private void remember(Intent intent, Session session) {
        try {
            SharedPreferences prefs = getSharedPreferences("point", MODE_PRIVATE);
            String saved = prefs.getString(History.RECORDS, "");
            String next = History.record(saved, prefs.getBoolean(History.ENABLED, true),
                    System.currentTimeMillis(), intent.getStringExtra("source"),
                    intent.getStringExtra("rawX"), intent.getStringExtra("rawY"), session.copy("", ""));
            if (!saved.equals(next)) prefs.edit().putString(History.RECORDS, next).apply();
        } catch (RuntimeException failure) {
            // An optional history write must never stop an active simulation.
            android.util.Log.w("Pinpoint", "Unable to record history");
        }
    }

    private void finishService() {
        handler.removeCallbacks(update);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    public void onDestroy() {
        handler.removeCallbacks(update);
        Session s = session(this);
        if (s.active()) s.stop(Session.STOPPED);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    private static final class AndroidProviders implements Session.Providers {
        private final Context context;
        private final LocationManager location;
        private final SharedPreferences prefs;

        AndroidProviders(Context c) {
            context = c;
            location = c.getSystemService(LocationManager.class);
            prefs = c.getSharedPreferences("point", 0);
        }

        public boolean recorded(String name) { return prefs.getBoolean("owned_" + name, false); }
        public void record(String name, boolean value) {
            prefs.edit().putBoolean("owned_" + name, value).apply();
        }
        public boolean hasNetwork() { return location.getAllProviders().contains(Session.NETWORK); }
        public void add(String name) {
            location.addTestProvider(name, false, Session.GPS.equals(name), false, false,
                    true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
        }
        public void enable(String name) { location.setTestProviderEnabled(name, true); }
        public void send(String name, double lon, double lat) {
            Location point = new Location(name);
            point.setLongitude(lon);
            point.setLatitude(lat);
            point.setAccuracy(3f);
            point.setSpeed(0);
            point.setTime(System.currentTimeMillis());
            point.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            location.setTestProviderLocation(name, point);
        }
        public void remove(String name) {
            if (!allowed(context)) throw new SecurityException();
            location.removeTestProvider(name);
        }
    }
}
