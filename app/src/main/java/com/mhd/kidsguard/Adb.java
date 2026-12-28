package com.mhd.kidsguard;
import android.app.AppOpsManager;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import com.tananaev.adblib.*;
import java.io.File;
import java.net.*;
class Adb {
  static boolean granted(Context c) {
    AppOpsManager o = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
    boolean usage = o.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    return usage && (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c));
  }
  static void grant(Context c) {
    String a = "appops set " + c.getPackageName() + " ";
    run(c, a + "GET_USAGE_STATS allow; " + a + "SYSTEM_ALERT_WINDOW allow");
  }
  static void sleepTv(Context c) { run(c, "input keyevent 223"); }
  static synchronized AdbCrypto key(Context c) throws Exception {
    AdbBase64 b = d -> Base64.encodeToString(d, Base64.NO_WRAP);
    File pri = new File(c.getFilesDir(), "adb"), pub = new File(c.getFilesDir(), "adb.pub");
    if (pri.exists() && pub.exists()) return AdbCrypto.loadAdbKeyPair(b, pri, pub);
    AdbCrypto k = AdbCrypto.generateAdbKeyPair(b);
    k.saveAdbKeyPair(pri, pub);
    return k;
  }
  static void run(final Context c, final String cmd) {
    new Thread(() -> {
      try {
        Socket s = new Socket();
        s.connect(new InetSocketAddress("127.0.0.1", 5555), 3000);
        AdbConnection a = AdbConnection.create(s, key(c));
        a.connect();
        a.open("shell:" + cmd);
        Thread.sleep(2000);
        a.close();
      } catch (Exception e) { android.util.Log.e("TVTime", "adb", e); }
    }).start();
  }
}
