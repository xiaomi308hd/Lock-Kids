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
  Web web; View cover, lockView, msgView; Button ask; long offAt; String timedOut = ""; String front = ""; long lastQuery, lastTick;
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
      SharedPreferences p = getSharedPreferences("s", 0);
      boolean on = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
      java.util.Set<String> locked = p.getStringSet("locked", new java.util.HashSet<String>());
      remote(p);
      if (cover != null) {
        if (ask != null && "no".equals(p.getString("ask", ""))) ask.setText("Bố mẹ chưa đồng ý, con nghỉ nhé!");
        if (offAt > 0 && (!on || !locked.contains(timedOut) || p.getLong("r_" + timedOut, 0) > 0)) unblock();
        else if (offAt > 0 && now >= offAt) { Adb.sleepTv(MonitorService.this); sleepLock(); unblock(); }
        return;
      }
      if (!on || lockView != null) return;
      rollDay(p);
      if (!front.equals(p.getString("front", ""))) p.edit().putString("front", front).apply();
      int limit = p.getInt("limit", 0);
      if (limit > 0 && Web.apps(getPackageManager()).containsKey(front) && total(p) >= limit * 60000L) {
        block("Hôm nay con xem đủ giờ rồi!", false);
        return;
      }
      if (!front.equals(getPackageName()) && front.length() > 0)
        p.edit().putLong("u_" + front, p.getLong("u_" + front, 0) + used).apply();
      String[] rule = activeRule(p);
      if (rule != null && Web.apps(getPackageManager()).containsKey(front)) {
        block(rule[2] + "\nTV mở lại lúc " + p.getString("sb_" + rule[0], rule[4]), false);
        return;
      }
      if (!locked.contains(front)) return;
      long left = p.getLong("r_" + front, 0);
      if (left <= 0) { block("Ứng dụng đang khoá.\nCon nhờ bố mẹ mở nhé!", false); return; }
      long next = Math.max(0, left - used);
      p.edit().putLong("r_" + front, next).apply();
      for (int m : new int[]{10, 5, 1})
        if (left > m * 60000L && next <= m * 60000L)
          warn(m, p);
      if (next == 0) block("Hết giờ rồi!\nCho mắt nghỉ ngơi nhé con 🌙\nTV sẽ tắt sau 10 phút", true);
    }
  };
  static void rollDay(SharedPreferences p) {
    String d = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date());
    if (d.equals(p.getString("day", ""))) return;
    SharedPreferences.Editor e = p.edit().putString("day", d);
    for (String k : p.getAll().keySet()) if (k.startsWith("u_")) e.remove(k);
    e.apply();
  }
  void sleepLock() {
    if (AdminReceiver.dpm(this).isAdminActive(AdminReceiver.name(this))) AdminReceiver.dpm(this).lockNow();
  }
  void unblock() {
    ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(cover);
    cover = null; offAt = 0; ask = null;
  }
  static final String[][] RULES = {
    {"meal", "Giờ cơm", "Đến giờ ăn cơm rồi con 🍚", "11:30", "12:30"},
    {"study", "Giờ học", "Đến giờ học bài rồi con 📚", "19:00", "20:30"},
    {"sleep", "Giờ ngủ", "Đến giờ đi ngủ rồi con 😴", "21:00", "06:00"}};
  static String[] activeRule(SharedPreferences p) {
    String now = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
    for (String[] r : RULES) {
      if (!p.getBoolean("so_" + r[0], false)) continue;
      String a = p.getString("sa_" + r[0], r[3]), b = p.getString("sb_" + r[0], r[4]);
      boolean after = now.compareTo(a) >= 0, before = now.compareTo(b) < 0;
      if (a.compareTo(b) < 0 ? after && before : after || before) return r;
    }
    return null;
  }
  long total(SharedPreferences p) {
    long t = 0;
    for (String k : Web.apps(getPackageManager()).keySet()) t += p.getLong("u_" + k, 0);
    return t;
  }
  String watched(SharedPreferences p) {
    long t = total(p);
    return "Hôm nay đã xem: " + t / 3600000 + " giờ " + t / 60000 % 60 + " phút";
  }
  LinearLayout screen(String text, int color) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER); box.setBackgroundColor(color);
    TextView t = new TextView(this);
    t.setText(text); t.setTextSize(34); t.setGravity(Gravity.CENTER); t.setTextColor(Color.WHITE); t.setPadding(48, 24, 48, 24);
    box.addView(t);
    return box;
  }
  boolean add(View v) {
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, new WindowManager.LayoutParams(-1, -1, overlayType(), 0, PixelFormat.TRANSLUCENT)); return true; }
    catch (Exception x) { android.util.Log.e("TVTime", "overlay", x); return false; }
  }
  void drop(View v) { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(v); }
  void remote(final SharedPreferences p) {
    boolean lock = p.getBoolean("lockNow", false);
    if (lock && lockView == null) {
      View v = screen("🔒 Bố mẹ đã khoá tivi\nCon nghỉ một chút nhé!", 0xFF1A237E);
      if (add(v)) {
        lockView = v;
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      }
    } else if (!lock && lockView != null) { drop(lockView); lockView = null; }
    String msg = p.getString("msg", "");
    if (msg.length() > 0 && msgView == null) {
      LinearLayout box = screen("Lời nhắn từ bố mẹ\n\n" + msg, 0xEE4A2A88);
      Button ok = new Button(this); ok.setText("Con đọc rồi"); ok.setTextSize(24);
      ok.setOnClickListener(x -> p.edit().remove("msg").putString("msgRead",
        "Con đã đọc lúc " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date())).apply());
      box.addView(ok, new LinearLayout.LayoutParams(-2, -2));
      if (add(box)) { msgView = box; ok.requestFocus(); }
    } else if (msg.length() == 0 && msgView != null) { drop(msgView); msgView = null; }
  }
  int overlayType() {
    return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
  }
  void warn(int m, SharedPreferences p) {
    final WindowManager w = (WindowManager) getSystemService(WINDOW_SERVICE);
    final TextView t = new TextView(this);
    t.setText("Còn " + m + " phút nữa nhé!\n" + watched(p));
    t.setTextSize(22); t.setGravity(Gravity.CENTER); t.setPadding(48, 24, 48, 24);
    t.setTextColor(m == 5 ? Color.BLACK : Color.WHITE);
    t.setBackgroundColor(m == 10 ? 0xFF2E7D32 : m == 5 ? 0xFFFFD600 : 0xFFEF6C00);
    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, overlayType(),
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
    lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; lp.y = 40;
    try { w.addView(t, lp); h.postDelayed(() -> w.removeView(t), 8000); }
    catch (Exception x) { android.util.Log.e("TVTime", "warn", x); }
  }
  void block(String msg, boolean timeUp) {
    SharedPreferences p = getSharedPreferences("s", 0);
    TextView t = new TextView(this);
    t.setText(msg + "\n\n" + watched(p));
    t.setTextSize(32); t.setGravity(Gravity.CENTER); t.setTextColor(Color.WHITE);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER); box.setBackgroundColor(0xFFC62828);
    box.addView(t);
    ask = null;
    if (activeRule(p) == null) {
      p.edit().remove("ask").apply();
      ask = new Button(this); ask.setText("Xin bố mẹ cho xem thêm"); ask.setTextSize(24);
      final String pkg = front;
      ask.setOnClickListener(v -> askParents(pkg));
      box.addView(ask, new LinearLayout.LayoutParams(-2, -2));
    }
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(box, new WindowManager.LayoutParams(-1, -1, overlayType(), 0, PixelFormat.OPAQUE)); }
    catch (Exception x) { android.util.Log.e("TVTime", "overlay", x); return; }
    cover = box;
    if (ask != null) ask.requestFocus();
    timedOut = front;
    if (Web.apps(getPackageManager()).containsKey(front)) {
      String line = new java.text.SimpleDateFormat("HH:mm dd/MM", java.util.Locale.US).format(new java.util.Date())
        + " · " + Web.apps(getPackageManager()).get(front);
      String[] old = (line + "\n" + p.getString("log", "")).split("\n");
      p.edit().putString("log", android.text.TextUtils.join("\n", java.util.Arrays.copyOf(old, Math.min(10, old.length)))).apply();
    }
    offAt = timeUp ? SystemClock.elapsedRealtime() + 600000 : 0;
    startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    front = "";
    if (!timeUp) h.postDelayed(this::unblock, 15000);
  }
  static String topic(SharedPreferences p) {
    String t = p.getString("topic", null);
    if (t == null) {
      t = "kidsguard-" + java.util.UUID.randomUUID().toString().replace("-", "");
      p.edit().putString("topic", t).apply();
    }
    return t;
  }
  void askParents(final String pkg) {
    final SharedPreferences p = getSharedPreferences("s", 0);
    final Button b = ask;
    b.setEnabled(false); b.setText("Đang gửi...");
    p.edit().putString("ask", pkg).apply();
    if (offAt > 0) offAt = Math.max(offAt, SystemClock.elapsedRealtime() + 180000);
    String name = pkg;
    if (Web.apps(getPackageManager()).containsKey(pkg)) name = Web.apps(getPackageManager()).get(pkg);
    final String text = "Bé xin xem thêm: " + name;
    new Thread(() -> {
      boolean ok = false;
      try {
        String body = new org.json.JSONObject().put("topic", topic(p)).put("title", "Khoá Trẻ Em").put("message", text)
          .put("priority", 4).put("click", "http://" + MainActivity.ip() + ":8080/").toString();
        java.net.HttpURLConnection c = (java.net.HttpURLConnection)
          new java.net.URL(Build.VERSION.SDK_INT >= 25 ? "https://ntfy.sh/" : "http://ntfy.sh/").openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setDoOutput(true);
        try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
        ok = c.getResponseCode() == 200;
      } catch (Exception e) { android.util.Log.e("TVTime", "ntfy", e); }
      final boolean sent = ok;
      h.post(() -> b.setText(sent ? "Đã gửi, con chờ bố mẹ nhé" : "Chưa gửi được, con gọi bố mẹ nhé"));
    }).start();
  }
}
