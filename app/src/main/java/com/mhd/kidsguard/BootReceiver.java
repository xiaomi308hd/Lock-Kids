package com.mhd.kidsguard;
import android.content.*;
import android.os.Build;
public class BootReceiver extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) { start(c); }
  static void start(Context c) {
    Intent s = new Intent(c, MonitorService.class);
    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
  }
}
