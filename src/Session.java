package cn.local.pinpoint;

import java.util.Locale;

// Activity and service share one session on the main thread. Only the two
// provider flags survive process death. Never resume simulation automatically.
final class Session {
    static final String GPS = "gps", NETWORK = "network";
    static final String STOPPED = "已停止模拟";
    private static final String SELECT_APP = "请在开发者选项中选择「定点定位」";
    private static final String LOCATION_OFF = "请开启系统定位";
    private static final String NO_PERMISSION = "请允许使用期间访问位置";
    interface Providers {
        boolean recorded(String name);
        void record(String name, boolean owned);
        boolean hasNetwork();
        void add(String name);
        void enable(String name);
        void send(String name, double lon, double lat);
        void remove(String name);
    }

    private final Providers providers;
    private boolean gps, network, active;
    private long started, pendingUntil, nextRequest;
    private String x, y, message = "";
    private double longitude, latitude;

    Session(Providers providers) {
        this.providers = providers;
        gps = providers.recorded(GPS);
        network = providers.recorded(NETWORK);
    }

    boolean active() { return active; }
    boolean hasNetwork() { return network && active; }
    String elapsed(long now) { return duration(now - started); }
    boolean matches(String[] wgs) {
        return active && longitude == Point.parse(wgs[0],180) && latitude == Point.parse(wgs[1],90);
    }
    boolean pending(long now) { return now < pendingUntil; }
    boolean needsCleanup() { return !active && (gps || network); }
    boolean busy(long now) { return now < pendingUntil || now < nextRequest; }
    boolean request(long now) {
        if (needsCleanup() || busy(now)) return false;
        pendingUntil = now + 5000;
        nextRequest = now + 700;
        return true;
    }

    void requestFailed() {
        pendingUntil = 0;
        if (!active) message = "启动失败，请检查位置权限后重试";
    }

    static String problem(boolean allowed, boolean enabled, boolean permission) {
        if (!allowed) return SELECT_APP;
        if (!enabled) return LOCATION_OFF;
        if (!permission) return NO_PERMISSION;
        return "";
    }

    private void attach(String name) {
        providers.add(name);
        if (GPS.equals(name)) gps = true; else network = true;
        // If enabling fails, the provider still needs to be removed.
        providers.record(name, true);
        providers.enable(name);
    }

    private boolean detach(String name) {
        try {
            providers.remove(name);
            providers.record(name, false);
            if (GPS.equals(name)) gps = false; else network = false;
            return true;
        } catch (RuntimeException failure) {
            return false;
        }
    }

    boolean begin(String lon, String lat, long now) {
        return begin(lon, lat, now, () -> {});
    }

    boolean begin(String lon, String lat, long now, Runnable onSubmitted) {
        pendingUntil = 0;
        if (needsCleanup()) return false;
        try {
            longitude = Point.parse(lon, 180);
            latitude = Point.parse(lat, 90);
            x = lon.trim();
            y = lat.trim();
            if (!gps) attach(GPS);
            if (!network) {
                try {
                    if (providers.hasNetwork()) attach(NETWORK);
                } catch (RuntimeException unavailable) {
                    if (network && !detach(NETWORK)) return stop("网络定位初始化失败");
                }
            }
            if (!active) started = now;
            if (!publish()) return false;
        } catch (RuntimeException failure) {
            return stop("启动失败，请检查模拟位置授权和系统定位");
        }
        // Report only explicit submissions, never the periodic refresh.
        onSubmitted.run();
        return true;
    }

    boolean tick(String problem) {
        if (!active) return false;
        if (!problem.isEmpty()) return stop(problem);
        return publish();
    }

    private boolean publish() {
        try {
            providers.send(GPS, longitude, latitude);
        } catch (RuntimeException failure) {
            return stop("GPS 更新失败，请检查系统定位和授权");
        }
        if (network) {
            try {
                providers.send(NETWORK, longitude, latitude);
            } catch (RuntimeException failure) {
                if (!detach(NETWORK)) return stop("网络定位更新失败");
            }
        }
        active = true;
        message = "";
        return true;
    }

    boolean stop(String reason) {
        active = false;
        pendingUntil = 0;
        message = reason;
        if (gps) detach(GPS);
        if (network) detach(NETWORK);
        return false;
    }

    void retryCleanup() {
        if (!needsCleanup()) return;
        stop("清理重试失败");
        if (!needsCleanup()) message = "已清理测试定位，请确认系统定位正常";
    }

    static String duration(long millis) {
        long s = Math.max(0, millis) / 1000;
        return String.format(Locale.ROOT, "%02d:%02d:%02d", s/3600, s/60%60, s%60);
    }

    String coordinates() { return "经度 " + x + "   纬度 " + y; }
    String copy(String inputX, String inputY) {
        return active ? Point.pair(x, y) : Point.pair(inputX, inputY);
    }

    String status(long now, String problem) {
        if (needsCleanup()) {
            String reason = message.isEmpty() ? "上次模拟可能异常中断" : message;
            return reason + "\n清理未完成 (" + (gps ? "GPS" : "") +
                    (network ? (gps ? " + 网络" : "网络") : "") +
                    ")\n请选中「定点定位」后重试清理。如定位仍异常，请取消模拟授权并重启手机。";
        }
        if (now < pendingUntil) return active ? "正在更新坐标…" : "正在启动…";
        if (active) return "模拟中  ·  GPS" + (network ? " + 网络" : "") +
                "  ·  " + duration(now - started) + "\nWGS-84  ·  " + coordinates();
        if (!problem.isEmpty()) return "待设置  ·  " + problem;
        if (SELECT_APP.equals(message) || LOCATION_OFF.equals(message) || NO_PERMISSION.equals(message))
            return "已停止模拟，条件已恢复，可重新开始";
        return message.isEmpty() ? "准备就绪" : message;
    }
}
