package cn.local.pinpoint;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.content.*;
import android.os.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
    ActivityController<Main> controller;
    Main a;
    @Before public void start(){
        controller=Robolectric.buildActivity(Main.class).setup();
        a=controller.get();
        idle();
    }
    void idle(){shadowOf(Looper.getMainLooper()).idle();}
    void snap(String key)throws Exception{
        idle();
        View v=a.root;
        assertTrue(v.getWidth()>0);
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream("snapshots/"+key+".png")){
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));
        }
    }
    @Test public void first()throws Exception{
        a.sources[1].performClick();
        a.fill("111.840123","26.580456");
        assertTrue(a.previewValue.getText().toString().startsWith("111.834770013"));
        snap("first");
    }

    static class FakeProviders implements Session.Providers {
        boolean block;
        public boolean recorded(String key){ return false; }
        public void record(String key,boolean value){}
        public boolean hasNetwork(){return true;}
        public void add(String key){}
        public void enable(String key){}
        public void send(String key,double x,double y){}
        public void remove(String key){if(block)throw new SecurityException();}
    }
    void allow(){
        shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.POST_NOTIFICATIONS);
        a.render();
    }
    void standard(){
        allow();
        a.sources[1].performClick();
        a.fill("111.840123","26.580456");
        a.render();
    }
    void history(){
        History h=new History("");
        long now=System.currentTimeMillis();
        h.add(new History.Entry(now-86400000,Coordinates.Crs.WGS,"111.817536","26.572183"));
        h.add(new History.Entry(now-86000000,Coordinates.Crs.BD,"111.862135","26.605678"));
        h.add(new History.Entry(now-4500000,Coordinates.Crs.WGS,"111.853246","26.591234"));
        h.add(new History.Entry(now-120000,Coordinates.Crs.GCJ,"111.840123","26.580456"));
        a.prefs.edit().putString(History.RECORDS,h.encode()).apply();
    }
    @Test public void runningAndDraft()throws Exception{
        standard();
        assertTrue(Fix.permitted(a));
        snap("ready");
        assertEquals("定位就绪",a.heroTitle.getText().toString());
        FakeProviders f=new FakeProviders();
        a.session=new Session(f);
        String[] w=Coordinates.forService(a.x(),a.y(),a.crs);
        assertTrue(a.session.begin(w[0],w[1],SystemClock.elapsedRealtime()-1096000));
        a.render();
        assertTrue(a.previewTitle.getText().toString().contains("已生效"));
        assertEquals(View.VISIBLE,a.stop.getVisibility());
        snap("active");
        assertEquals(a.start.getHeight(),a.stop.getHeight());
        a.recall(new History.Entry(1,Coordinates.Crs.BD,"111.862135","26.605678"));
        assertTrue(a.previewTitle.getText().toString().contains("待更新"));
        snap("draft");
        ClipboardManager cb=a.getSystemService(ClipboardManager.class);
        a.heroLink.performClick();
        assertEquals(w[0]+","+w[1],cb.getPrimaryClip().getItemAt(0).getText().toString());
        a.copyPoint();
        assertEquals("111.862135,26.605678",cb.getPrimaryClip().getItemAt(0).getText().toString());
        a.clearInput();
        assertTrue(a.session.active());
        f.block=true;
        a.session.stop(Session.STOPPED);
        a.render();
        assertEquals(View.VISIBLE,a.retry.getVisibility());
        assertEquals(View.GONE,a.start.getVisibility());
        snap("cleanup");
        f.block=false;
        a.session.retryCleanup();
        a.render();
        assertEquals(View.GONE,a.retry.getVisibility());
    }
    @Test public void tabsAndHistory()throws Exception{
        history();
        standard();
        a.navigation[1].performClick();
        snap("history");
        assertFalse(a.actionRow.isShown());
        ListView list=(ListView)a.history.getChildAt(1);
        assertEquals(4,list.getCount());
        assertTrue(list.getChildCount()>=3);
        LinearLayout row=(LinearLayout)((LinearLayout)list.getChildAt(2)).getChildAt(1);
        row.getChildAt(0).performClick();idle();
        assertEquals(Main.HOME,a.page);
        assertEquals(Coordinates.Crs.BD,a.crs);
        assertEquals("111.862135",a.x());
        assertFalse(a.session.active());
        a.navigation[2].performClick();
        snap("settings");
        a.onBackPressed();
        assertEquals(Main.HOME,a.page);
        a.navigation[1].performClick();idle();
        row=(LinearLayout)((LinearLayout)list.getChildAt(0)).getChildAt(1);
        row.getChildAt(1).performClick();idle();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();idle();
        assertEquals(3,list.getCount());
        ((LinearLayout)a.history.getChildAt(0)).getChildAt(1).performClick();idle();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();idle();
        assertEquals(0,list.getCount());
        assertEquals("111.862135",a.x());
    }
    @Test public void nightPreservesDraft()throws Exception{
        standard();
        a.select(Main.SETTINGS);
        a.prefs.edit().putBoolean("dark",true).apply();
        controller.recreate();idle();a=controller.get();
        assertTrue(a.dark);
        assertEquals(Main.SETTINGS,a.page);
        assertEquals(Coordinates.Crs.GCJ,a.crs);
        assertEquals("111.840123",a.x());
        snap("darksettings");
        a.select(Main.HOME);
        snap("dark");
        history();a.select(Main.HISTORY);snap("darkhistory");
    }
    @Test public void conversionsAndPaste()throws Exception{
        standard();a.conversions();idle();
        AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());dialog.dismiss();idle();
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("example","纬度26.58 经度111.84"));
        a.paste();idle();
        dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(-1).performClick();idle();
        assertEquals("111.84",a.x());assertEquals("26.58",a.y());
        a.swap();a.begin();idle();
        dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(-1).performClick();idle();
        assertEquals("111.84",a.x());assertFalse(a.session.active());
    }
    @Test @Config(qualifiers="w320dp-h568dp-mdpi") public void smallScreen()throws Exception{
        standard();snap("compact");
        assertTrue(a.start.isShown() && a.nav.isShown());
        assertTrue(a.home.getHeight()>0);
        assertTrue(a.home.canScrollVertically(1));
        a.home.fullScroll(View.FOCUS_DOWN);idle();
        assertTrue(a.previewValue.isShown());
    }

    @Test @Config(sdk=26,qualifiers="w360dp-h640dp-mdpi")
    @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void android8(){
        a.sources[2].performClick();
        a.fill("111.84","26.58");
        assertTrue(a.previewValue.getText().toString().contains("111.828202167"));
        a.navigation[1].performClick();idle();
        assertEquals(Main.HISTORY,a.page);
        a.navigation[2].performClick();idle();
        assertEquals(Main.SETTINGS,a.page);
        a.onBackPressed();
        assertEquals(Main.HOME,a.page);
    }
    @Test public void nightButton(){
        standard();
        a.header.getChildAt(2).performClick();idle();
        assertTrue(a.prefs.getBoolean("dark",false));
    }
    @Test @Config(qualifiers="w740dp-h360dp-land-mdpi") public void landscape()throws Exception{
        standard();snap("land");
        assertTrue(a.start.isShown()&&a.home.getHeight()>0&&a.nav.isShown());
        assertTrue(a.home.canScrollVertically(1));
        a.navigation[2].performClick();idle();
        assertEquals(Main.SETTINGS,a.page);
    }
}
