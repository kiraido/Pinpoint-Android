package cn.local.pinpoint;
import android.app.*;
import android.content.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import static android.Manifest.permission.*;

public class Main extends Activity {
 LinearLayout box;
 EditText lon,lat;
 TextView state,checks;
 Button start,stop,copy,retry;
 Session session;
 boolean awaitingPermission;
 SharedPreferences prefs;
 int blue=0xff185acf,ink=0xff122951,muted=0xff516583;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable bg(int color){
  GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(15));return g;
 }
 void place(View v,int gap){
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.topMargin=dp(gap);box.addView(v,l);
 }
 TextView label(String s,int size,int c,int gap){
  TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(c);v.setLineSpacing(dp(3),1);place(v,gap);return v;
 }
 Button actionButton(String s,boolean primary,View.OnClickListener action){
  Button b=new Button(this);b.setText(s);b.setTextSize(16);b.setTextColor(primary?-1:blue);
  b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33000000),bg(primary?blue:0xffe2ecff),null));
  b.setMinHeight(dp(48));b.setOnClickListener(action);return b;
 }
 Button button(String s,boolean primary,View.OnClickListener action){
  Button b=actionButton(s,primary,action);place(b,12);return b;
 }
 EditText field(String name,String key,String hint,int id){
  TextView t=label(name,15,ink,18);t.setLabelFor(id);
  EditText e=new EditText(this);e.setId(id);e.setSingleLine();e.setTextSize(21);e.setTextColor(ink);e.setHintTextColor(0xff7989a1);
  e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
  e.setHint(hint);e.setText(prefs.getString(key,""));e.setPadding(dp(16),dp(13),dp(16),dp(13));
  GradientDrawable g=bg(-1);g.setStroke(dp(1),0xffcddbef);e.setBackground(g);place(e,6);return e;
 }
 public void onCreate(Bundle saved){
  super.onCreate(saved);prefs=getSharedPreferences("point",0);
  session=Fix.session(this);
  awaitingPermission=saved!=null&&saved.getBoolean("awaitingPermission");
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff4f7fd);
  box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(22),dp(24),dp(22),dp(36));
  scroll.addView(box);setContentView(scroll);
  if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,w)->{
   android.graphics.Insets a=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   v.setPadding(a.left,a.top,a.right,a.bottom);return w;});
  else getWindow().setStatusBarColor(ink);
  label("定点定位",29,ink,4).setTypeface(null,1);
  state=label("",16,-1,16);state.setPadding(dp(16),dp(16),dp(16),dp(16));state.setBackground(bg(ink));
  retry=button("重试清理",true,v->retryCleanup());
  checks=label("",14,muted,10);
  lon=field("经度    E / W","x","−180 到 180",101);
  lat=field("纬度    N / S","y","−90 到 90",102);
  label("使用 WGS-84 十进制度。西经、南纬填负数。",13,muted,10);
  LinearLayout tools=new LinearLayout(this);place(tools,10);
  copy=actionButton("复制坐标",false,v->copyPoint());
  tools.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=dp(10);
  tools.addView(actionButton("清空输入",false,v->clearInput()),right);
  start=button("开始模拟",true,v->begin());
  stop=button("停止模拟",false,v->stopFix());
  label("首次使用",17,ink,24).setTypeface(null,1);
  label("开启手机定位，在开发者选项中找到「选择模拟位置信息应用」，选中「定点定位」。若菜单未开启，请先在关于手机中连续点击版本号 7 次。",14,muted,6);
  button("打开开发者选项",false,v->settings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
  button("管理应用权限",false,v->settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
  label("模拟会影响其他使用系统定位的应用。使用完毕请停止模拟。部分应用可能拒绝模拟位置。",13,muted,18);
 }
 void settings(Intent i){
  try{startActivity(i);}
  catch(RuntimeException e){
   try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
   catch(RuntimeException ignored){tip("请手动打开系统设置");}
  }
 }
 void tip(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 boolean valid(EditText e,int n){
  try{Point.parse(e.getText().toString(),n);return true;}
  catch(IllegalArgumentException ex){e.setError("请输入 −"+n+" 到 "+n+" 的数字");e.requestFocus();return false;}
 }
 void copyPoint(){
  if(!session.active()&&(!valid(lon,180)||!valid(lat,90)))return;
  try{
   String value=session.copy(lon.getText().toString(),lat.getText().toString());
   ClipData clip=ClipData.newPlainText("WGS-84",value);
   PersistableBundle extras=new PersistableBundle();
   extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
   clip.getDescription().setExtras(extras);
   getSystemService(ClipboardManager.class).setPrimaryClip(clip);
   if(Build.VERSION.SDK_INT<33)tip("已复制经度、纬度");
  }catch(RuntimeException e){tip("复制失败，请检查剪贴板权限");}
 }
 void clearInput(){
  lon.setText("");lat.setText("");lon.setError(null);lat.setError(null);
  prefs.edit().remove("x").remove("y").apply();
  lon.requestFocus();
  if(session.active())tip("已清空输入，当前模拟仍在运行");
 }
 void retryCleanup(){
  if(!session.needsCleanup())return;
  if(!Fix.allowed(this)){
   tip("请先重新选择「定点定位」，再返回重试清理");
   settings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));return;
  }
  session.retryCleanup();render();
 }
 void stopFix(){
  try{
   if(!stopService(new Intent(this,Fix.class))&&session.active())session.stop(Session.STOPPED);
  }catch(RuntimeException e){tip("停止失败，请尝试从通知栏停止");}
  render();
 }
 void ask(String[] permissions,int code){
  awaitingPermission=true;render();
  try{requestPermissions(permissions,code);}
  catch(RuntimeException e){awaitingPermission=false;render();tip("请在管理应用权限中检查授权");}
 }
 void begin(){
  if(awaitingPermission||session.busy(SystemClock.elapsedRealtime())||session.needsCleanup())return;
  if(!valid(lon,180)||!valid(lat,90))return;
  String x=lon.getText().toString(),y=lat.getText().toString();
  prefs.edit().putString("x",x).putString("y",y).apply();
  if(!Fix.allowed(this)){tip("请先在开发者选项中选择「定点定位」作为模拟位置应用");return;}
  if(!Fix.enabled(this)){tip("请先开启手机定位");settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return;}
  if(!Fix.permitted(this)){ask(new String[]{ACCESS_FINE_LOCATION,ACCESS_COARSE_LOCATION},1);return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0&&!prefs.getBoolean("asked",false)){
   prefs.edit().putBoolean("asked",true).apply();ask(new String[]{POST_NOTIFICATIONS},2);return;
  }
  if(!session.request(SystemClock.elapsedRealtime()))return;
  try{startForegroundService(new Intent(this,Fix.class).putExtra("x",x).putExtra("y",y));}
  catch(RuntimeException e){session.requestFailed();tip("无法启动定位服务，请检查应用权限");}
  render();
 }
 protected void onSaveInstanceState(Bundle out){
  out.putBoolean("awaitingPermission",awaitingPermission);super.onSaveInstanceState(out);
 }
 public void onRequestPermissionsResult(int code,String[] keys,int[] results){
  super.onRequestPermissionsResult(code,keys,results);
  if(code!=1&&code!=2)return;
  awaitingPermission=false;
  if(!Fix.permitted(this))tip("请在管理应用权限中允许使用期间访问位置");else begin();
  render();
 }
 void render(){
  long now=SystemClock.elapsedRealtime();
  boolean mock=Fix.allowed(this),enabled=Fix.enabled(this),permission=Fix.permitted(this);
  boolean running=session.active(),cleanup=session.needsCleanup();
  String text=session.status(now,Session.problem(mock,enabled,permission));
  if(!text.contentEquals(state.getText()))state.setText(text);
  String summary="系统定位 "+(enabled?"已开启":"未开启")+"   ·   位置权限 "+(permission?"已允许":"未允许")
    +"\n模拟位置应用 "+(mock?"已选中":"未选中");
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0)
   summary+="   ·   通知未授权，请在应用内停止";
  if(!summary.contentEquals(checks.getText()))checks.setText(summary);
  retry.setVisibility(cleanup?View.VISIBLE:View.GONE);
  start.setVisibility(cleanup?View.GONE:View.VISIBLE);
  start.setEnabled(!awaitingPermission&&!session.busy(now));
  start.setAlpha(start.isEnabled()?1f:0.55f);
  start.setText(running?"更新坐标":"开始模拟");
  copy.setText(running?"复制生效坐标":"复制坐标");
  stop.setVisibility(running?View.VISIBLE:View.GONE);
 }
 Runnable refresh=new Runnable(){public void run(){
  render();
  state.postDelayed(this,500);
 }};
 protected void onResume(){super.onResume();refresh.run();}
 protected void onPause(){state.removeCallbacks(refresh);super.onPause();}
}
