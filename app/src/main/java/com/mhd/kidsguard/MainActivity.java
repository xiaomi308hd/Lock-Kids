package com.mhd.kidsguard;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.net.*;
import java.util.*;
public class MainActivity extends Activity {
  public void onCreate(Bundle b) {
    super.onCreate(b);
    BootReceiver.start(this);
    final SharedPreferences p = getSharedPreferences("s", 0);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER);
    final EditText pin = new EditText(this);
    pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    pin.setHint("PIN bố mẹ (lần đầu để trống)");
    Button ok = new Button(this); ok.setText("Hiện mã QR");
    Button test = new Button(this); test.setText("Thử tắt màn hình");
    final ImageView qr = new ImageView(this);
    final TextView info = new TextView(this); info.setGravity(Gravity.CENTER);
    l.addView(pin, 400, -2); l.addView(ok, 400, -2); l.addView(test, 400, -2); l.addView(qr, 360, 360); l.addView(info);
    Button remove = new Button(this); remove.setText("Cho phép gỡ app");
    l.addView(remove, 2, new LinearLayout.LayoutParams(400, -2));
    info.setText(AdminReceiver.protect(this) ? "Chống gỡ: BẬT" : "Chống gỡ: TẮT");
    remove.setOnClickListener(v -> {
      if (!p.contains("pin") || !p.getString("pin", "").equals(pin.getText().toString())) { info.setText("PIN chưa đúng"); return; }
      AdminReceiver.release(this);
      pin.setText("");
      info.setText("Đã tắt chống gỡ. Vào Cài đặt để gỡ app.");
    });
    setContentView(l);
    ok.setOnClickListener(v -> {
      String s = pin.getText().toString();
      if (p.getBoolean("paired", false) && !s.equals(p.getString("pin", ""))) { info.setText("PIN chưa đúng"); return; }
      pin.setText("");
      String url = "http://" + ip() + ":8080/?t=" + Web.newToken();
      try {
        BitMatrix m = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 360, 360);
        Bitmap img = Bitmap.createBitmap(360, 360, Bitmap.Config.RGB_565);
        for (int x = 0; x < 360; x++) for (int y = 0; y < 360; y++) img.setPixel(x, y, m.get(x, y) ? Color.BLACK : Color.WHITE);
        qr.setImageBitmap(img);
        info.setText("Quét trong 2 phút (cùng Wi-Fi)\nhttp://" + ip() + ":8080\nMáy chủ: " + (MonitorService.webError == null ? "đang chạy" : "LỖI " + MonitorService.webError));
      } catch (Exception e) { info.setText(e.toString()); }
    });
    test.setOnClickListener(v -> {
      if (!p.contains("pin") || p.getString("pin", "").equals(pin.getText().toString())) Adb.sleepTv(this);
      else info.setText("Nhập PIN trước");
    });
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
