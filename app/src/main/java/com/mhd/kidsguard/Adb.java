package com.mhd.kidsguard;
import android.content.Context;
import android.util.Base64;
import com.tananaev.adblib.*;
import java.io.File;
import java.net.*;
class Adb {
  static void sleepTv(final Context c) {
    new Thread(() -> {
      try {
        AdbBase64 b = d -> Base64.encodeToString(d, Base64.NO_WRAP);
        File pri = new File(c.getFilesDir(), "adb"), pub = new File(c.getFilesDir(), "adb.pub");
        AdbCrypto k;
        if (pri.exists() && pub.exists()) k = AdbCrypto.loadAdbKeyPair(b, pri, pub);
        else { k = AdbCrypto.generateAdbKeyPair(b); k.saveAdbKeyPair(pri, pub); }
        Socket s = new Socket();
        s.connect(new InetSocketAddress("127.0.0.1", 5555), 3000);
        AdbConnection a = AdbConnection.create(s, k);
        a.connect();
        a.open("shell:input keyevent 223");
        Thread.sleep(1500);
        a.close();
      } catch (Exception e) { android.util.Log.e("TVTime", "adb", e); }
    }).start();
  }
}
