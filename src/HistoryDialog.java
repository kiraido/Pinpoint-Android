package cn.local.pinpoint;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Local history only. Selecting a row never sends an intent to the service. */
final class HistoryDialog extends BaseAdapter implements SharedPreferences.OnSharedPreferenceChangeListener {
    private final Main main;
    private final SharedPreferences prefs;
    private final SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
    private final AlertDialog dialog;
    private final TextView hint;
    private final ListView list;
    private History history;

    HistoryDialog(Main main) {
        this.main = main;
        prefs = main.prefs;
        LinearLayout panel = new LinearLayout(main);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(main.dp(18), main.dp(6), main.dp(18), 0);
        Switch keep = new Switch(main);
        keep.setText("保存模拟历史");
        keep.setTextColor(main.ink);
        keep.setTextSize(16);
        keep.setMinHeight(main.dp(48));
        keep.setChecked(prefs.getBoolean(History.ENABLED, true));
        keep.setOnCheckedChangeListener((v, checked) ->
                prefs.edit().putBoolean(History.ENABLED, checked).apply());
        panel.addView(keep, -1, -2);
        hint = new TextView(main);
        hint.setTextColor(main.muted);
        hint.setTextSize(14);
        hint.setPadding(0, 0, 0, main.dp(12));
        panel.addView(hint, -1, -2);
        list = new ListView(main);
        list.setDividerHeight(main.dp(1));
        panel.addView(list, -1, -2);
        dialog = new AlertDialog.Builder(main).setTitle("历史记录")
                .setView(panel).setNegativeButton("关闭", null)
                .setNeutralButton("清空历史", null).create();
        dialog.setOnDismissListener(d -> prefs.unregisterOnSharedPreferenceChangeListener(this));
    }

    void show() {
        history = read();
        list.setAdapter(this);
        dialog.show();
        Button clear = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        clear.setTextColor(0xffad3e24);
        clear.setOnClickListener(v -> new AlertDialog.Builder(main)
                .setTitle("清空全部历史？")
                .setMessage("历史记录删除后无法恢复。首页输入和当前模拟保持不变。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, i) -> prefs.edit().remove(History.RECORDS).apply())
                .show());
        prefs.registerOnSharedPreferenceChangeListener(this);
        render();
    }

    private History read() { return new History(prefs.getString(History.RECORDS, "")); }

    private void render() {
        boolean enabled = prefs.getBoolean(History.ENABLED, true);
        String info = enabled ? "仅在本机保留最近 " + History.LIMIT + " 组，同一来源的重复坐标置顶。"
                              : "已暂停新增历史，首页仍会记住最近提交的输入。";
        hint.setText(info + (getCount() == 0 ? "\n\n暂无历史记录" : "\n点击坐标回填，不会自动开始或更新。"));
        list.setVisibility(getCount() == 0 ? View.GONE : View.VISIBLE);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(getCount() == 0 ? View.GONE : View.VISIBLE);
        notifyDataSetChanged();
    }

    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (!dialog.isShowing()) return;
        if (History.RECORDS.equals(key)) history = read();
        else if (!History.ENABLED.equals(key)) return;
        render();
    }

    private void confirmRemove(History.Entry selected) {
        new AlertDialog.Builder(main).setTitle("删除这条历史？")
                .setMessage(selected.source.label + "\n" + selected.pair() + "\n"
                        + format.format(new Date(selected.time)))
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, i) -> {
                    History latest = read();
                    if (!latest.remove(selected)) return;
                    SharedPreferences.Editor edit = prefs.edit();
                    if (latest.size() == 0) edit.remove(History.RECORDS);
                    else edit.putString(History.RECORDS, latest.encode());
                    edit.apply();
                }).show();
    }

    public int getCount() { return history.size(); }
    public History.Entry getItem(int index) { return history.get(index); }
    public long getItemId(int index) { return index; }

    public View getView(int index, View old, ViewGroup parent) {
        LinearLayout row = (LinearLayout) old;
        if (row == null) {
            row = new LinearLayout(main);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, main.dp(6), 0, main.dp(6));
            LinearLayout body = new LinearLayout(main);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(main.dp(10), main.dp(10), main.dp(8), main.dp(10));
            body.setBackground(main.bg(0xfff1f5ff));
            body.setFocusable(true);
            for (int i=0; i<3; i++) {
                TextView label = new TextView(main);
                label.setTextColor(i==1 ? main.ink : main.muted);
                label.setTextSize(i==1 ? 16 : 13);
                label.setTextDirection(View.TEXT_DIRECTION_LTR);
                label.setPadding(0, main.dp(2), 0, main.dp(2));
                body.addView(label, -1, -2);
            }
            row.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
            Button delete = new Button(main, null, android.R.attr.borderlessButtonStyle);
            delete.setText("删除");
            delete.setTextSize(14);
            delete.setTextColor(0xffad3e24);
            delete.setPadding(0,0,0,0);
            delete.setMinHeight(main.dp(48));
            row.addView(delete, main.dp(54), -2);
        }
        History.Entry entry = getItem(index);
        LinearLayout body = (LinearLayout) row.getChildAt(0);
        TextView date = (TextView) body.getChildAt(0);
        TextView point = (TextView) body.getChildAt(1);
        TextView wgs = (TextView) body.getChildAt(2);
        date.setText(format.format(new Date(entry.time)));
        point.setText(entry.source.label + "\n" + entry.pair());
        wgs.setVisibility(entry.source == Coordinates.Crs.WGS ? View.GONE : View.VISIBLE);
        wgs.setText("WGS-84  " + entry.wgs());
        body.setOnClickListener(v -> { main.recall(entry); dialog.dismiss(); });
        View delete = row.getChildAt(1);
        delete.setContentDescription("删除 " + entry.source.label + " " + entry.pair());
        delete.setOnClickListener(v -> confirmRemove(entry));
        return row;
    }
}
