package com.dongwon.sleeptimeline;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

/** Opt-in, limited to Play and locally selected packages. */
public final class AppBlockService extends AccessibilityService {
    static volatile boolean connected;
    private BlockCatalog catalog;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (p, key) -> {
        if (connected) configure();
    };

    private void configure() {
        catalog = BlockStore.load(this);
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.packageNames = catalog.packages();
            setServiceInfo(info);
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long nextStore, nextHome, nextNotice;
    private boolean pending;
    private int remaining;
    private final Rect bounds = new Rect();
    private final Runnable inspect = () -> {
        pending = false;
        checkStore();
    };

    private boolean blocked(String pkg) {
        return BlockRules.blocks(catalog,pkg,BlockRules.EATS.equals(pkg) && EatsReward.left(this)>0);
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener rewards = (p,key) -> {
        if ("end".equals(key)) scheduleExpiry();
    };
    // Handler delays exclude deep sleep. Reconcile the clock after wake-up.
    private boolean listening;
    private final BroadcastReceiver wake = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (EatsReward.prefs(context).contains("end")) scheduleExpiry();
        }
    };
    private final Runnable expiry = this::scheduleExpiry;
    private void scheduleExpiry() {
        handler.removeCallbacks(expiry);
        if (!connected) return;
        long left=EatsReward.left(this);
        if (left>0) {
            handler.postDelayed(expiry,left);
        } else {
            handler.removeCallbacks(recheck);
            handler.post(recheck);
            handler.removeCallbacks(inspect);
            pending=true;
            handler.post(inspect);
        }
    }

    // Window changes can arrive before the new root is ready. Recheck once,
    // and only act if a target is actually in front at that point.
    private final Runnable recheck = () -> {
        if (!connected) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (blocked(String.valueOf(root.getPackageName()))) goHome();
        } finally { root.recycle(); }
    };

    @Override protected void onServiceConnected() {
        configure();
        BlockStore.prefs(this).registerOnSharedPreferenceChangeListener(changes);
        connected = true;
        if (!listening) {
            registerReceiver(wake,new IntentFilter(Intent.ACTION_SCREEN_ON));
            listening=true;
        }
        EatsReward.prefs(this).registerOnSharedPreferenceChangeListener(rewards);
        scheduleExpiry();
    }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        connected = false;
        if (listening) { unregisterReceiver(wake); listening=false; }
        EatsReward.prefs(this).unregisterOnSharedPreferenceChangeListener(rewards);
        handler.removeCallbacks(expiry);
        BlockStore.prefs(this).unregisterOnSharedPreferenceChangeListener(changes);
        onInterrupt();
    }

    @Override public void onInterrupt() {
        handler.removeCallbacks(inspect);
        handler.removeCallbacks(recheck);
        pending = false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!connected || event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        long now = SystemClock.uptimeMillis();
        if (blocked(pkg)) {
            handler.removeCallbacks(inspect);
            pending = false;
            if (now < nextHome) {
                if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                    handler.postDelayed(recheck, nextHome - now);
                return;
            }
            // Confirm the foreground window. Never read either target's text.
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                try {
                    if (!pkg.equals(String.valueOf(root.getPackageName()))) {
                        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                            handler.postDelayed(recheck, 100);
                        return;
                    }
                } finally { root.recycle(); }
            } else if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    || now - event.getEventTime() > 500) return;
            goHome();
        } else if (BlockRules.STORE.equals(pkg) && !pending) {
            // Coalesce changes during scrolling. A later event cannot postpone a queued check.
            pending = true;
            handler.postDelayed(inspect, Math.max(0, nextStore - now));
        }
    }

    private void goHome() {
        handler.removeCallbacks(recheck);
        nextHome = SystemClock.uptimeMillis() + 220;
        if (performGlobalAction(GLOBAL_ACTION_HOME)) notice("앱 실행을 차단했어.");
    }

    private void checkStore() {
        if (!connected) return;
        nextStore = SystemClock.uptimeMillis() + 110;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (!BlockRules.STORE.equals(String.valueOf(root.getPackageName()))) return;
            root.getBoundsInScreen(bounds);
            int top = bounds.top;
            BlockRules rules = new BlockRules(catalog, EatsReward.left(this)>0);
            remaining = 200;
            collect(root, rules, top, getResources().getDisplayMetrics().density, 0);
            // A window may have changed while traversing it.
            if (!rules.matches()) return;
            AccessibilityNodeInfo current = getRootInActiveWindow();
            if (current == null) return;
            try {
                if (current.getWindowId() != root.getWindowId()
                        || !BlockRules.STORE.equals(String.valueOf(current.getPackageName()))) return;
            } finally { current.recycle(); }
            nextStore = SystemClock.uptimeMillis() + 320;
            if (performGlobalAction(GLOBAL_ACTION_BACK)) notice("설치 화면을 차단했어.");
        } finally { root.recycle(); }
    }

    private void collect(AccessibilityNodeInfo node, BlockRules rules, int top, float density, int depth) {
        if (depth > 32 || remaining-- <= 0 || node.isEditable() || node.isPassword()) return;
        if (node.isVisibleToUser()) {
            node.getBoundsInScreen(bounds);
            int y = Math.round((bounds.centerY() - top) / density);
            rules.add(node.getText(), y);
            rules.add(node.getContentDescription(), y);
        }
        int count = Math.min(node.getChildCount(), 200);
        for (int i = 0; i < count && remaining > 0; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            try { collect(child, rules, top, density, depth + 1); }
            finally { child.recycle(); }
        }
    }

    private void notice(String message) {
        long now = SystemClock.uptimeMillis();
        if (now < nextNotice) return;
        nextNotice = now + 2000;
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
