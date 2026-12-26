package cn.local.pinpoint;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import cn.local.pinpoint.Coordinates.Crs;
import static android.Manifest.permission.*;

public class Main extends Ui {
    static final int HOME=0, HISTORY=1, SETTINGS=2;
    private static final String[] TITLES={"定点定位","历史记录","设置"};
    private static final int[] NAV={R.drawable.ic_home,R.drawable.ic_history,R.drawable.ic_settings};
    SharedPreferences prefs;
    Session session;
    Crs crs;
    boolean awaitingPermission;
    int page;
    EditText lon,lat;
    TextView title,heroTop,heroTitle,summary,previewTitle,previewValue;
    final TextView[] permissionValue=new TextView[4];
    final Button[] sources=new Button[3];
    final LinearLayout[] navigation=new LinearLayout[3];
    final View[] pages=new View[3];
    Button start,stop,retry,heroLink;
    ImageView artwork;
    LinearLayout root,header,nav,actionRow;
    ScrollView home;
    HistoryPage history;
    String live;
    private Runnable removeBack;

    @Override public void onCreate(Bundle saved) {
        prefs=getSharedPreferences("point",MODE_PRIVATE);
        boolean systemDark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        palette(prefs.getBoolean("dark",systemDark));
        super.onCreate(saved);
        session=Fix.session(this);
        crs=Crs.restore(saved==null?prefs.getString("crs",null):saved.getString("crs"));
        awaitingPermission=saved!=null&&saved.getBoolean("awaitingPermission");
        root=stack();
        root.setBackgroundColor(paper);
        header=header();
        add(root,header,0);
        FrameLayout body=new FrameLayout(this);
        root.addView(body,rest());
        pages[HOME]=home=homePage();
        pages[HISTORY]=history=new HistoryPage(this);
        pages[SETTINGS]=settingsPage();
        for(View p:pages) body.addView(p,-1,-1);
        actionRow=actions();
        add(root,actionRow,0);
        nav=navigation();
        add(root,nav,0);
        setContentView(root);
        fitWindow(root);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            boolean tight=v.getHeight()-v.getPaddingBottom()-v.getPaddingTop()<dp(390);
            header.setVisibility(tight?View.GONE:View.VISIBLE);
            nav.setVisibility(tight&&page==HOME&&getCurrentFocus() instanceof EditText?View.GONE:View.VISIBLE);
        });
        select(saved==null?HOME:saved.getInt("page",HOME));
        preview();
    }

    LinearLayout header() {
        LinearLayout bar=row();
        bar.setPadding(dp(18),dp(5),dp(10),dp(5));
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.pin);
        bar.addView(logo,dp(32),dp(32));
        title=text("",21,ink,true);
        pad(title,9,0);
        bar.addView(title,flex());
        bar.addView(tool(dark?R.drawable.ic_sun:R.drawable.ic_moon,dark?"切换浅色模式":"切换深色模式",
                ink,0,v->theme(!dark)),dp(46),dp(46));
        bar.addView(tool(R.drawable.ic_help,"使用帮助",ink,0,v->help()),dp(46),dp(46));
        return bar;
    }

    void theme(boolean enabled) {
        if(enabled==dark)return;
        prefs.edit().putBoolean("dark",enabled).apply();
        recreate();
    }

    LinearLayout navigation() {
        LinearLayout bar=row();
        bar.setBackgroundColor(surface);
        bar.setElevation(dp(3));
        pad(bar,10,5);
        for(int i=0;i<3;i++){
            final int index=i;
            LinearLayout tab=navigation[i]=stack();
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(dp(52));
            tab.setBackground(ripple(0,16));
            tab.setFocusable(true);
            tab.setContentDescription(i==HOME?"定位":TITLES[i]);
            tab.setOnClickListener(v->select(index));
            ImageView glyph=new ImageView(this);
            glyph.setImageResource(NAV[i]);
            pad(glyph,16,4);
            tab.addView(glyph,dp(56),dp(30));
            addCentered(tab,text(new String[]{"定位","历史","设置"}[i],12,muted,false),3);
            bar.addView(tab,flex());
        }
        return bar;
    }

    void addCentered(LinearLayout p,TextView t,int gap) {
        t.setGravity(Gravity.CENTER);
        add(p,t,gap);
    }

    void select(int selected) {
        if(selected<0||selected>=pages.length)selected=HOME;
        if(page!=selected)hideKeyboard();
        page=selected;
        title.setText(TITLES[page]);
        actionRow.setVisibility(page==HOME?View.VISIBLE:View.GONE);
        for(int i=0;i<3;i++){
            boolean active=page==i;
            pages[i].setVisibility(active?View.VISIBLE:View.GONE);
            LinearLayout tab=navigation[i];
            ImageView glyph=(ImageView)tab.getChildAt(0);
            glyph.setColorFilter(color(active));
            glyph.setBackground(bg(active?soft:0,16));
            TextView label=(TextView)tab.getChildAt(1);
            label.setTextColor(color(active));
            label.setTypeface(active?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
            tab.setSelected(active);
        }
        if(page==HISTORY)history.reload();
        if(Build.VERSION.SDK_INT>=33)bindBack();
        render();
    }

    private void bindBack() {
        if(removeBack!=null){removeBack.run();removeBack=null;}
        if(page!=HOME){
            android.window.OnBackInvokedCallback back=()->select(HOME);
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
            removeBack=()->getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        }
    }
    @Override public void onBackPressed(){if(page!=HOME)select(HOME);else super.onBackPressed();}
    @Override protected void onDestroy(){
        if(removeBack!=null)removeBack.run();
        super.onDestroy();
    }

    void hideKeyboard(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
        if(getCurrentFocus()!=null)getCurrentFocus().clearFocus();
    }

    ScrollView scroll(LinearLayout child) {
        ScrollView s=new ScrollView(this);
        s.setClipToPadding(false);
        s.setPadding(dp(16),dp(3),dp(16),dp(12));
        s.addView(child,-1,-2);
        return s;
    }

    FrameLayout hero() {
        FrameLayout frame=new FrameLayout(this){
            private final android.graphics.Path outline=new android.graphics.Path();
            @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
                super.onSizeChanged(width,height,oldWidth,oldHeight);
                outline.reset();
                outline.addRoundRect(0,0,width,height,dp(20),dp(20),android.graphics.Path.Direction.CW);
            }
            @Override protected void dispatchDraw(android.graphics.Canvas canvas){
                // Keep the illustration inside the rounded card even in software rendering.
                int saved=canvas.save();
                canvas.clipPath(outline);
                super.dispatchDraw(canvas);
                canvas.restoreToCount(saved);
            }
        };
        GradientDrawable gradient=bg(0,20);
        gradient.setColors(new int[]{0xff1345c2,0xff2366ed,0xff4386ff});
        gradient.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        frame.setBackground(gradient);
        frame.setMinimumHeight(dp(136));
        artwork=new ImageView(this);
        artwork.setImageResource(R.drawable.locator);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int artWidth=Math.min(218,getResources().getConfiguration().screenWidthDp/2+15);
        frame.addView(artwork,new FrameLayout.LayoutParams(dp(artWidth),dp(140),Gravity.END|Gravity.CENTER_VERTICAL));
        View fade=new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff1249c8,0xea1852d5,0x001a5ee5}));
        frame.addView(fade,-1,-1);
        LinearLayout details=stack();
        details.setGravity(Gravity.CENTER_VERTICAL);
        details.setPadding(dp(18),dp(14),dp(12),dp(6));
        heroTop=text("",13,-1,false);
        heroTitle=text("",24,-1,true);
        heroLink=button("",R.drawable.ic_ready,-1,0,v->{
            if(session.active())copyValue(session.copy("",""),Crs.WGS);
            else select(SETTINGS);
        });
        heroLink.setTextSize(13);
        heroLink.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        pad(heroLink,0,3);
        add(details,heroTop,0);
        add(details,heroTitle,7);
        details.addView(heroLink,-2,-2);
        frame.addView(details,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        return frame;
    }

    EditText field(LinearLayout parent,String label,String key,int symbol,int id,int limit){
        LinearLayout line=row();
        TextView name=text(label,14,muted,false);
        name.setCompoundDrawablesRelative(icon(symbol,blue,17),null,null,null);
        name.setCompoundDrawablePadding(dp(5));
        name.setLabelFor(id);
        line.addView(name);
        EditText value=new EditText(this);
        value.setId(id);
        value.setSingleLine();
        value.setTextSize(21);
        value.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        value.setTextColor(ink);
        value.setTextDirection(View.TEXT_DIRECTION_LTR);
        value.setHintTextColor(muted);
        value.setHint("±"+limit+"°");
        value.setRawInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
        value.setText(prefs.getString(key,""));
        value.setBackground(null);
        value.setMinHeight(dp(55));
        value.setPadding(dp(10),dp(6),dp(3),dp(6));
        line.addView(value,flex());
        add(parent,line,0);
        return value;
    }

    ScrollView homePage(){
        LinearLayout body=stack();
        body.setFocusableInTouchMode(true);
        add(body,hero(),0);
        summary=text("",13,red,false);
        add(body,summary,8);
        LinearLayout card=panel();
        add(body,card,13);
        LinearLayout top=row();
        top.addView(text("输入坐标",16,ink,true),flex());
        top.addView(button("粘贴识别",R.drawable.ic_paste,blue,0,v->paste()));
        add(card,top,0);
        LinearLayout tabs=row();
        tabs.setBackground(bg(paper,12));
        pad(tabs,4,4);
        add(card,tabs,2);
        for(Crs c:Crs.values()){
            Button b=button(c.label,0,blue,0,v->{crs=c;preview();});
            b.setTextSize(13);
            b.setPadding(0,dp(5),0,dp(5));
            b.setContentDescription(c.label+"，"+c.hint);
            b.setMinHeight(dp(38));b.setMinimumHeight(dp(38));
            sources[c.ordinal()]=b;
            tabs.addView(b,flex());
        }
        LinearLayout fields=row(),inputs=stack();
        lon=field(inputs,"经度","x",R.drawable.ic_lon,101,180);
        divider(inputs);
        lat=field(inputs,"纬度","y",R.drawable.ic_lat,102,90);
        fields.addView(inputs,flex());
        fields.addView(tool(R.drawable.ic_swap,"经纬互换",blue,soft,v->swap()),dp(46),dp(46));
        add(card,fields,6);
        LinearLayout previewBox=row(),values=stack();
        previewBox.setBackground(ripple(soft,13));
        pad(previewBox,12,11);
        previewBox.setMinimumHeight(dp(64));
        previewBox.setOnClickListener(v->conversions());
        previewBox.setFocusable(true);
        previewTitle=text("",12,blue,false);
        previewValue=text("",15,blue,true);
        previewValue.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(values,previewTitle,0);
        add(values,previewValue,4);
        previewBox.addView(values,flex());
        ImageView arrow=new ImageView(this);
        arrow.setImageDrawable(icon(R.drawable.ic_right,blue,18));
        previewBox.addView(arrow,dp(18),dp(18));
        add(card,previewBox,6);
        LinearLayout tools=row();
        tools.addView(button("复制输入坐标",R.drawable.ic_copy,muted,0,v->copyPoint()));
        tools.addView(new Space(this),flex());
        tools.addView(button("清空输入",R.drawable.ic_bin,muted,0,v->clearInput()));
        add(card,tools,3);
        TextWatcher watcher=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){preview();}
        };
        lon.addTextChangedListener(watcher);lat.addTextChangedListener(watcher);
        return scroll(body);
    }

    void actionLabel(Button b,String label,int image){
        android.text.SpannableString s=new android.text.SpannableString("  "+label);
        s.setSpan(new android.text.style.ImageSpan(icon(image,b.getCurrentTextColor(),17)),0,1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.setText(s);
        b.setContentDescription(label);
    }

    LinearLayout actions(){
        LinearLayout actions=row();
        pad(actions,16,10);
        stop=button("",0,red,warning,v->stopFix());
        start=button("",0,-1,primary,v->begin());
        retry=button("",0,-1,primary,v->retryCleanup());
        actionLabel(stop,"停止模拟",R.drawable.ic_stop);
        actionLabel(retry,"重试清理",R.drawable.ic_ready);
        for(Button b:new Button[]{stop,start,retry}){
            b.setTextSize(16);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setMinHeight(dp(52));
            b.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp=flex();
            if(b==stop)lp.rightMargin=dp(10);
            actions.addView(b,lp);
        }
        return actions;
    }

    ScrollView settingsPage(){
        LinearLayout body=stack(), options=panel(), permissions=panel(),about=panel();
        add(body,text("外观与数据",13,muted,true),8);
        add(body,options,8);
        Switch night=toggle("深色模式",dark);
        night.setOnCheckedChangeListener((v,on)->theme(on));
        add(options,night,0);
        divider(options);
        Switch keep=toggle("保存模拟历史",prefs.getBoolean(History.ENABLED,true));
        keep.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(History.ENABLED,on).apply());
        add(options,keep,0);
        add(options,text("仅保存在本机，最近 50 组。关闭后保留已有历史。",12,muted,false),0);
        add(body,text("定位设置",13,muted,true),18);
        add(body,permissions,8);
        String[] labels={"系统定位","位置权限","模拟位置应用","通知权限"};
        for(int i=0;i<4;i++){
            final int index=i;
            if(i>0)divider(permissions);
            LinearLayout line=row();
            line.setMinimumHeight(dp(54));
            line.addView(text(labels[i],14,ink,false));
            TextView value=permissionValue[i]=text("",13,blue,false);
            value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            value.setCompoundDrawablesRelative(null,null,icon(R.drawable.ic_right,muted,15),null);
            value.setCompoundDrawablePadding(dp(4));
            line.addView(value,flex());
            line.setBackground(ripple(0,10));
            line.setFocusable(true);
            line.setOnClickListener(v->openPermission(index));
            add(permissions,line,0);
        }
        add(body,about,14);
        Button intro=button("首次使用指南",R.drawable.ic_help,blue,0,v->help());
        intro.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        add(about,intro,0);
        divider(about);
        LinearLayout version=row();
        version.addView(text("定点定位",14,ink,false),flex());
        version.addView(text("V1.4  ·  离线运行",13,muted,false));
        version.setMinimumHeight(dp(50));
        add(about,version,0);
        add(body,text("模拟会影响使用系统定位的其他应用。请仅在授权环境中测试，结束后及时停止。",13,muted,false),16);
        return scroll(body);
    }

    void openPermission(int index){
        if(index==0)settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        if(index==1)settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
        if(index==2)settings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        if(index==3)settings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
    }

    void help(){
        new AlertDialog.Builder(this).setTitle("首次使用")
            .setMessage("1　开启手机定位，在开发者选项中选择「定点定位」作为模拟位置应用。若未开启，可在关于手机中连续点击版本号 7 次。\n\n"+
                "2　选择原始坐标系，输入经度和纬度。西经、南纬填负数，度分秒请用「粘贴识别」。点击浅蓝区域可查看三种坐标。\n\n"+
                "3　核对 WGS-84 预览后开始模拟，允许使用期间访问位置。编辑或回填后需点击「更新坐标」。\n\n"+
                "4　仅用于授权测试。结束后点击「停止模拟」。")
            .setNeutralButton("定位设置",(d,i)->select(SETTINGS)).setPositiveButton("知道了",null).show();
    }

    void preview(){
        for(Crs c:Crs.values()){
            Button b=sources[c.ordinal()];
            boolean active=c==crs;
            if(b.getTag()==null||b.isSelected()!=active){
                b.setTag(c);
                b.setSelected(active);
                b.setTextColor(color(active));
                b.setTypeface(active?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
                b.setBackground(ripple(active?surface:0,9));
                b.setElevation(active?dp(1):0);
            }
        }
        previewTitle.setTextColor(blue);
        previewValue.setTextColor(blue);
        if(x().isEmpty()||y().isEmpty()){
            previewTitle.setText("WGS-84 · 模拟预览");
            previewValue.setText("请输入经纬度，西经、南纬填负数");
            return;
        }
        try{
            String[] wgs=Coordinates.forService(x(),y(),crs);
            String label=!session.active()?"模拟预览":session.matches(wgs)?"已生效":"待更新";
            previewTitle.setText("WGS-84 · "+label+(crs==Crs.WGS?"":"（近似）"));
            previewValue.setText(wgs[0]+"　"+wgs[1]);
        }catch(IllegalArgumentException invalid){
            previewTitle.setText("输入提示");
            previewValue.setTextColor(red);
            previewValue.setText(invalid.getMessage()==null?"请核对经度、纬度或尝试互换":invalid.getMessage());
        }
    }

    void conversions(){
        if(!valid(lon,180)||!valid(lat,90))return;
        Coordinates point=Coordinates.parse(x(),y());
        LinearLayout list=stack();
        pad(list,18,12);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(this).setView(scroll).create();
        LinearLayout bar=row();
        bar.addView(text("坐标换算",19,ink,true),flex());
        bar.addView(button("关闭",0,blue,0,v->dialog.dismiss()));
        add(list,bar,0);
        add(list,text("输入来源 · "+crs.label+"　离线近似换算，点击复制",13,muted,false),4);
        for(Crs target:Crs.values()){
            try{
                String value=target==crs?Point.pair(x(),y()):point.convert(crs,target).pair();
                Button entry=button(target.label+"\n"+value,0,blue,soft,
                        v->{copyValue(value,target);dialog.dismiss();});
                entry.setSingleLine(false);
                entry.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                entry.setCompoundDrawablesRelative(null,null,icon(R.drawable.ic_copy,blue,18),null);
                pad(entry,14,13);
                add(list,entry,10);
            }catch(IllegalArgumentException invalid){
                add(list,text(target.label+" · "+invalid.getMessage(),13,muted,false),12);
            }
        }
        dialog.show();
        Window w=dialog.getWindow();
        if(w!=null){
            w.setGravity(Gravity.BOTTOM);
            w.setBackgroundDrawable(bg(surface,22));
            w.setLayout(-1,-2);
        }
    }

    void copyPoint(){
        if(valid(lon,180)&&valid(lat,90))copyValue(Point.pair(x(),y()),crs);
    }
    void settings(Intent i){
     try{startActivity(i);}
     catch(RuntimeException e){
      try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
      catch(RuntimeException ignored){tip("请手动打开系统设置");}
     }
    }
    void tip(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    String x(){return lon.getText().toString().trim();}
    String y(){return lat.getText().toString().trim();}
    void fill(String x,String y){
     lon.setText(x);lat.setText(y);lon.setError(null);lat.setError(null);
    }
    void swap(){fill(y(),x());}
    void recall(History.Entry point){
     crs=point.source;
     select(HOME);
     home.scrollTo(0,0);
     fill(point.x,point.y);
     tip(session.active()?"已回填，点击「更新坐标」后生效":"已回填，请核对后开始模拟");
    }
    void paste(){
     EditText input=new EditText(this);
     input.setMinLines(2);input.setMaxLines(5);input.setTextSize(17);
     input.setHint("111.84,26.58\n或 111°50′24″E 26°34′48″N");
     input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
     input.setPadding(dp(22),dp(12),dp(22),dp(12));
     try{
      ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
      if(clip!=null&&clip.getItemCount()==1){
       CharSequence text=clip.getItemAt(0).getText();
       if(text!=null&&text.length()<=512)input.setText(text.toString());
       else tip("请在框内输入一组坐标");
      }
     }catch(RuntimeException unavailable){tip("无法读取剪贴板，请手动输入");}
     input.selectAll();
     AlertDialog dialog=new AlertDialog.Builder(this).setTitle("粘贴识别  ·  "+crs.label)
      .setMessage("支持十进制度、度分秒和经纬度标签。识别后仅填入输入框。")
      .setView(input).setNegativeButton("取消",null).setPositiveButton("识别",null).show();
     dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
      try{
       PairReader pair=PairReader.read(input.getText().toString());
       if(pair.ambiguous){
        new AlertDialog.Builder(this).setTitle("两种顺序都有效，请选择")
         .setItems(new String[]{pair.display(),"经度 "+pair.y+"   纬度 "+pair.x},(d,i)->{
          if(i==0)fill(pair.x,pair.y);else fill(pair.y,pair.x);
          dialog.dismiss();
         }).setNegativeButton("返回编辑",null).show();
       }else{
        fill(pair.x,pair.y);dialog.dismiss();
        if(pair.reversed)tip("已按经度、纬度顺序填入");
       }
      }catch(IllegalArgumentException invalid){input.setError(invalid.getMessage());input.requestFocus();}
     });
    }
    boolean valid(EditText e,int n){
     try{Point.parse(e.getText().toString(),n);return true;}
     catch(IllegalArgumentException ex){e.setError("请输入 −"+n+" 到 "+n+" 的数字");e.requestFocus();return false;}
    }
    void copyValue(String value,Crs system){
     try{
      ClipData clip=ClipData.newPlainText(system.label,value);
      PersistableBundle extras=new PersistableBundle();
      extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
      clip.getDescription().setExtras(extras);
      getSystemService(ClipboardManager.class).setPrimaryClip(clip);
      if(Build.VERSION.SDK_INT<33)tip("已复制 "+system.label+" 经纬度");
     }catch(RuntimeException e){tip("复制失败，请检查剪贴板权限");}
    }
    void clearInput(){
     lon.setText("");lat.setText("");lon.setError(null);lat.setError(null);
     prefs.edit().remove("x").remove("y").remove("crs").apply();
     crs=Crs.WGS;preview();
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
     try{
      if(Math.abs(Point.parse(y(),180))>90&&Math.abs(Point.parse(x(),90))<=90){
       new AlertDialog.Builder(this).setTitle("经纬度可能填反")
         .setMessage("互换后为经度 "+y()+"，纬度 "+x()+"。请核对后再次提交。")
         .setPositiveButton("互换",(d,i)->swap()).setNegativeButton("取消",null).show();
       return;
      }
     }catch(IllegalArgumentException ignored){ /* Individual fields report errors below. */ }
     if(!valid(lon,180)||!valid(lat,90))return;
     String[] wgs;
     try{wgs=Coordinates.forService(x(),y(),crs);}
     catch(IllegalArgumentException invalid){tip(invalid.getMessage());return;}
     prefs.edit().putString("x",x()).putString("y",y()).putString("crs",crs.name()).apply();
     if(!Fix.allowed(this)){tip("请先在开发者选项中选择「定点定位」作为模拟位置应用");return;}
     if(!Fix.enabled(this)){tip("请先开启手机定位");settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return;}
     if(!Fix.permitted(this)){ask(new String[]{ACCESS_FINE_LOCATION,ACCESS_COARSE_LOCATION},1);return;}
     if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0&&!prefs.getBoolean("asked",false)){
      prefs.edit().putBoolean("asked",true).apply();ask(new String[]{POST_NOTIFICATIONS},2);return;
     }
     hideKeyboard();
     if(!session.request(SystemClock.elapsedRealtime()))return;
     try{startForegroundService(new Intent(this,Fix.class).putExtra("x",wgs[0]).putExtra("y",wgs[1])
       .putExtra("source",crs.name()).putExtra("rawX",x()).putExtra("rawY",y()));}
     catch(RuntimeException e){session.requestFailed();tip("无法启动定位服务，请检查应用权限");}
     render();
    }
    protected void onSaveInstanceState(Bundle out){
     out.putInt("page",page);
     out.putString("crs",crs.name());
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
        boolean notifications=getSystemService(NotificationManager.class).areNotificationsEnabled();
        String issue=Session.problem(mock,enabled,permission);
        String report=session.status(now,issue);
        String activePair=running?session.copy("",""):null;
        if(!java.util.Objects.equals(activePair,live)){
            live=activePair;
            preview();
        }
        if(page==SETTINGS){
            content(permissionValue[0],enabled?"已开启":"未开启");
            content(permissionValue[1],permission?"已允许":"未允许");
            content(permissionValue[2],mock?"定点定位":"未选中");
            content(permissionValue[3],notifications?"已允许":"未开启");
        }
        boolean pending=session.pending(now);
        String detail="";
        if(running){
            content(heroTop,"●  模拟中　"+session.elapsed(now)+(session.hasNetwork()?"　GPS + 网络":"　GPS"));
            content(heroTitle,"当前生效 · WGS-84\n"+activePair.replace(",","　"));
            content(heroLink,"复制生效坐标");
            if(pending)detail="正在更新坐标…";
        }else{
            int count=(enabled?1:0)+(mock?1:0)+(permission?1:0);
            content(heroTop,cleanup?"●  上次模拟未清理":"●  定位环境检查");
            content(heroTitle,cleanup?"需要清理":pending?"正在启动…":count==3?"定位就绪":"待设置");
            content(heroLink,cleanup?"查看模拟位置授权  ›":(count==3?"检查通过  ":"查看设置  ")+count+"/3  ›");
            if(!pending&&!"准备就绪".equals(report))detail=report;
        }
        if(!notifications&&!cleanup)detail+=(detail.isEmpty()?"":"\n")+"通知未开启，请在应用内停止模拟。";
        content(summary,detail);
        summary.setTextColor(cleanup||!issue.isEmpty()||detail.contains("失败")?red:muted);
        summary.setVisibility(detail.isEmpty()?View.GONE:View.VISIBLE);
        if(heroTitle.getTag()==null||!heroTitle.getTag().equals(running)){
            heroTitle.setTag(running);
            heroTitle.setTextSize(running?16:24);
            artwork.setAlpha(running?0.27f:1f);
            heroLink.setCompoundDrawablesRelative(icon(running?R.drawable.ic_copy:R.drawable.ic_ready,-1,16),null,null,null);
            actionLabel(start,running?"更新坐标":"开始模拟",running?R.drawable.ic_home:R.drawable.ic_play);
        }
        retry.setVisibility(cleanup?View.VISIBLE:View.GONE);
        start.setVisibility(cleanup?View.GONE:View.VISIBLE);
        start.setEnabled(!awaitingPermission&&!session.busy(now));
        start.setAlpha(start.isEnabled()?1f:0.55f);
        stop.setVisibility(running?View.VISIBLE:View.GONE);
    }
    final Runnable refresh=new Runnable(){
        public void run(){
            render();
            root.postDelayed(this,500);
        }
    };
    @Override protected void onResume(){super.onResume();refresh.run();}
    @Override protected void onPause(){root.removeCallbacks(refresh);super.onPause();}
}
