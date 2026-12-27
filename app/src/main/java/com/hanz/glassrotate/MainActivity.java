package com.hanz.glassrotate;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String pkg = getPackageName();
        new Thread(() -> {
            boolean ok = Root.run("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
            Root.run("pm grant " + pkg + " android.permission.POST_NOTIFICATIONS");
            runOnUiThread(() -> {
                if (ok) startForegroundService(new Intent(this, OverlayService.class));
                else Toast.makeText(this, "Akses root ditolak", Toast.LENGTH_LONG).show();
                finish();
            });
        }).start();
    }
}
