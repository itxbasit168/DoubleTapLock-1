package com.example.doubletaplock;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.os.Build;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(48, 48, 48, 48);

        TextView info = new TextView(this);
        info.setTextSize(18);
        info.setText("Neeche settings chunein, phir Accessibility mein Double Tap Lock on karein.");
        layout.addView(info);

        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        addSwitch(layout, prefs, "tap_off", true, "Double tap se screen OFF (floating button)");
        addSwitch(layout, prefs, "tap_on", false,
                "Double tap se screen ON (phone ki body par thapki, battery zyada lagegi)");

        TextView label = new TextView(this);
        label.setText("Thapki ki sensitivity (daayen = zyada). Agli baar screen off hone par lagegi.");
        layout.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(prefs.getInt("sensitivity", 60));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                prefs.edit().putInt("sensitivity", value).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        layout.addView(bar);

        addButton(layout, "Accessibility settings kholein", Settings.ACTION_ACCESSIBILITY_SETTINGS);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Button admin = new Button(this);
            admin.setText("Screen lock permission dein");
            admin.setOnClickListener(v -> startActivity(
                    new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                    new ComponentName(this, AdminReceiver.class))));
            layout.addView(admin);
        }
        addButton(layout, "Face unlock settings", Settings.ACTION_SECURITY_SETTINGS);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.addView(layout);
        setContentView(scroll);
    }

    private void addSwitch(LinearLayout layout, SharedPreferences prefs, String key,
                           boolean initial, String label) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setPadding(0, 32, 0, 32);
        s.setChecked(prefs.getBoolean(key, initial));
        s.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
        layout.addView(s);
    }

    private void addButton(LinearLayout layout, String label, String action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(v -> startActivity(new Intent(action)));
        layout.addView(b);
    }
}
