package dev.still.instafocus;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.List;

/** Opt-in, local covers for two Lite navigation controls. No actions on other apps. */
public final class TabGuard extends AccessibilityService {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final View[] covers = new View[2];
    private WindowManager windows;
    private int budget, owner = -1;
    private boolean scanning;
    private long lastScan;
    private static final int MAX_NODES = 420;

    @Override protected void onServiceConnected() {
        windows = (WindowManager)getSystemService(WINDOW_SERVICE);
        queue();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event==null || !Tabs.LITE.contentEquals(safe(event.getPackageName()))) {
            clear();
            return;
        }
        if (event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            clear();
            lastScan=0;
        }
        queue();
    }

    private static CharSequence safe(CharSequence value) {return value==null ? "" : value;}
    private void queue() {
        if (windows==null || scanning) return;
        scanning=true;
        ui.postDelayed(scan,Math.max(0,120-(SystemClock.uptimeMillis()-lastScan)));
    }

    private static Tabs.Box bounds(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return new Tabs.Box(r.left,r.top,r.right,r.bottom);
    }

    // Only use screen bounds, IDs and short control descriptions. Do not ask for
    // node text, accessibility event text, credentials, screenshots or gestures.
    private void collect(AccessibilityNodeInfo n, Tabs tabs, Tabs.Box parentTarget, int depth) {
        if (--budget<0 || depth>36 || n.isEditable() || n.isPassword()) return;
        Tabs.Box b=bounds(n);
        if (depth>0 && b.width()>0 && b.height()>0 && !tabs.edge(b)) return;
        Tabs.Box target=parentTarget;
        if (n.isVisibleToUser() && tabs.plausible(b)) {
            if (n.isClickable()) target=b;
            Tabs.Kind kind=Tabs.identify(n.getViewIdResourceName(),n.getContentDescription());
            if (kind!=Tabs.Kind.NONE) {
                tabs.add(kind,target!=null && b.inside(target) ? target : b);
            }
        }
        int count=n.getChildCount();
        // Native navigation is usually drawn above the feed (the last child).
        for (int i=count-1; i>=0 && budget>0; --i) {
            AccessibilityNodeInfo child=n.getChild(i);
            if (child==null) continue;
            try {collect(child,tabs,target,depth+1);}
            finally {child.recycle();}
        }
    }

    private boolean activeLite(AccessibilityNodeInfo root) {
        if (root==null || !Tabs.LITE.contentEquals(safe(root.getPackageName()))) return false;
        AccessibilityWindowInfo w=root.getWindow();
        if (w==null) return true; // Some Android versions omit window metadata.
        try {
            return w.isActive() && w.isFocused() && w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION
                    && (Build.VERSION.SDK_INT<33 || w.getDisplayId()==0);
        } finally {w.recycle();}
    }

    private final Runnable scan=new Runnable() {
        @Override public void run() {
            scanning=false;
            lastScan=SystemClock.uptimeMillis();
            AccessibilityNodeInfo root=null;
            try {
                root=getRootInActiveWindow();
                if (!activeLite(root)) {clear(); return;}
                Tabs tabs=new Tabs(bounds(root),getResources().getDisplayMetrics().density);
                budget=MAX_NODES;
                collect(root,tabs,null,0);
                List<Tabs.Item> hits=tabs.matches();
                if (hits.isEmpty()) {clear(); return;}
                int window=root.getWindowId();
                if (owner!=window) removeCovers();
                owner=window;
                for (int i=0;i<covers.length;i++) {
                    if (i<hits.size()) display(i,hits.get(i));
                    else remove(i);
                }
                ui.removeCallbacks(checkOwner);
                ui.postDelayed(checkOwner,150);
            } catch (RuntimeException unavailable) {
                // Stale windows and revoked access must leave every control reachable.
                clear();
            } finally {if (root!=null) root.recycle();}
        }
    };

    // Android scopes callbacks to Lite. Detect switching away even when the next
    // app produces no matching event. Never traverse a different app's screen.
    private final Runnable checkOwner=new Runnable() {
        @Override public void run() {
            AccessibilityNodeInfo root=null;
            try {
                root=getRootInActiveWindow();
                if (!activeLite(root) || root.getWindowId()!=owner) {clear();return;}
                if (SystemClock.uptimeMillis()-lastScan>1050) queue();
                ui.postDelayed(this,150);
            } catch (RuntimeException unavailable) {clear();}
            finally { if(root!=null) root.recycle(); }
        }
    };

    private void display(int slot,Tabs.Item item) {
        Tabs.Box b=item.box;
        View v=covers[slot];
        if (v==null) {
            v=new View(this);
            v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            v.setClickable(true);
            v.setFocusable(false);
            v.setSoundEffectsEnabled(false);
            boolean dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            v.setBackgroundColor(dark ? 0xff0c1014 : 0xffffffff);
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(b.width(),b.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
            p.gravity=Gravity.TOP|Gravity.LEFT;
            p.x=b.l; p.y=b.t;
            if (Build.VERSION.SDK_INT>=30) p.setFitInsetsTypes(0);
            p.setTitle("Bullshit Free Insta • blocked tab");
            windows.addView(v,p);
            covers[slot]=v;
        } else {
            WindowManager.LayoutParams p=(WindowManager.LayoutParams)v.getLayoutParams();
            if (p.x!=b.l || p.y!=b.t || p.width!=b.width() || p.height!=b.height()) {
                p.x=b.l; p.y=b.t; p.width=b.width(); p.height=b.height();
                windows.updateViewLayout(v,p);
            }
        }
    }

    private void remove(int i) {
        if (covers[i]==null) return;
        try {windows.removeViewImmediate(covers[i]);}
        catch (IllegalArgumentException detached) { /* Android already removed it. */ }
        covers[i]=null;
    }
    private void removeCovers() {remove(0);remove(1);owner=-1;}
    private void clear() {
        ui.removeCallbacksAndMessages(null);
        scanning=false;
        removeCovers();
    }
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        clear();queue();
    }
    @Override public void onInterrupt() {clear();}
    @Override public boolean onUnbind(Intent intent) {clear();windows=null;return super.onUnbind(intent);}
    @Override public void onDestroy() {clear();windows=null;super.onDestroy();}
}
