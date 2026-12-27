package com.mhd.kidsguard;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
public class MonitorService extends Service {
  static String webError = "dịch vụ chưa chạy";
  final Handler h = new Handler();
  Web web; View cover; String front = ""; long lastQuery, lastTick;
  public IBinder onBind(Intent i) { return null; }
  public void onCreate() {
    super.onCreate();
    Notification.Builder n = new Notification.Builder(this);
    if (Build.VERSION.SDK_INT >= 26) {
      getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("m", "Khoá Trẻ Em", NotificationManager.IMPORTANCE_LOW));
      n.setChannelId("m");
    }
    startForeground(1, n.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Khoá Trẻ Em đang chạy").build());
    try { web = new Web(this); web.start(); webError = null; } catch (Exception e) { webError = e.toString(); android.util.Log.e("TVTime", "web", e); }
    lastTick = SystemClock.elapsedRealtime();
    lastQuery = System.currentTimeMillis() - 3600000;
    h.post(tick);
  }
  public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
  public void onDestroy() { h.removeCallbacksAndMessages(null); if (web != null) web.stop(); }
  final Runnable tick = new Runnable() {
    public void run() {
      h.postDelayed(this, 1000);
      long now = SystemClock.elapsedRealtime(), used = now - lastTick, wall = System.currentTimeMillis();
      lastTick = now;
      UsageEvents ev = ((UsageStatsManager) getSystemService("usagestats")).queryEvents(lastQuery, wall);
      lastQuery = wall - 2000;
      UsageEvents.Event e = new UsageEvents.Event();
      while (ev != null && ev.hasNextEvent()) {
        ev.getNextEvent(e);
        if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = e.getPackageName();
      }
      if (cover != null || !((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()) return;
      SharedPreferences p = getSharedPreferences("s", 0);
      if (!p.getStringSet("locked", new java.util.HashSet<String>()).contains(front)) return;
      long left = p.getLong("r_" + front, 0);
      if (left <= 0) { block(false); return; }
      long next = Math.max(0, left - used);
      p.edit().putLong("r_" + front, next).apply();
      for (int m : new int[]{10, 5, 1})
        if (left > m * 60000L && next <= m * 60000L)
          Toast.makeText(MonitorService.this, "Còn " + m + " phút nữa nhé!", Toast.LENGTH_LONG).show();
      if (next == 0) block(true);
    }
  };
  void block(final boolean turnOff) {
    final WindowManager w = (WindowManager) getSystemService(WINDOW_SERVICE);
    TextView t = new TextView(this);
    t.setText(turnOff ? "Hết giờ rồi!\nCho mắt nghỉ ngơi nhé con 🌙" : "Ứng dụng đang khoá.\nCon nhờ bố mẹ mở nhé!");
    t.setTextSize(36); t.setGravity(Gravity.CENTER); t.setTextColor(Color.WHITE); t.setBackgroundColor(0xFF0D47A1);
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
    try { w.addView(t, new WindowManager.LayoutParams(-1, -1, type, 0, PixelFormat.OPAQUE)); }
    catch (Exception x) { android.util.Log.e("TVTime", "overlay", x); return; }
    cover = t;
    h.postDelayed(() -> {
      startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      front = "";
      if (turnOff) {
        if (AdminReceiver.dpm(this).isAdminActive(AdminReceiver.name(this))) AdminReceiver.dpm(this).lockNow();
        Adb.sleepTv(this);
      }
      h.postDelayed(() -> { w.removeView(cover); cover = null; }, 2000);
    }, turnOff ? 15000 : 4000);
  }
}
