package no.knobbridge.eversolo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        Config cfg=Config.load(c);
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) && cfg.boot && Config.prefs(c).getBoolean("enabled",false) && !cfg.host.isEmpty() && c.checkSelfPermission("android.permission.READ_LOGS")==PackageManager.PERMISSION_GRANTED) {
            c.startForegroundService(new Intent(c,BridgeService.class));
        }
    }
}
