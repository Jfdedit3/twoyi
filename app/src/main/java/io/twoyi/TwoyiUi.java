package io.twoyi;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.*;
import android.widget.*;
final class TwoyiUi {
    static final int BG=0xff101318,CARD=0xff1a2028,BORDER=0xff303a46,TEXT=0xffeef3fa,MUTED=0xffa5b1c2,ACCENT=0xffa5c9ff,DARK=0xff132b4d;
    final Activity a;
    TwoyiUi(Activity a){this.a=a;}
    int dp(float n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    LinearLayout column(){LinearLayout l=new LinearLayout(a);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(a);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String t,int size,int color,boolean bold){TextView v=new TextView(a);v.setText(t);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.create("sans-serif-medium",0));return v;}
    void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
    void gap(LinearLayout l,int n){l.addView(new View(a),new LinearLayout.LayoutParams(1,dp(n)));}
    LinearLayout card(LinearLayout parent){LinearLayout c=column();pad(c,16);c.setBackground(shape(CARD,20,BORDER));add(parent,c);return c;}
    Button button(String text,boolean primary,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(text);b.setTextSize(13);b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{MUTED,primary?DARK:TEXT}));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337eacff),shape(primary?ACCENT:CARD,14,primary?0:BORDER),null));b.setPadding(dp(8),dp(8),dp(8),dp(8));b.setOnClickListener(v->action.run());return b;}
    void chrome(){a.getWindow().setStatusBarColor(BG);a.getWindow().setNavigationBarColor(BG);a.getWindow().getDecorView().setSystemUiVisibility(0);}
    void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);l.addView(v,p);}
    void weight(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);l.addView(v,p);}
}
