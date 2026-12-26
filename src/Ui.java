package cn.local.pinpoint;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

abstract class Ui extends Activity {
    boolean dark;
    int paper, surface, ink, muted, blue, soft, rule, red, warning, primary;

    void palette(boolean night) {
        dark = night;
        setTheme(dark ? android.R.style.Theme_Material_NoActionBar
                      : android.R.style.Theme_Material_Light_NoActionBar);
        paper   = dark ? 0xff0d1423 : 0xfff3f6fb;
        surface = dark ? 0xff192437 : 0xffffffff;
        ink     = dark ? 0xffeff5ff : 0xff101f38;
        muted   = dark ? 0xffa6b6d0 : 0xff53657f;
        blue    = dark ? 0xff95beff : 0xff175add;
        soft    = dark ? 0xff20365c : 0xffeaf2ff;
        rule    = dark ? 0xff2d3c54 : 0xffe4eaf3;
        red     = dark ? 0xffffaaa6 : 0xffbd3736;
        warning = dark ? 0xff442125 : 0xfffff0ee;
        primary = dark ? 0xff3069e4 : 0xff165deb;
    }

    void fitWindow(View root) {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets a = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(a.left, a.top, a.right, a.bottom);
                return insets;
            });
        } else {
            window.setStatusBarColor(paper);
            window.setNavigationBarColor(surface);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                       WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController c = window.getInsetsController();
            if (c != null) c.setSystemBarsAppearance(dark ? 0 : bars, bars);
        } else {
            window.getDecorView().setSystemUiVisibility(dark ? 0 :
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    int color(boolean active) { return active ? blue : muted; }
    LinearLayout.LayoutParams flex() { return new LinearLayout.LayoutParams(0,-2,1); }
    LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(-1,0,1); }
    void pad(View v,int h,int vertical) { v.setPadding(dp(h),dp(vertical),dp(h),dp(vertical)); }
    LinearLayout stack() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    LinearLayout row() {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    void add(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(gap);
        parent.addView(child,params);
    }
    void divider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(rule);
        parent.addView(v,-1,dp(1));
    }
    GradientDrawable bg(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
    Drawable ripple(int color,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x332979f4),bg(color,radius),bg(-1,radius));
    }
    LinearLayout panel() {
        LinearLayout p = stack();
        p.setBackground(bg(surface,20));
        p.setElevation(dp(1));
        pad(p,16,10);
        return p;
    }
    TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2),1);
        return t;
    }
    void content(TextView v,String value) {
        if (!value.contentEquals(v.getText())) v.setText(value);
    }
    Drawable icon(int res, int tint, int size) {
        Drawable d = getDrawable(res).mutate();
        d.setTint(tint);
        d.setBounds(0,0,dp(size),dp(size));
        return d;
    }
    Button button(String s,int symbol,int fg,int fill,View.OnClickListener click) {
        Button b = new Button(this);
        b.setStateListAnimator(null);
        b.setBackground(ripple(fill,14));
        b.setAllCaps(false);
        b.setText(s);
        b.setTextSize(14);
        b.setTextColor(fg);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(46));
        b.setMinimumHeight(dp(46));
        b.setIncludeFontPadding(false);
        b.setPadding(dp(5),dp(6),dp(5),dp(6));
        b.setCompoundDrawablePadding(dp(5));
        if (symbol != 0) b.setCompoundDrawablesRelative(icon(symbol,fg,17), null,null,null);
        b.setOnClickListener(click);
        return b;
    }
    ImageButton tool(int symbol,String description,int fg,int fill,View.OnClickListener click) {
        ImageButton b = new ImageButton(this);
        b.setImageDrawable(icon(symbol,fg,21));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setBackground(ripple(fill,24));
        pad(b,12,12);
        b.setContentDescription(description);
        b.setOnClickListener(click);
        return b;
    }
    Switch toggle(String label, boolean checked) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setMinHeight(dp(54));
        s.setTextColor(ink);
        s.setChecked(checked);
        int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{primary,muted}));
        s.setTrackTintList(new ColorStateList(states,new int[]{blue & 0x66ffffff,rule}));
        return s;
    }
}
