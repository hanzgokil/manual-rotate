package com.hanz.glassrotate;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class OverlayService extends Service {
    private final ExecutorService shell = Executors.newSingleThreadExecutor();
    private Dialog panel;
    private Consumer<Boolean> blurListener;
    private float downX, downY;
    private int startX, startY;
    private boolean dragging;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "STOP".equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        goForeground();
        if (panel == null) showPanel();
        return START_STICKY;
    }

    private void goForeground() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("overlay", "Overlay", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, OverlayService.class).setAction("STOP"),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "overlay")
                .setSmallIcon(android.R.drawable.ic_menu_rotate)
                .setContentTitle("Glass Rotate 1.4 aktif")
                .setContentText("Ketuk untuk tutup & kembalikan rotasi")
                .setContentIntent(stop)
                .build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable glass(int top, int bottom, float radius) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x66FFFFFF);
        return g;
    }

    private void showPanel() {
        panel = new Dialog(new ContextThemeWrapper(this, R.style.GlassDialog));
        panel.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = panel.getWindow();
        w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        GradientDrawable bg = glass(0x55FFFFFF, 0x22FFFFFF, 28);
        w.setBackgroundDrawable(bg);

        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(8), dp(8), dp(8), dp(8));
        box.addView(button("Potret", 0));
        box.addView(button("Lanskap", 1));
        TextView icon = new TextView(this);
        icon.setText("\u27F3");
        icon.setTextColor(Color.WHITE);
        icon.setTextSize(24);
        icon.setGravity(Gravity.CENTER);
        icon.setShadowLayer(4, 0, 1, 0x99000000);
        icon.setVisibility(View.GONE);
        box.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        box.setOnTouchListener(this::drag);
        // Tap area kaca = kecilkan jadi lingkaran; tap lingkaran = buka lagi.
        box.setOnClickListener(v -> {
            boolean mini = icon.getVisibility() != View.VISIBLE;
            for (int k = 0; k < box.getChildCount(); k++)
                box.getChildAt(k).setVisibility(mini ? View.GONE : View.VISIBLE);
            icon.setVisibility(mini ? View.VISIBLE : View.GONE);
            int pad = mini ? 0 : dp(8);
            box.setPadding(pad, pad, pad, pad);
            bg.setCornerRadius(dp(mini ? 26 : 28));
            WindowManager.LayoutParams a = w.getAttributes();
            a.width = dp(mini ? 52 : 240);
            a.height = dp(mini ? 52 : 60);
            w.setAttributes(a);
        });
        panel.setContentView(box);

        WindowManager.LayoutParams lp = w.getAttributes();
        lp.width = dp(240);      // 2 x (96 + 8 + 8) + padding 8 + 8
        lp.height = dp(60);      // 44 + padding 8 + 8
        w.getDecorView().setPadding(0, 0, 0, 0);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(16);
        lp.y = dp(120);
        w.setAttributes(lp);
        panel.show();

        // Blur bisa dimatikan sistem (battery saver / ROM): pakai latar lebih pekat.
        blurListener = enabled -> {
            w.setBackgroundBlurRadius(enabled ? dp(56) : 0);
            bg.setColors(enabled ? new int[]{0x55FFFFFF, 0x22FFFFFF}
                                 : new int[]{0xCC555566, 0xCC222233});
        };
        w.getWindowManager().addCrossWindowBlurEnabledListener(getMainExecutor(), blurListener);
    }

    private Button button(String text, int rotation) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        b.setShadowLayer(4, 0, 1, 0x99000000);
        b.setBackground(glass(0x66FFFFFF, 0x1AFFFFFF, 22));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(96), dp(44));
        p.setMargins(dp(8), 0, dp(8), 0);
        b.setLayoutParams(p);
        b.setOnClickListener(v -> rotate(rotation));
        b.setOnTouchListener(this::drag);
        return b;
    }

    /** Tangani sendiri semua sentuhan: bergerak = geser panel, diam = klik. */
    private boolean drag(View v, MotionEvent e) {
        Window w = panel.getWindow();
        WindowManager.LayoutParams lp = w.getAttributes();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                startX = lp.x;
                startY = lp.y;
                dragging = false;
                v.setPressed(true);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - downX;
                float dy = e.getRawY() - downY;
                if (!dragging && Math.hypot(dx, dy) > ViewConfiguration.get(this).getScaledTouchSlop()) {
                    dragging = true;
                    v.setPressed(false);
                }
                if (dragging) {
                    lp.x = startX + Math.round(dx);
                    lp.y = startY + Math.round(dy);
                    w.setAttributes(lp);
                }
                break;
            case MotionEvent.ACTION_UP:
                v.setPressed(false);
                if (!dragging) v.performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
                v.setPressed(false);
                break;
        }
        return true;
    }

    private void rotate(int rotation) {
        shell.execute(() -> {
            // Paksa juga app yang mengunci orientasinya sendiri.
            Root.run("cmd window set-ignore-orientation-request true");
            Root.run("cmd window fixed-to-user-rotation enabled");
            if (!Root.run("cmd window user-rotation lock " + rotation)) {
                Root.run("settings put system accelerometer_rotation 0");
                Root.run("settings put system user_rotation " + rotation);
            }
        });
    }

    @Override
    public void onDestroy() {
        if (panel != null) {
            if (blurListener != null)
                panel.getWindow().getWindowManager()
                        .removeCrossWindowBlurEnabledListener(blurListener);
            panel.dismiss();
            panel = null;
        }
        shell.execute(() -> {
            Root.run("cmd window set-ignore-orientation-request false");
            Root.run("cmd window fixed-to-user-rotation default");
            Root.run("cmd window user-rotation free");
        });
        shell.shutdown();
        super.onDestroy();
    }
}
