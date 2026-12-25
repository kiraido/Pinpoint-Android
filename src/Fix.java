package cn.local.pinpoint;
import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import java.util.*;

public class Fix extends Service {
 static boolean active;
 static String status="尚未开始";
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final List<String> owned=new ArrayList<>();
 private LocationManager lm;
 private double x,y;
 public IBinder onBind(Intent i){return null;}
 static boolean allowed(Context c){
  try{return c.getSystemService(AppOpsManager.class).checkOpNoThrow("android:mock_location",android.os.Process.myUid(),c.getPackageName())==0;}
  catch(RuntimeException e){return false;}
 }
 static boolean enabled(Context c){
  LocationManager m=c.getSystemService(LocationManager.class);
  return Build.VERSION.SDK_INT>=28?m.isLocationEnabled():m.isProviderEnabled("gps");
 }
 private void add(String p,boolean gps){
  lm.addTestProvider(p,false,gps,false,false,true,true,true,Criteria.POWER_LOW,Criteria.ACCURACY_FINE);
  owned.add(p);
  lm.setTestProviderEnabled(p,true);
 }
 private void send(String p){
  Location l=new Location(p);
  l.setLongitude(x);l.setLatitude(y);l.setAccuracy(3f);l.setSpeed(0);
  l.setTime(System.currentTimeMillis());l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
  lm.setTestProviderLocation(p,l);
 }
 private void drop(String p){
  try{lm.removeTestProvider(p);owned.remove(p);}catch(RuntimeException ignored){}
 }
 private final Runnable update=new Runnable(){
  public void run(){
   try{
    if(!allowed(Fix.this)){finishFix("请在开发者选项中选择定点定位");return;}
    if(!enabled(Fix.this)){finishFix("请开启手机定位");return;}
    send("gps");
    if(owned.contains("network")){
     try{send("network");}catch(RuntimeException e){drop("network");}
    }
    active=true;
    status="模拟中  ·  GPS"+(owned.contains("network")?" + 网络":"")+"\n经度 "+x+"   纬度 "+y;
    handler.postDelayed(this,1000);
   }catch(RuntimeException e){finishFix("更新失败，请检查模拟位置授权和系统定位开关");}
  }
 };
 public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"stop".equals(i.getAction())){finishFix("已停止模拟");return START_NOT_STICKY;}
  handler.removeCallbacks(update);
  try{
   x=Point.parse(i.getStringExtra("x"),180);y=Point.parse(i.getStringExtra("y"),90);
   lm=getSystemService(LocationManager.class);
   getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("fix","模拟定位",NotificationManager.IMPORTANCE_LOW));
   int f=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
   PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,Main.class),f);
   PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,Fix.class).setAction("stop"),f);
   startForeground(7,new Notification.Builder(this,"fix").setSmallIcon(R.drawable.pin)
    .setContentTitle("定点定位 · 正在模拟").setContentText("经度 "+x+"   纬度 "+y)
    .setContentIntent(open).setOngoing(true).addAction(android.R.drawable.ic_media_pause,"停止模拟",stop).build());
   if(!allowed(this))throw new SecurityException();
   if(!owned.contains("gps"))add("gps",true);
   if(!owned.contains("network")&&lm.getAllProviders().contains("network")){
    try{add("network",false);}catch(RuntimeException e){if(owned.contains("network"))drop("network");}
   }
   update.run();
  }catch(RuntimeException e){finishFix("启动失败，请检查位置权限和模拟位置应用设置");}
  return START_NOT_STICKY;
 }
 private void clear(){
  handler.removeCallbacks(update);active=false;
  for(String p:new ArrayList<>(owned))drop(p);
  if(!owned.isEmpty())status="清理未完成，请取消模拟位置授权，必要时重启手机";
  stopForeground(STOP_FOREGROUND_REMOVE);
 }
 private void finishFix(String msg){status=msg;clear();stopSelf();}
 public void onDestroy(){if(active)status="已停止模拟";clear();super.onDestroy();}
}
