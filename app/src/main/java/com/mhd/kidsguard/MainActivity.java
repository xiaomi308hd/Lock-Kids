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
  android.widget.EditText pinBox; ImageView qr; TextView info; Button fresh;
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
    l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER);
    l.setPadding(32, 28, 32, 28); l.setBackgroundResource(R.drawable.tv_message_bg);
    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL); panel.setGravity(Gravity.CENTER);
    panel.setPadding(36, 28, 36, 28);
    android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
    card.setColor(0xF8FFFFFF); card.setCornerRadius(32); card.setStroke(2, 0xFFFFD27A);
    panel.setBackground(card);
    TextView title = new TextView(this); title.setText("KHOÁ TRẺ EM");
    title.setTextColor(0xFFB94C00); title.setTextSize(28); title.setGravity(Gravity.CENTER);
    title.setTypeface(null, android.graphics.Typeface.BOLD);
    qr = new ImageView(this); info = new TextView(this); fresh = new Button(this);
    info.setGravity(Gravity.CENTER); info.setTextColor(0xFF713000); info.setTextSize(16);
    info.setPadding(12, 12, 12, 12);
    fresh.setText("Làm mới mã"); fresh.setTextColor(0xFF713000);
    fresh.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFD27A));
    fresh.setOnClickListener(v -> show());
    panel.addView(title, new LinearLayout.LayoutParams(-1, -2));
    panel.addView(qr, 360, 360); panel.addView(info);
    panel.addView(fresh, 360, -2);
    pinBox = new android.widget.EditText(this); pinBox.setHint("Nhập PIN rồi bấm OK để hiện mã QR");
    pinBox.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    pinBox.setOnEditorActionListener((v, id, ev) -> {
      SharedPreferences p = getSharedPreferences("s", 0);
      if (pinBox.getText().toString().equals(p.getString("pin", ""))) {
        p.edit().putLong("grantUntil", System.currentTimeMillis() + 120000).apply();
        pinBox.setText(""); show();
      }
      return true;
    });
    panel.addView(pinBox, 360, -2);
    l.addView(panel, new LinearLayout.LayoutParams(-2, -2));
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
    pinBox.setVisibility(allowed() ? 8 : 0);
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
