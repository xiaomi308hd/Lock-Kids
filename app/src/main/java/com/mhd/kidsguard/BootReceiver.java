package com.mhd.kidsguard;
import android.content.*;
import android.os.Build;
public class BootReceiver extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    String a = "" + i.getAction();
    if (a.contains("BOOT") || a.contains("QUICKBOOT")) {
      c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, "com.mhd.kidsguard.Launcher"), 1, 1);
      c.getSharedPreferences("s", 0).edit().putLong("hideAt", System.currentTimeMillis() + 600000).apply();
    }
    start(c);
  }
  static void start(Context c) {
    Intent s = new Intent(c, MonitorService.class);
    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
  }
}
