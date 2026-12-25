package cn.local.pinpoint;
import android.app.*;
import android.content.*;
import android.content.pm.*;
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
 TextView state;
 Button start,stop;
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
 Button button(String s,boolean primary,View.OnClickListener action){
  Button b=new Button(this);b.setText(s);b.setTextSize(16);b.setTextColor(primary?-1:blue);
  b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33000000),bg(primary?blue:0xffe2ecff),null));
  b.setMinHeight(dp(52));b.setOnClickListener(action);place(b,12);return b;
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
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff4f7fd);
  box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(22),dp(24),dp(22),dp(36));
  scroll.addView(box);setContentView(scroll);
  if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,w)->{
   android.graphics.Insets a=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   v.setPadding(a.left,a.top,a.right,a.bottom);return w;});
  else getWindow().setStatusBarColor(ink);
  label("定点定位",29,ink,4).setTypeface(null,1);
  state=label("",16,-1,16);state.setPadding(dp(16),dp(16),dp(16),dp(16));state.setBackground(bg(ink));
  lon=field("经度    E / W","x","−180 到 180",101);
  lat=field("纬度    N / S","y","−90 到 90",102);
  label("使用 WGS-84 十进制度。西经、南纬填负数。",13,muted,10);
  start=button("开始模拟",true,v->begin());
  stop=button("停止模拟",false,v->stopService(new Intent(this,Fix.class)));
  label("首次使用",17,ink,24).setTypeface(null,1);
  label("开启手机定位，在开发者选项中找到「选择模拟位置信息应用」，选中「定点定位」。若菜单未开启，请先在关于手机中连续点击版本号 7 次。",14,muted,6);
  button("打开开发者选项",false,v->settings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
  button("管理应用权限",false,v->settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
  label("模拟会影响其他使用系统定位的应用。使用完毕请停止模拟。部分应用可能拒绝模拟位置。",13,muted,18);
 }
 void settings(Intent i){try{startActivity(i);}catch(RuntimeException e){startActivity(new Intent(Settings.ACTION_SETTINGS));}}
 void tip(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 boolean valid(EditText e,int n){
  try{Point.parse(e.getText().toString(),n);return true;}
  catch(IllegalArgumentException ex){e.setError("请输入 −"+n+" 到 "+n+" 的数字");e.requestFocus();return false;}
 }
 boolean needsLocation(){return checkSelfPermission(ACCESS_COARSE_LOCATION)!=0&&checkSelfPermission(ACCESS_FINE_LOCATION)!=0;}
 void begin(){
  if(!valid(lon,180)||!valid(lat,90))return;
  String x=lon.getText().toString(),y=lat.getText().toString();
  prefs.edit().putString("x",x).putString("y",y).apply();
  if(!Fix.allowed(this)){tip("请先在开发者选项中选择「定点定位」作为模拟位置应用");return;}
  if(!Fix.enabled(this)){tip("请先开启手机定位");settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return;}
  if(needsLocation()){requestPermissions(new String[]{ACCESS_FINE_LOCATION,ACCESS_COARSE_LOCATION},1);return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0&&!prefs.getBoolean("asked",false)){
   prefs.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{POST_NOTIFICATIONS},2);return;
  }
  try{startForegroundService(new Intent(this,Fix.class).putExtra("x",x).putExtra("y",y));}
  catch(RuntimeException e){tip("无法启动定位服务，请检查应用权限");}
 }
 public void onRequestPermissionsResult(int code,String[] keys,int[] results){
  super.onRequestPermissionsResult(code,keys,results);
  if(needsLocation())tip("请在管理应用权限中允许使用期间访问位置");else begin();
 }
 Runnable refresh=new Runnable(){public void run(){
  state.setText(!Fix.allowed(Main.this)?"待设置  ·  请选择模拟位置应用":Fix.status);
  start.setText(Fix.active?"更新坐标":"开始模拟");stop.setVisibility(Fix.active?View.VISIBLE:View.GONE);
  state.postDelayed(this,500);
 }};
 protected void onResume(){super.onResume();refresh.run();}
 protected void onPause(){state.removeCallbacks(refresh);super.onPause();}
}
