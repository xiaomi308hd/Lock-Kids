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
  Web web; View cover, lockView, msgView, warningView; Runnable warningDismiss; Button ask; long offAt; String timedOut = ""; String front = ""; long lastQuery, lastTick;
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
    ((android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE))
      .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "kidsguard").acquire();
    ((AlarmManager) getSystemService(ALARM_SERVICE)).setRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
      SystemClock.elapsedRealtime() + 60000, 60000,
      PendingIntent.getBroadcast(this, 0, new Intent(this, BootReceiver.class), Build.VERSION.SDK_INT >= 23 ? 0x04000000 : 0));
    lastTick = SystemClock.elapsedRealtime();
    lastQuery = System.currentTimeMillis() - 3600000;
    h.post(tick);
  }
  String cls = ""; View guard; long allowUntil;
  java.util.Set<String> appScreens;
  boolean appScreen(String pkg, String name) {
    if (appScreens == null) {
      appScreens = new java.util.HashSet<>();
      for (String action : new String[]{"android.settings.APPLICATION_SETTINGS", "android.settings.MANAGE_APPLICATIONS_SETTINGS",
          "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS"})
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(action), 0)) {
          appScreens.add(r.activityInfo.packageName + "/" + r.activityInfo.name);
          if (r.activityInfo.targetActivity != null) appScreens.add(r.activityInfo.packageName + "/" + r.activityInfo.targetActivity);
        }
    }
    return appScreens.contains(pkg + "/" + name);
  }
  void closeGuard(boolean ok) {
    drop(guard); guard = null; cls = ""; if (!ok) front = "";
    if (ok) allowUntil = SystemClock.elapsedRealtime() + 300000;
    else startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
  void askPin(final String pin, final String title) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER); box.setBackgroundColor(0xFFC65A00);
    final TextView t = new TextView(this);
    t.setText(title); t.setTextSize(26); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
    box.addView(t);
    GridLayout g = new GridLayout(this); g.setColumnCount(3);
    final StringBuilder typed = new StringBuilder();
    for (final String key : new String[]{"1","2","3","4","5","6","7","8","9","Huỷ","0","Xoá"}) {
      Button b = new Button(this); b.setText(key);
      b.setOnClickListener(v -> {
        if (key.equals("Huỷ")) { closeGuard(false); return; }
        if (key.equals("Xoá")) typed.setLength(0); else typed.append(key);
        if (typed.toString().equals(pin)) { closeGuard(true); return; }
        if (typed.length() >= pin.length()) typed.setLength(0);
        t.setText(title + "••••••".substring(0, Math.min(6, typed.length())));
      });
      g.addView(b);
    }
    box.addView(g, new LinearLayout.LayoutParams(-2, -2));
    if (add(box)) { guard = box; g.getChildAt(0).requestFocus(); }
  }
  public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
  public void onDestroy() { h.removeCallbacksAndMessages(null); clearWarning(); if (web != null) web.stop(); }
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
        if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) { front = e.getPackageName(); cls = "" + e.getClassName(); }
      }
      SharedPreferences p = getSharedPreferences("s", 0);
      boolean on = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
      if (web == null || !web.isAlive()) {
        try { web = new Web(MonitorService.this); web.start(); webError = null; } catch (Exception x) { webError = x.toString(); }
      }
      long hideAt = p.getLong("hideAt", 0);
      if (hideAt > 0 && wall > hideAt) {
        p.edit().remove("hideAt").apply();
        if (p.getBoolean("paired", false))
          getPackageManager().setComponentEnabledSetting(new ComponentName(MonitorService.this, "com.mhd.kidsguard.Launcher"), 2, 1);
      }
      if (guard != null) return;
      if (on && cls.contains("Uninstall") && p.contains("pin") && now > allowUntil) { askPin(p.getString("pin", ""), "Nhập PIN bố mẹ để gỡ ứng dụng\n"); return; }
      if (p.getBoolean("relock", false)) { allowUntil = 0; p.edit().remove("relock").apply(); }
      if (on && p.contains("pin") && now > allowUntil && p.getBoolean("lockApps", true) && appScreen(front, cls)) {
        askPin(p.getString("pin", ""), "Nhập PIN bố mẹ để quản lý ứng dụng\n"); return;
      }
      String pkg0 = front.toLowerCase(java.util.Locale.US);
      if (pkg0.contains("settings") || pkg0.contains("securitycenter") || pkg0.contains("appmanager")) {
        if (!cls.isEmpty() && !cls.equals(p.getString("lastSettings", ""))) p.edit().putString("lastSettings", cls).apply();
        boolean apps = cls.toLowerCase(java.util.Locale.US).matches(".*(appsactivity|appmanag|manageapp|installedapp|appinfo|appdetail|applications).*");
        if (on && p.contains("pin") && now > allowUntil
            && (p.getBoolean("lockSettings", false) || (apps && p.getBoolean("lockApps", true)))) {
          askPin(p.getString("pin", ""), "Nhập PIN bố mẹ để vào Cài đặt\n"); return;
        }
      }
      java.util.Set<String> locked = p.getStringSet("locked", new java.util.HashSet<String>());
      remote(p);
      if (cover != null) {
        if (ask != null && "no".equals(p.getString("ask", ""))) ask.setText("Bố mẹ chưa đồng ý lần này. Con nghỉ ngơi nhé! 💛");
        if (offAt > 0 && (!on || !locked.contains(timedOut) || p.getLong("r_" + timedOut, 0) > 0)) unblock();
        else if (offAt > 0 && now >= offAt) { Adb.sleepTv(MonitorService.this); sleepLock(); unblock(); }
        return;
      }
      if (!on) { clearWarning(); return; }
      if (lockView != null) { clearWarning(); return; }
      rollDay(p);
      if (!front.equals(p.getString("front", ""))) p.edit().putString("front", front).apply();
      if (!front.equals(getPackageName()) && front.length() > 0)
        p.edit().putLong("u_" + front, p.getLong("u_" + front, 0) + used).apply();
      String[] rule = activeRule(p);
      if (rule != null && Web.apps(getPackageManager()).containsKey(front)) {
        block(rule[2] + "\nTV mở lại lúc " + p.getString("sb_" + rule[0], rule[4]), false);
        return;
      }
      if (!locked.contains(front)) return;
      long left = p.getLong("r_" + front, 0);
      if (left <= 0) { block("Ứng dụng đang được bố mẹ tạm khoá.\nCon xin phép bố mẹ để mở lại nhé! 💛", false); return; }
      long next = Math.max(0, left - used);
      p.edit().putLong("r_" + front, next).apply();
      for (int m : new int[]{10, 5, 1})
        if (left > m * 60000L && next <= m * 60000L)
          warn(m, p);
      if (next == 0) block("Hết thời gian xem rồi con ơi! 🌙\nMình cho mắt nghỉ ngơi một chút nhé.\nNếu muốn xem tiếp, con có thể xin phép bố mẹ.", true);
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
    {"meal", "Giờ ăn cơm", "Đến giờ ăn rồi con ơi! Mình tạm dừng TV để cả nhà cùng ăn nhé. 🍚", "11:30", "12:30"},
    {"study", "Giờ học bài", "Đến giờ học rồi con! Hoàn thành bài vở trước, rồi mình xem tiếp nhé. 📚", "19:00", "20:30"},
    {"sleep", "Giờ đi ngủ", "Đến giờ đi ngủ rồi! Chúc con ngủ ngon và có những giấc mơ thật đẹp. 🌙", "21:00", "06:00"}};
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
  android.graphics.drawable.GradientDrawable glass(int fill, int stroke) {
    android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
    d.setColor(fill); d.setCornerRadius(38); d.setStroke(2, stroke); return d;
  }
  void styleGlassButton(Button b) {
    b.setAllCaps(false); b.setTextColor(0xFF713000); b.setTextSize(21);
    b.setPadding(24, 12, 24, 12); b.setBackground(glass(0xEFFFFFFF, 0xFFFFFFFF));
    b.setElevation(8);
  }
  LinearLayout screen(String text, int color) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER);
    box.setPadding(48, 36, 48, 36); box.setBackgroundResource(R.drawable.tv_message_bg);
    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL); panel.setGravity(Gravity.CENTER);
    panel.setPadding(44, 34, 44, 34); panel.setBackground(glass(0xBFFFFFFF, 0xF2FFFFFF));
    panel.setElevation(18);
    TextView t = new TextView(this);
    t.setText(text); t.setTextSize(34); t.setGravity(Gravity.CENTER);
    t.setTextColor(0xFF713000); t.setTypeface(null, android.graphics.Typeface.BOLD);
    t.setShadowLayer(2, 0, 1, 0x55FFFFFF); t.setPadding(24, 22, 24, 22);
    panel.addView(t, new LinearLayout.LayoutParams(-1, -2));
    box.addView(panel, new LinearLayout.LayoutParams(-1, -2));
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
      View v = screen("🔒 Bố mẹ đang bật chế độ nghỉ TV\nCon thư giãn một chút nhé! 💛", 0xFF1A237E);
      if (add(v)) {
        lockView = v;
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      }
    } else if (!lock && lockView != null) { drop(lockView); lockView = null; }
    String msg = p.getString("msg", "");
    String imagePath = p.getString("msgImage", "");
    if ((msg.length() > 0 || imagePath.length() > 0) && msgView == null) {
      android.widget.FrameLayout box = new android.widget.FrameLayout(this);
      android.widget.ImageView bg = new android.widget.ImageView(this);
      bg.setImageResource(R.drawable.tv_message_bg); bg.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
      box.addView(bg, new android.widget.FrameLayout.LayoutParams(-1, -1));
      View shade = new View(this); shade.setBackgroundColor(0x553A1800);
      box.addView(shade, new android.widget.FrameLayout.LayoutParams(-1, -1));
      LinearLayout content = new LinearLayout(this);
      content.setOrientation(LinearLayout.VERTICAL); content.setGravity(Gravity.CENTER);
      content.setPadding(56, 32, 56, 32);
      content.setBackground(glass(0xBFFFFFFF, 0xF2FFFFFF)); content.setElevation(20);
      TextView title = new TextView(this); title.setText("💌 BỐ MẸ CÓ ĐIỀU MUỐN NHẮN CON");
      title.setTextColor(0xFFB94C00); title.setTextSize(27); title.setGravity(Gravity.CENTER);
      title.setTypeface(null, android.graphics.Typeface.BOLD);
      content.addView(title, new LinearLayout.LayoutParams(-1, -2));
      if (msg.length() > 0) {
        TextView body = new TextView(this); body.setText(msg); body.setTextColor(0xFF713000);
        body.setTextSize(38); body.setTypeface(null, android.graphics.Typeface.BOLD);
        body.setGravity(Gravity.CENTER); body.setPadding(20, 24, 20, 24);
        content.addView(body, new LinearLayout.LayoutParams(-1, -2));
      }
      if (imagePath.length() > 0) {
        android.graphics.Bitmap bitmap = decodeMessageBitmap(imagePath);
        if (bitmap != null) {
          ImageView photo = new ImageView(this); photo.setImageBitmap(bitmap);
          photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
          LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, 0, 1f);
          ip.setMargins(12, 12, 12, 12); content.addView(photo, ip);
        }
      }
      Button ok = new Button(this); ok.setText("Con đã đọc rồi 💛"); styleGlassButton(ok);
      ok.setOnClickListener(x -> p.edit().remove("msg").remove("msgImage").putString("msgRead",
        "Con đã đọc lúc " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date())).apply());
      content.addView(ok, new LinearLayout.LayoutParams(-2, -2));
      box.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -1));
      if (add(box)) { msgView = box; ok.requestFocus(); }
    } else if (msg.length() == 0 && imagePath.length() == 0 && msgView != null) { drop(msgView); msgView = null; }
  }
  android.graphics.Bitmap decodeMessageBitmap(String path) {
    android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
    bounds.inJustDecodeBounds = true;
    android.graphics.BitmapFactory.decodeFile(path, bounds);
    int sample = 1;
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 900) sample *= 2;
    android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
    options.inSampleSize = sample;
    return android.graphics.BitmapFactory.decodeFile(path, options);
  }
  int overlayType() {
    return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
  }
  void clearWarning() {
    if (warningDismiss != null) h.removeCallbacks(warningDismiss);
    warningDismiss = null;
    if (warningView != null) {
      try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(warningView); }
      catch (Exception ignored) {}
      warningView = null;
    }
  }
  void warn(int m, SharedPreferences p) {
    clearWarning();
    final WindowManager w = (WindowManager) getSystemService(WINDOW_SERVICE);
    android.widget.FrameLayout notice = new android.widget.FrameLayout(this);
    ImageView bg = new ImageView(this); bg.setImageResource(R.drawable.tv_message_bg);
    bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
    notice.addView(bg, new android.widget.FrameLayout.LayoutParams(-1, -1));
    View shade = new View(this); shade.setBackgroundColor(0x443A1800);
    notice.addView(shade, new android.widget.FrameLayout.LayoutParams(-1, -1));
    LinearLayout glassCard = new LinearLayout(this);
    glassCard.setOrientation(LinearLayout.VERTICAL); glassCard.setGravity(Gravity.CENTER);
    glassCard.setPadding(28, 20, 28, 20); glassCard.setBackground(glass(0xDFFFFFFF, 0xFFFFFFFF));
    TextView title = new TextView(this);
    title.setText("⏳ SẮP HẾT GIỜ XEM TV"); title.setTextSize(21);
    title.setTypeface(null, android.graphics.Typeface.BOLD); title.setTextColor(0xFFB94C00);
    title.setGravity(Gravity.CENTER);
    TextView t = new TextView(this);
    t.setText("Con còn " + m + " phút nữa nhé!\nMình chuẩn bị nghỉ mắt thôi nào. 💛\n" + watched(p));
    t.setTextSize(19); t.setGravity(Gravity.CENTER); t.setPadding(12, 10, 12, 4);
    t.setTextColor(0xFF713000);
    glassCard.addView(title, new LinearLayout.LayoutParams(-1, -2));
    glassCard.addView(t, new LinearLayout.LayoutParams(-1, -2));
    android.widget.FrameLayout.LayoutParams cp = new android.widget.FrameLayout.LayoutParams(-1, -2);
    cp.setMargins(12, 12, 12, 12); notice.addView(glassCard, cp);
    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, overlayType(),
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
    lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; lp.y = 34;
    try {
      w.addView(notice, lp); warningView = notice;
      warningDismiss = this::clearWarning;
      h.postDelayed(warningDismiss, 6000L);
    } catch (Exception x) { android.util.Log.e("TVTime", "warn", x); }
  }
  void block(String msg, boolean timeUp) {
    clearWarning();
    SharedPreferences p = getSharedPreferences("s", 0);
    LinearLayout box = screen(msg + "\n\n" + watched(p), 0xFFC62828);
    ask = null;
    if (timeUp) {
      LinearLayout actionsPanel = new LinearLayout(this);
      actionsPanel.setOrientation(LinearLayout.VERTICAL); actionsPanel.setGravity(Gravity.CENTER);
      actionsPanel.setPadding(24, 20, 24, 20); actionsPanel.setBackground(glass(0xBFFFFFFF, 0xF2FFFFFF));
      actionsPanel.setElevation(14);
      TextView hint = new TextView(this); hint.setText("Con muốn xem tiếp? Hãy gửi lời xin phép bố mẹ nhé 💛");
      hint.setTextSize(20); hint.setTextColor(0xFF713000); hint.setGravity(Gravity.CENTER);
      actionsPanel.addView(hint, new LinearLayout.LayoutParams(-1, -2));
      LinearLayout choices = new LinearLayout(this); choices.setGravity(Gravity.CENTER); choices.setOrientation(LinearLayout.HORIZONTAL);
      final String pkg = front;
      for (int minutes : new int[]{10, 20, 30}) {
        Button btn = new Button(this); btn.setText("Xin " + minutes + " phút"); styleGlassButton(btn); btn.setTextSize(18);
        btn.setOnClickListener(v -> { ask = btn; askParents(pkg, minutes, btn); });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, -2, 1f);
        bp.setMargins(8, 12, 8, 12); choices.addView(btn, bp);
        if (ask == null) ask = btn;
      }
      actionsPanel.addView(choices, new LinearLayout.LayoutParams(-1, -2));
      LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
      ap.setMargins(0, 20, 0, 0); box.addView(actionsPanel, ap);
    } else if (activeRule(p) == null) {
      ask = new Button(this); ask.setText("Nhờ bố mẹ mở giúp con"); styleGlassButton(ask);
      final String pkg = front;
      ask.setOnClickListener(v -> askParents(pkg, 10, ask));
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
  void askParents(final String pkg, final int minutes, final Button btn) {
    final SharedPreferences p = getSharedPreferences("s", 0);
    btn.setEnabled(false); btn.setText("Đang gửi yêu cầu...");
    p.edit().putString("ask", pkg).putInt("askMinutes", minutes).apply();
    if (offAt > 0) offAt = Math.max(offAt, SystemClock.elapsedRealtime() + minutes * 60000L);
    String name = pkg;
    if (Web.apps(getPackageManager()).containsKey(pkg)) name = Web.apps(getPackageManager()).get(pkg);
    final String text = "Bé xin xem thêm " + minutes + " phút: " + name;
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
      h.post(() -> btn.setText(sent ? "Đã gửi, con chờ bố mẹ nhé" : "Chưa gửi được, con gọi bố mẹ nhé"));
    }).start();
  }
}
