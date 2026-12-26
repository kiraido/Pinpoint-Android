package cn.local.pinpoint;

import java.math.BigDecimal;
import static java.lang.Math.*;

/** Offline approximations for geographic degrees. Axis order is always lon, lat. */
final class Coordinates {
    enum Crs {
        WGS("WGS-84", "GPS / 原始经纬度"),
        GCJ("GCJ-02", "高德 / 腾讯常用"),
        BD("BD-09", "百度经纬度");
        final String label, hint;
        Crs(String label, String hint) { this.label = label; this.hint = hint; }
        static Crs restore(String key) {
            for (Crs c : values()) if (c.name().equals(key)) return c;
            return WGS;
        }
    }

    final double lon, lat;
    Coordinates(double lon, double lat) {
        if (!(abs(lon) <= 180 && abs(lat) <= 90))
            throw new IllegalArgumentException("经度须在 ±180° 内，纬度须在 ±90° 内");
        this.lon = lon;
        this.lat = lat;
    }
    static Coordinates parse(String x, String y) {
        return new Coordinates(Point.parse(x,180), Point.parse(y,90));
    }
    static String decimal(double value) {
        return BigDecimal.valueOf(value).setScale(9, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }
    String pair() { return decimal(lon) + "," + decimal(lat); }

    // A coarse applicability guard, not a geographic boundary determination.
    boolean regional() {
        return lon >= 72.004 && lon <= 137.8347 && lat >= 0.8293 && lat <= 55.8271;
    }
    Coordinates convert(Crs from, Crs to) {
        if (from == to) return this;
        if (!regional()) throw new IllegalArgumentException("超出离线换算范围，请核对来源或直接输入 WGS-84");
        Coordinates gcj = from == Crs.WGS ? offset() : from == Crs.BD ? inverse(false) : this;
        Coordinates out = to == Crs.GCJ ? gcj : to == Crs.WGS ? gcj.inverse(true) : gcj.baidu();
        if (!out.regional()) throw new IllegalArgumentException("靠近换算边界，请直接使用 WGS-84");
        return out;
    }

    // Keep the original decimal strings when the source already is WGS-84.
    static String[] forService(String x, String y, Crs crs) {
        Coordinates input = parse(x, y);
        if (crs == Crs.WGS) return Point.pair(x,y).split(",");
        Coordinates out = input.convert(crs, Crs.WGS);
        return new String[]{decimal(out.lon),decimal(out.lat)};
    }

    private static double wave(double t, double a, double b, double p, double q) {
        return (a*sin(PI*t/p) + b*sin(PI*t/q))*2/3;
    }
    private Coordinates offset() {
        double u = lon-105, v = lat-35;
        double shared = wave(u,20,20,1.0/6,0.5);
        double east = 300+u+2*v+0.1*u*(u+v)+0.1*sqrt(abs(u)) + shared
                + wave(u,20,40,1,3) + wave(u,150,300,12,30);
        double north = -100+2*u+3*v+0.2*v*v+0.1*u*v+0.2*sqrt(abs(u)) + shared
                + wave(v,20,40,1,3) + wave(v,160,320,12,30);
        double a = 6378245, e2 = 0.006693421622965943;
        double phi = toRadians(lat), s = sin(phi), k = 1-e2*s*s;
        double n = a/sqrt(k), m = n*(1-e2)/k;
        return new Coordinates(lon+toDegrees(east/(n*cos(phi))), lat+toDegrees(north/m));
    }
    private Coordinates baidu() {
        double frequency = PI*3000/180;
        double radius = hypot(lon,lat)+0.00002*sin(frequency*lat);
        double angle = atan2(lat,lon)+0.000003*cos(frequency*lon);
        return new Coordinates(0.0065+radius*cos(angle),0.006+radius*sin(angle));
    }
    // Invert the selected forward model by correcting its residual in degrees.
    private Coordinates inverse(boolean wgsToGcj) {
        Coordinates guess = this;
        for (int i=0; i<12; i++) {
            Coordinates projected = wgsToGcj ? guess.offset() : guess.baidu();
            double dx = lon-projected.lon, dy = lat-projected.lat;
            if (max(abs(dx),abs(dy)) < 1e-11) return guess;
            guess = new Coordinates(guess.lon+dx,guess.lat+dy);
        }
        throw new IllegalArgumentException("无法可靠换算，请核对输入坐标");
    }
}
