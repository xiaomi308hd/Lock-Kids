package com.mhd.kidsguard;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.*;
import android.view.Gravity;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.net.*;
import java.util.*;
public class MainActivity extends Activity {
  final Handler h = new Handler();
  ImageView qr; TextView info; Button fresh;
  boolean allowed() {
    SharedPreferences p = getSharedPreferences("s", 0);
    return !p.getBoolean("paired", false) || System.currentTimeMillis() < p.getLong("grantUntil", 0);
  }
  public void onCreate(Bundle b) {
    super.onCreate(b);
    BootReceiver.start(this);
    AdminReceiver.protect(this);
    if (!Adb.granted(this)) Adb.grant(this);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setBackgroundColor(0xFFE8710A);
    qr = new ImageView(this); info = new TextView(this); fresh = new Button(this);
    info.setGravity(Gravity.CENTER); info.setTextColor(Color.WHITE); info.setTextSize(16);
    fresh.setText("Làm mới mã"); fresh.setOnClickListener(v -> show());
    l.addView(qr, 360, 360); l.addView(info); l.addView(fresh, 360, -2);
    setContentView(l);
  }
  public void onResume() { super.onResume(); show(); h.postDelayed(watch, 2000); }
  public void onPause() { super.onPause(); h.removeCallbacks(watch); }
  final Runnable watch = new Runnable() {
    boolean was;
    public void run() {
      if (was && !allowed()) { finish(); return; }
      was = allowed();
      h.postDelayed(this, 2000);
    }
  };
  void show() {
    if (!allowed()) {
      qr.setImageDrawable(null); fresh.setEnabled(false);
      info.setText("Đã kết nối. Muốn thêm người quản lý,\nhãy bấm \"Cấp quyền quản lý\" trên điện thoại.");
      return;
    }
    fresh.setEnabled(true); fresh.requestFocus();
    String url = "http://" + ip() + ":8080/?t=" + Web.newToken();
    try {
      BitMatrix m = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 360, 360);
      Bitmap img = Bitmap.createBitmap(360, 360, Bitmap.Config.RGB_565);
      for (int x = 0; x < 360; x++) for (int y = 0; y < 360; y++) img.setPixel(x, y, m.get(x, y) ? Color.BLACK : Color.WHITE);
      qr.setImageBitmap(img);
      info.setText("Quét trong 2 phút (cùng Wi-Fi)" + (MonitorService.webError == null ? "" : "\nMáy chủ: " + MonitorService.webError));
    } catch (Exception e) { info.setText(e.toString()); }
  }
  static String ip() {
    String best = "0.0.0.0"; int score = 0;
    try {
      for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        String name = n.getName();
        int sc = name.startsWith("wlan") ? 3 : name.startsWith("eth") ? 2 : 1;
        for (InetAddress a : Collections.list(n.getInetAddresses()))
          if (n.isUp() && !a.isLoopbackAddress() && a instanceof Inet4Address && sc > score) { best = a.getHostAddress(); score = sc; }
      }
    } catch (Exception e) {}
    return best;
  }
}
