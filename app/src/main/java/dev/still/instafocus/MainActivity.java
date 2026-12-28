package dev.still.instafocus;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** The only screen in the companion. Instagram Lite handles the entire Instagram session. */
public final class MainActivity extends Activity {
    private static final int FILL=-1, WRAP=-2;
    private LinearLayout column;
    private TextView status, description;
    private Button settings, launch;
    private boolean enabled;

    private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    private void row(View v,int width,int height,int margin) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,height);
        p.topMargin=dp(margin);
        column.addView(v,p);
    }
    private TextView text(String value,int size,int color,int margin,boolean bold) {
        TextView v=new TextView(this);
        v.setText(value);
        v.setTextColor(getColor(color));
        v.setTextSize(size);
        v.setLineSpacing(0,1.12f);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        row(v,FILL,WRAP,margin);
        return v;
    }
    private Button button(int margin,boolean primary) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(getColor(primary?R.color.paper:R.color.ink));
        b.setMinHeight(dp(54));
        b.setPadding(dp(16),dp(13),dp(16),dp(13));
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(getColor(primary?R.color.pine:R.color.line));
        shape.setCornerRadius(dp(18));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x326aaf99),shape,null));
        b.setElevation(0);
        row(b,FILL,WRAP,margin);
        return b;
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.paper));
        if (Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener(){
                public WindowInsets onApplyWindowInsets(View v,WindowInsets w) {
                    Insets s=w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(s.left,s.top,s.right,s.bottom);
                    return WindowInsets.CONSUMED;
                }
            });
        } else scroll.setFitsSystemWindows(true);
        FrameLayout canvas=new FrameLayout(this);
        scroll.addView(canvas,new FrameLayout.LayoutParams(FILL,WRAP));
        column=new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(26),dp(34),dp(26),dp(34));
        int width=Math.min(dp(520),dp(getResources().getConfiguration().screenWidthDp));
        canvas.addView(column,new FrameLayout.LayoutParams(width>0?width:FILL,WRAP,Gravity.CENTER));
        ImageView badge=new ImageView(this);
        badge.setImageResource(R.mipmap.still);
        row(badge,dp(62),dp(62),0);
        status=text("",13,R.color.pine,26,true);
        status.setLetterSpacing(0.1f);
        text("Hide two tabs",32,R.color.ink,8,true);
        description=text("",16,R.color.muted,10,false);
        launch=button(26,true);
        settings=button(10,false);
        text("Only the Reels and Explore shortcuts are covered. If Search and Explore share a tab, that shortcut is covered too.",14,R.color.muted,22,false);
        text("This independent companion has no internet access. It never asks for your Instagram login.",14,R.color.muted,10,false);
        openAction=new View.OnClickListener(){
            @Override public void onClick(View v) {openLite();}
        };
        setupAction=new View.OnClickListener(){
            @Override public void onClick(View v) {
                if (enabled) {openSettings();return;}
                new AlertDialog.Builder(MainActivity.this).setTitle("About Accessibility access")
                    .setMessage("Android gives this service access to screen content and allows it to cover controls. It checks Instagram Lite navigation labels and positions to cover two shortcuts. No screen data is saved or sent.\n\nIn Accessibility, find Bullshit Free Insta · Hide tabs under installed apps or services. You can turn it off there anytime.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Open settings",new DialogInterface.OnClickListener(){
                        @Override public void onClick(DialogInterface dialog,int which) {openSettings();}
                    }).show();
            }
        };
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        enabled=false;
        AccessibilityManager manager=(AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        ComponentName own=new ComponentName(this,TabGuard.class);
        for (AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            ResolveInfo r=info.getResolveInfo();
            if (r!=null && r.serviceInfo!=null && own.equals(new ComponentName(r.serviceInfo.packageName,r.serviceInfo.name))) {
                enabled=true;
                break;
            }
        }
        boolean installed=getPackageManager().getLaunchIntentForPackage(Tabs.LITE)!=null;
        status.setText(!installed?"SETUP  /  1 OF 2":enabled?"FILTER ENABLED":"SETUP  /  2 OF 2");
        description.setText(!installed?"Get the official Instagram Lite app first. Then come back here to set up the filter.":
            enabled?"Open Instagram Lite as usual. Your feed, Stories and chats stay in Lite. The filter runs while Lite is open.":
            "Turn on the filter in Android Accessibility. Then open Instagram Lite from here or its usual icon.");
        launch.setText(!installed?"Get Instagram Lite":enabled?"Open Instagram Lite":"Open Lite without filter");
        settings.setText(enabled?"Manage filter":"Set up filter");
        // Prefer the setup step when Lite is already installed.
        if (installed && !enabled) {
            launch.setText("Set up filter");
            settings.setText("Open Lite without filter");
        }
        launch.setOnClickListener(installed && !enabled?setupAction:openAction);
        settings.setOnClickListener(installed && !enabled?openAction:setupAction);
        settings.setVisibility(installed||enabled ? View.VISIBLE:View.GONE);
    }
    private View.OnClickListener setupAction,openAction;

    private void openSettings() {
        try {startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch (ActivityNotFoundException unavailable) {
            Toast.makeText(this,"Open Accessibility in Android Settings.",Toast.LENGTH_LONG).show();
        }
    }
    private void openLite() {
        Intent app=getPackageManager().getLaunchIntentForPackage(Tabs.LITE);
        if (app==null) app=new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id="+Tabs.LITE));
        try {startActivity(app);}
        catch (ActivityNotFoundException unavailable) {
            Toast.makeText(this,"Find Instagram Lite by Meta in Google Play.",Toast.LENGTH_LONG).show();
        }
    }
}
