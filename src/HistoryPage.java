package cn.local.pinpoint;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** One tab, independent of the active service. Only an explicit submission changes the position. */
final class HistoryPage extends LinearLayout implements SharedPreferences.OnSharedPreferenceChangeListener {
    private final Main main;
    private final SharedPreferences prefs;
    private final TextView count, hint;
    private final Button clear;
    private final SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd",Locale.CHINA);
    private final SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss",Locale.CHINA);
    private final Rows rows = new Rows();
    private History history;
    private String today, yesterday;

    HistoryPage(Main a) {
        super(a);
        main=a;
        prefs=a.prefs;
        setOrientation(VERTICAL);
        a.pad(this,16,4);
        LinearLayout top=a.row();
        count=a.text("",13,a.muted,false);
        top.addView(count,a.flex());
        clear=a.button("清空历史",R.drawable.ic_bin,a.red,0,v->confirm(null));
        top.addView(clear);
        a.add(this,top,0);
        ListView list=new ListView(a);
        list.setDivider(null);
        list.setScrollBarStyle(SCROLLBARS_OUTSIDE_OVERLAY);
        list.setSelector(android.R.color.transparent);
        list.setItemsCanFocus(true);
        addView(list,a.rest());
        hint=a.text("",13,a.muted,false);
        a.pad(hint,0,10);
        a.add(this,hint,0);
        history=new History("");
        list.setAdapter(rows);
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        prefs.registerOnSharedPreferenceChangeListener(this);
    }
    @Override protected void onDetachedFromWindow(){
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onDetachedFromWindow();
    }
    public void onSharedPreferenceChanged(SharedPreferences prefs,String key){
        if(getVisibility()==VISIBLE && (History.RECORDS.equals(key)||History.ENABLED.equals(key)))reload();
    }
    private History read(){return new History(prefs.getString(History.RECORDS,""));}
    void reload(){
        history=read();
        Calendar cal=Calendar.getInstance();
        today=date.format(cal.getTime());
        cal.add(Calendar.DAY_OF_MONTH,-1);
        yesterday=date.format(cal.getTime());
        count.setText("本机记录  ·  "+history.size()+" / "+History.LIMIT);
        clear.setVisibility(history.size()==0?GONE:VISIBLE);
        String msg=history.size()==0?"暂无历史记录，成功模拟后会显示在这里。":"点击记录回填坐标，确认后再提交。";
        hint.setText(prefs.getBoolean(History.ENABLED,true)?msg:"已暂停保存新记录，可在设置中开启。");
        rows.notifyDataSetChanged();
    }

    private void confirm(History.Entry item){
        new AlertDialog.Builder(main)
            .setTitle(item==null?"清空全部历史？":"删除这条记录？")
            .setMessage((item==null?"":item.source.label+"  "+item.pair()+"\n")+
                    "删除后无法恢复，首页输入和当前模拟保持不变。")
            .setNegativeButton("取消",null)
            .setPositiveButton(item==null?"清空":"删除",(d,i)->{
                History latest=read();
                if(item!=null&&!latest.remove(item))return;
                SharedPreferences.Editor editor=prefs.edit();
                if(item==null||latest.size()==0)editor.remove(History.RECORDS);
                else editor.putString(History.RECORDS,latest.encode());
                editor.apply();
            }).show();
    }

    private final class Row extends LinearLayout {
        final TextView day,stamp,point,wgs;
        final LinearLayout body;
        final ImageButton remove;
        Row(){
            super(main);
            setOrientation(VERTICAL);
            day=main.text("",13,main.muted,true);
            main.pad(day,4,10);
            main.add(this,day,0);
            LinearLayout line=main.row();
            line.setBackground(main.bg(main.surface,16));
            body=main.stack();
            body.setFocusable(true);
            body.setBackground(main.ripple(0,16));
            main.pad(body,14,12);
            stamp=main.text("",13,main.muted,false);
            point=main.text("",16,main.ink,true);
            wgs=main.text("",12,main.muted,false);
            main.add(body,stamp,0);
            main.add(body,point,5);
            main.add(body,wgs,4);
            line.addView(body,main.flex());
            remove=main.tool(R.drawable.ic_bin,"删除记录",main.muted,0,null);
            line.addView(remove,main.dp(46),main.dp(46));
            main.add(this,line,3);
        }
        void bind(int i){
            History.Entry entry=history.get(i);
            Date when=new Date(entry.time);
            String key=date.format(when);
            boolean first=i==0||!key.equals(date.format(new Date(history.get(i-1).time)));
            day.setVisibility(first?VISIBLE:GONE);
            day.setText(key.equals(today)?"今天":key.equals(yesterday)?"昨天":key);
            stamp.setText(time.format(when)+"　·　"+entry.source.label);
            point.setText(entry.x+"　"+entry.y);
            wgs.setVisibility(entry.source==Coordinates.Crs.WGS?GONE:VISIBLE);
            wgs.setText("WGS-84　"+entry.wgsX+"　"+entry.wgsY);
            body.setOnClickListener(v->main.recall(entry));
            remove.setContentDescription("删除 "+entry.source.label+" "+entry.pair());
            remove.setOnClickListener(v->confirm(entry));
        }
    }
    private final class Rows extends BaseAdapter {
        public int getCount(){return history.size();}
        public History.Entry getItem(int index){return history.get(index);}
        public long getItemId(int index){return index;}
        public View getView(int index,View previous,ViewGroup parent){
            Row item=previous==null?new Row():(Row)previous;
            item.bind(index);
            return item;
        }
    }
}
