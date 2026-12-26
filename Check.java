package cn.local.pinpoint;

import java.util.HashSet;
import java.util.Set;
import cn.local.pinpoint.Coordinates.Crs;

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
        invalid(()->Point.parse("180.0000000000000001",180),"longitude rounding");
        invalid(()->Point.parse("-90.00000000000000001",90),"latitude rounding");
        invalid(()->Point.parse("0".repeat(129),180),"too long");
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

    static void pair(String text,String x,String y,boolean ambiguous,boolean reversed) {
        PairReader p=PairReader.read(text);
        check(p.x.equals(x)&&p.y.equals(y)&&p.ambiguous==ambiguous&&p.reversed==reversed,
                "recognition: "+text+" => "+p.display());
    }
    static void invalid(Runnable action,String name) {
        try { action.run(); throw new AssertionError("accepted invalid "+name); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    static void recognition() {
        pair("111.840123,26.580456","111.840123","26.580456",false,false);
        pair("经度：111.840123 纬度：26.580456","111.840123","26.580456",false,false);
        pair("111.84 26.58","111.84","26.58",false,false);
        pair("26.58\t111.84","111.84","26.58",false,true);
        pair("26.58\n111.84","111.84","26.58",false,true);
        pair("纬度:26.58经度:111.84","111.84","26.58",false,true);
        pair("经度：１１１．８４，纬度：２６．５８","111.84","26.58",false,false);
        pair("LAT=20; Lng=72","72","20",false,true);
        pair("longItude: 77, latitude: 12","77","12",false,false);
        pair("东经111度50分24秒 北纬26度34分48秒","111.84","26.58",false,false);
        pair("111°50′24″E 26°34′48″N","111.84","26.58",false,false);
        pair("S 26° 34' 48\" , W 111° 50' 24\"","-111.84","-26.58",false,true);
        pair("西经 75°30′ 南纬 15°45′","-75.5","-15.75",false,false);
        pair("经度:75W，纬度:15S","-75","-15",false,false);
        pair("−0°30′, 111°30.6′","111.51","-0.5",false,true);
        pair("180°0′0″,90°0′0″","180","90",false,false);
        pair("E 90 N 89","90","89",false,false);
        pair("-80,40","-80","40",true,false);
        pair("90 30","90","30",true,false);
        pair("0,0","0","0",false,false);
        pair("-.5,120.0","120","-0.5",false,true);
        pair("N26°34'48.36\" E111°50'24\"","111.84","26.5801",false,true);
        pair("111° 50′ 24″ 26° 34′ 48″","111.84","26.58",false,false);
        pair("经度 111.84\n纬度 26.58","111.84","26.58",false,false);
        pair("南纬26.58，西经111.84","-111.84","-26.58",false,true);
        pair("26°34′48″N,111°50′24″E","111.84","26.58",false,true);
        for(String s:new String[]{null,"","1","11,","11,,12","1 2 3","111.84,26.58,123","纬度111,经度26",
                "北纬26,南纬22","0,181","91,91","111°60′,26","111°30′60″,26","111°30.5′1″,26",
                "111.5°1′,26","180°0′1″,0","E-111,26","W+111,26","E111W,26","东经111,北纬-26",
                "111,90°0′0.1″","26e2,10","NaN,10","12,Infinity","地点123 111.84 26.58",
                "111°30′-1″,26","1 E 2","https://maps.example/?loc=111,26","123,10 extra", "1".repeat(513)})
            invalid(()->PairReader.read(s),s);
    }
    static void near(Coordinates p,double x,double y,double tolerance,String name) {
        check(Math.abs(p.lon-x)<tolerance && Math.abs(p.lat-y)<tolerance,name+" "+p.pair());
    }
    static void conversions() {
        // Public forward vectors: https://github.com/wandergis/coordtransform
        Coordinates ref=new Coordinates(116.404,39.915);
        near(ref.convert(Crs.WGS,Crs.GCJ),116.41024449916938,39.91640428150164,1e-9,"GPS to GCJ");
        near(ref.convert(Crs.GCJ,Crs.BD),116.41036949371029,39.92133699351022,1e-9,"GCJ to BD");
        String[] gps=Coordinates.forService("116.41024449916938","39.91640428150164",Crs.GCJ);
        near(Coordinates.parse(gps[0],gps[1]),116.404,39.915,1e-8,"GCJ service");
        Coordinates bd=ref.convert(Crs.WGS,Crs.BD);
        String[] fromBd=Coordinates.forService(Coordinates.decimal(bd.lon),Coordinates.decimal(bd.lat),Crs.BD);
        near(Coordinates.parse(fromBd[0],fromBd[1]),116.404,39.915,1e-8,"BD service");
        String[] legacy=Coordinates.forService("-0.00000000001","0.10",Crs.restore(null));
        check(legacy[0].equals("-0.00000000001")&&legacy[1].equals("0.10"),"1.1 prefs preserved");
        check(Crs.restore("BD")==Crs.BD&&Crs.restore("GCJ")==Crs.GCJ&&Crs.restore("?")==Crs.WGS,"restore crs");
        check(Coordinates.decimal(0.0000001).equals("0.0000001"),"no exponent");
        check(Coordinates.decimal(-0.00000000001).equals("0"),"no negative zero");
        invalid(()->Coordinates.forService("181","30",Crs.GCJ),"bad longitude");
        invalid(()->Coordinates.forService("111","91",Crs.BD),"bad latitude");
        invalid(()->new Coordinates(Double.NaN,0),"NaN");
        invalid(()->new Coordinates(-122,37).convert(Crs.WGS,Crs.BD),"outside regional bounds");
        invalid(()->Coordinates.forService("-122","37",Crs.GCJ),"outside service bounds");
        invalid(()->new Coordinates(137.8347,40).convert(Crs.WGS,Crs.GCJ),"edge");
        check(Coordinates.forService("-122","37",Crs.WGS)[0].equals("-122"),"WGS global");
        for(Coordinates p:new Coordinates[]{ref,new Coordinates(111.84,26.58),new Coordinates(105,35),
                new Coordinates(121.4737,31.2304),new Coordinates(87.62,43.82),new Coordinates(113.26,23.13)}){
            for(Crs source:Crs.values()) for(Crs target:Crs.values()){
                Coordinates q=p.convert(source,target);
                near(q.convert(target,source),p.lon,p.lat,1e-8,source+" via "+target);
            }
        }
        PairReader raw=PairReader.read("北纬26度34分48秒 东经111度50分24秒");
        String[] wgs=Coordinates.forService(raw.x,raw.y,Crs.GCJ);
        Fake f=new Fake();
        Session live=new Session(f);
        check(live.begin(wgs[0],wgs[1],0),"recognized pair starts");
        near(new Coordinates(f.lon,f.lat).convert(Crs.WGS,Crs.GCJ),111.84,26.58,1e-8,"actual sent");
        check(live.copy(raw.x,raw.y).equals(wgs[0]+","+wgs[1]),"copy actual WGS");
        String[] repeat=Coordinates.forService(raw.x,raw.y,Crs.GCJ);
        check(live.begin(repeat[0],repeat[1],1000)&&live.copy("","").equals(wgs[0]+","+wgs[1]),"no double conversion");
        live.stop(Session.STOPPED);
    }
    static void history() {
        check(new History(null).size()==0 && new History("").size()==0,"empty history on upgrade");
        History h=new History("");
        History.Entry first=new History.Entry(100,Crs.GCJ,"111.84","26.58");
        h.add(first);
        h.add(new History.Entry(101,Crs.BD,"111.84","26.58"));
        h.add(new History.Entry(102,Crs.WGS,"111.84","26.58"));
        check(h.size()==3,"sources are distinct");
        check(h.get(0).source==Crs.WGS && h.get(2).source==Crs.GCJ,"latest first");
        h.add(new History.Entry(103,Crs.GCJ,"+111.8400","26.580"));
        check(h.size()==3 && h.get(0).time==103 && h.get(0).source==Crs.GCJ,"numeric duplicate moves up");
        check(h.get(0).pair().equals("+111.8400,26.580"),"last input spelling");
        check(h.get(0).wgs().equals(first.wgs()),"converted value stable");
        check(!h.remove(first),"stale delete does not erase resubmission");
        String encoded=h.encode();
        History loaded=new History(encoded);
        check(loaded.encode().equals(encoded),"restart round trip");
        check(loaded.get(0).wgs().equals("111.83464678,26.58354945"),"GCJ history recall");
        check(loaded.get(2).wgs().equals("111.828202167,26.577218321"),"BD history recall");
        check(loaded.remove(h.get(1)) && loaded.size()==2 && loaded.get(1).source==Crs.BD,"delete one");
        check(!loaded.remove(h.get(1)) && loaded.size()==2,"repeat delete");
        check(new History(loaded.encode()).size()==2,"deletion survives reload");
        History dirty=new History("bad\n-1,WGS,0,1\n5,GCJ,-122,37\n1,NEW,0,0\n"+
                "3,WGS,1,91\n4,WGS,1,2,3\n"+encoded+encoded+"broken,WGS,0,0\n");
        check(dirty.encode().equals(encoded),"skip corrupt rows and duplicate records");
        History bounded=new History("");
        for(int i=0;i<History.LIMIT+3;i++)
            bounded.add(new History.Entry(i+1,Crs.WGS,Integer.toString(i),"-0.000"));
        check(bounded.size()==50 && bounded.get(49).x.equals("3"),"evict oldest");
        bounded.add(new History.Entry(1,Crs.WGS,"3.0","0"));
        check(bounded.size()==50 && bounded.get(0).x.equals("3.0") && bounded.get(49).x.equals("4"),
                "duplicate at capacity, clock rollback and signed zero");
        check(new History(bounded.encode()+encoded).size()==50,"bound restored history");
        History precision=new History("");
        precision.add(new History.Entry(1,Crs.WGS,"0.00000000000000001","−90"));
        precision.add(new History.Entry(2,Crs.WGS,"0.00000000000000002","-90"));
        check(precision.size()==2 && precision.get(1).y.equals("-90"),"precision and unicode sign");
        check(History.record(encoded,false,104,"GCJ","111","26","111,26").equals(encoded),"disabled");
        check(History.record(encoded,true,104,"GCJ","111","26","111,26").equals(encoded),"wrong published value");
        invalid(()->new History.Entry(1,Crs.WGS,"1\n2","3"),"injected delimiter");
        invalid(()->new History.Entry(1,Crs.BD,"181","30"),"invalid history longitude");

        Fake f=new Fake();
        Session s=new Session(f);
        String[] data={""};
        int[] calls={0};
        Runnable save=()->{
            calls[0]++;
            data[0]=History.record(data[0],true,100+calls[0],first.source.name(),first.x,first.y,s.copy("",""));
        };
        f.broken="send gps";
        check(!s.begin(first.wgsX,first.wgsY,0,save) && calls[0]==0,"failed start excluded");
        f.broken="";
        check(s.begin(first.wgsX,first.wgsY,10,save) && calls[0]==1,"start stored once");
        check(new History(data[0]).get(0).pair().equals(first.pair()),"raw input stored, not WGS twice");
        for(int i=0;i<120;i++)s.tick("");
        check(calls[0]==1,"ticks never record");
        check(s.begin(first.wgsX,first.wgsY,500,save) && calls[0]==2 &&
                new History(data[0]).size()==1 && new History(data[0]).get(0).time==102,"successful update");
        data[0]="";
        check(s.tick("") && data[0].isEmpty() && s.copy("","").equals(first.wgs()),"clear while running");
        f.broken="send gps";
        check(!s.begin("111","26",1000,save) && calls[0]==2 && data[0].isEmpty(),"failed update excluded");
        f.broken="send network";
        check(s.begin(first.wgsX,first.wgsY,1500,save) && calls[0]==3,"GPS fallback recorded");
        s.stop(Session.STOPPED);
        check(calls[0]==3 && new History(data[0]).size()==1,"stop preserves history");
    }
    public static void main(String[] args) {
        coordinates();
        int inputs = checks;
        controls();
        failures();
        int previous=checks;
        recognition();
        int pairs=checks-previous;
        conversions();
        int beforeHistory=checks;
        history();
        System.out.println(checks+" passed ("+inputs+" coordinate, "+(previous-inputs)+" session, "+
                pairs+" recognition, "+(beforeHistory-previous-pairs)+" conversion, "+
                (checks-beforeHistory)+" history)");
    }
}
