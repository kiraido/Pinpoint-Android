package cn.local.pinpoint;

import java.util.HashSet;
import java.util.Set;

class Check {
    private static int checks;
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++;
    }

    private static void coordinates() {
        for (int max : new int[]{90,180}) {
            for (double v : new double[]{-max,max,0,-1.05,26.58243})
                check(Point.parse(" "+v,max)==v, "parse "+v);
            for (String v : new String[]{"","NaN","Infinity","1,23","--2","1e3",max+".01","-"+max+".01",null}) {
                try {
                    Point.parse(v,max);
                    throw new AssertionError(v);
                } catch (IllegalArgumentException ok) { checks++; }
            }
        }
        check(Point.pair(" −0。00001 "," 0.10 ").equals("-0.00001,0.10"), "plain decimal copy");
        try {
            Point.pair("90","91");
            throw new AssertionError("copy invalid");
        } catch (IllegalArgumentException ok) { checks++; }
    }

    static final class Fake implements Session.Providers {
        final Set<String> records = new HashSet<>(), installed = new HashSet<>();
        boolean network = true, denyRemoval;
        String broken = "";
        int sends, adds;
        double lon, lat;
        void fail(String step) {
            if (broken.equals(step)) throw new SecurityException(step);
        }
        public boolean recorded(String name) { return records.contains(name); }
        public void record(String name, boolean value) {
            if (value) records.add(name); else records.remove(name);
        }
        public boolean hasNetwork() { fail("list"); return network; }
        public void add(String name) {
            fail("add "+name);
            if (!installed.add(name)) throw new AssertionError("duplicate "+name);
            adds++;
        }
        public void enable(String name) { fail("enable "+name); }
        public void send(String name, double x, double y) {
            if (!installed.contains(name)) throw new AssertionError("unexpected "+name);
            fail("send "+name);
            sends++;
            lon=x; lat=y;
        }
        public void remove(String name) {
            if (denyRemoval) throw new SecurityException();
            fail("remove "+name);
            installed.remove(name);
        }
    }

    static void controls() {
        check(Session.problem(true,true,true).isEmpty(), "ready");
        check(Session.problem(false,true,true).contains("开发者"), "mock");
        check(Session.problem(true,false,true).contains("系统定位"), "location");
        check(Session.problem(true,true,false).contains("访问位置"), "permission");
        check(Session.duration(-10).equals("00:00:00"), "negative");
        check(Session.duration(61001).equals("00:01:01"), "minutes");
        check(Session.duration(360000000).equals("100:00:00"), "long session");
        Fake f = new Fake();
        Session s = new Session(f);
        check(s.request(0) && !s.request(1), "debounce");
        check(!s.request(800), "awaiting service");
        check(s.request(5000), "timeout");
        s.requestFailed();
        check(s.status(6000,"").contains("启动失败") && s.request(6000), "retry");
        check(s.begin("111.200","-26",6001), "start");
        check(s.active() && f.sends==2 && f.records.size()==2, "dual");
        check(!s.request(6050), "double tap after dispatch");
        check(s.copy("","").equals("111.200,-26"), "running copy ignores drafts");
        check(s.tick("") && f.sends==4, "second tick");
        check(s.request(7000) && s.begin("112","1",7001), "update");
        check(f.adds==2 && f.lon==112 && f.lat==1, "reuse providers");
        check(s.status(67001,"").contains("00:01:01"), "time retained");
        s.stop(Session.STOPPED);
        check(f.records.isEmpty() && f.installed.isEmpty() && !s.active(), "stop");
        check(s.copy("1","2").equals("1,2"), "idle copy");
        check(!s.tick("") && f.sends==6, "no sends after stop");
        s.stop(Session.STOPPED);
        check(!s.needsCleanup(), "repeated stop");
        check(s.begin("0","0",90000) && s.status(90001,"").contains("00:00:00"), "new timer");
    }

    static void failures() {
        for (String step : new String[]{"add gps","enable gps","send gps"}) {
            Fake f = new Fake();
            f.broken=step;
            Session s=new Session(f);
            check(!s.begin("1","2",0) && f.installed.isEmpty() && f.records.isEmpty(),step);
        }
        for (String step : new String[]{"missing","list","add network","enable network","send network"}) {
            Fake f = new Fake();
            f.network=!step.equals("missing");
            f.broken=step;
            Session s=new Session(f);
            check(s.begin("1","2",0) && s.active() && f.installed.size()==1 &&
                    f.records.contains("gps") && !s.status(1,"").contains("网络"),step);
        }
        Fake f=new Fake();
        Session s=new Session(f);
        s.begin("1","2",0);
        f.broken="send gps";
        check(!s.tick("") && !s.active() && f.records.isEmpty(),"runtime GPS failure");
        f.broken="";
        s.begin("1","2",10);
        check(!s.tick(Session.problem(true,false,true)) && f.installed.isEmpty(),"location off");
        check(s.status(15,"").contains("条件已恢复"),"no stale instruction");
        s.begin("1","2",20);
        check(!s.tick(Session.problem(true,true,false)) && f.installed.isEmpty(),"permission lost");
        s.begin("1","2",30);
        f.denyRemoval=true;
        String issue=Session.problem(false,true,true);
        check(!s.tick(issue) && s.needsCleanup(), "revoked");
        check(s.status(40,issue).contains("清理未完成"), "warning priority");
        int sends=f.sends;
        check(!s.tick("") && f.sends==sends,"late tick after revoked permission");
        check(!s.request(10000) && !s.begin("1","2",10000), "no restart until clean");
        f.denyRemoval=false;
        f.broken="remove network";
        s.retryCleanup();
        check(s.needsCleanup() && f.records.size()==1 && f.records.contains("network"), "partial cleanup");
        check(!s.status(50,"").contains("已清理"), "no premature success");
        f.broken="";
        Session restored=new Session(f);
        check(restored.needsCleanup() && !restored.active() &&
                restored.status(0,"").contains("异常中断"), "recover marker");
        restored.retryCleanup();
        check(!restored.needsCleanup() && f.installed.isEmpty() && f.records.isEmpty(), "manual retry");
        check(restored.status(100,"").contains("已清理"),"success after retry");
        check(!restored.begin(null,"1",0) && f.installed.isEmpty(), "bad intent");
        restored.begin("1","2",100);
        Session restarted = new Session(f);
        check(!restarted.active() && restarted.needsCleanup(), "killed, no automatic restart");
        check(!restarted.tick("") && !restarted.active(),"stale tick after process death");
        restarted.retryCleanup();
        check(f.installed.isEmpty() && !new Session(f).needsCleanup(), "clean relaunch");
    }

    public static void main(String[] args) {
        coordinates();
        int inputs = checks;
        controls();
        failures();
        System.out.println(checks+" passed ("+inputs+" coordinate, "+(checks-inputs)+" session)");
    }
}
