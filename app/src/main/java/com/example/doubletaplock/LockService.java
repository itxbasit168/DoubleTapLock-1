package com.example.doubletaplock;

import android.accessibilityservice.AccessibilityService;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.os.Build;
import android.widget.Toast;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.PowerManager;
import android.view.View;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;

/**
 * Floating button: double tap = screen off.
 * Screen off ho to accelerometer se phone ki body par double tap = screen on.
 */
public class LockService extends AccessibilityService implements SensorEventListener {
    private static final long MIN_GAP_MS = 120;
    private static final long MAX_GAP_MS = 500;

    private SharedPreferences prefs;
    private SensorManager sensors;
    private PowerManager power;
    private PowerManager.WakeLock cpuLock;
    private boolean listening;
    private final float[] last = new float[3];
    private boolean hasLast;
    private long firstTap, listenFrom;
    private float threshold;

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) startListening();
            else stopListening();
        }
    };

    // Strong reference zaroori hai, SharedPreferences weak reference rakhta hai.
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (p, key) -> updateButton();

    private TextView button;
    private WindowManager windowManager;

    @Override
    protected void onServiceConnected() {
        if (button != null) return;
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        sensors = getSystemService(SensorManager.class);
        power = getSystemService(PowerManager.class);
        cpuLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DoubleTapLock:listen");
        cpuLock.setReferenceCounted(false);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, filter);
        prefs.registerOnSharedPreferenceChangeListener(prefListener);

        windowManager = getSystemService(WindowManager.class);
        int size = (int) (56 * getResources().getDisplayMetrics().density);

        button = new TextView(this);
        button.setText("OFF");
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xAA222222);
        button.setBackground(circle);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 0;
        params.y = size * 4;

        GestureDetector detector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
            private int startX, startY;

            @Override public boolean onDown(MotionEvent e) {
                startX = params.x;
                startY = params.y;
                return true;
            }

            @Override public boolean onDoubleTap(MotionEvent e) {
                lockScreen();
                return true;
            }

            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (a == null) return false;
                params.x = startX + (int) (b.getRawX() - a.getRawX());
                params.y = startY + (int) (b.getRawY() - a.getRawY());
                windowManager.updateViewLayout(button, params);
                return true;
            }
        });
        button.setOnTouchListener((v, e) -> detector.onTouchEvent(e));
        windowManager.addView(button, params);
        updateButton();
        if (!power.isInteractive()) startListening();
    }

    private void lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            return;
        }
        DevicePolicyManager policy = getSystemService(DevicePolicyManager.class);
        if (policy.isAdminActive(new ComponentName(this, AdminReceiver.class))) {
            policy.lockNow();
        } else {
            Toast.makeText(this, "Pehle app mein Screen lock permission dein",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void updateButton() {
        if (button != null) {
            button.setVisibility(prefs.getBoolean("tap_off", true) ? View.VISIBLE : View.GONE);
        }
    }

    private void startListening() {
        if (listening || !prefs.getBoolean("tap_on", false)) return;
        Sensor accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) return;
        // Sensitivity 0..100: zyada value = halki thapki bhi kaafi.
        threshold = 6f - prefs.getInt("sensitivity", 60) * 0.05f;
        hasLast = false;
        firstTap = 0;
        listenFrom = System.currentTimeMillis() + 1500;
        cpuLock.acquire();
        sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        listening = true;
    }

    private void stopListening() {
        if (!listening) return;
        sensors.unregisterListener(this);
        if (cpuLock.isHeld()) cpuLock.release();
        listening = false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float dx = event.values[0] - last[0];
        float dy = event.values[1] - last[1];
        float dz = event.values[2] - last[2];
        System.arraycopy(event.values, 0, last, 0, 3);
        if (!hasLast) { hasLast = true; return; }

        long now = System.currentTimeMillis();
        if (now < listenFrom || Math.sqrt(dx * dx + dy * dy + dz * dz) < threshold) return;

        long gap = now - firstTap;
        if (gap < MIN_GAP_MS) return;          // pehli thapki ki vibration
        if (gap <= MAX_GAP_MS) wakeScreen();
        else firstTap = now;
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    @SuppressWarnings("deprecation")
    private void wakeScreen() {
        firstTap = 0;
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                | PowerManager.ACQUIRE_CAUSES_WAKEUP, "DoubleTapLock:wake").acquire(3000);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        if (prefs != null) {
            stopListening();
            unregisterReceiver(screenReceiver);
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        }
        if (button != null) windowManager.removeView(button);
        button = null;
        super.onDestroy();
    }
}
