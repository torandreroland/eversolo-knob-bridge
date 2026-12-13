package no.knobbridge.eversolo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean update = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!boot && !update) return;

        Config cfg = Config.load(c);
        // Boot preference controls device reboot only. Updates restore an
        // enabled bridge regardless of whether automatic boot startup is on.
        if ((boot && !cfg.boot)
                || !Config.prefs(c).getBoolean("enabled", false)
                || cfg.host.isEmpty()
                || c.checkSelfPermission("android.permission.READ_LOGS") != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        try {
            cfg.validate();
            c.startForegroundService(new Intent(c, BridgeService.class));
        } catch (RuntimeException e) {
            // Vendor firmware may restrict foreground service startup.
            Log.w("KnobBridge", "Unable to restart bridge after boot or update", e);
        }
    }
}
