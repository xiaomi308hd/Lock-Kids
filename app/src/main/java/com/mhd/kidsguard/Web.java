package com.mhd.kidsguard;
import android.content.*;
import android.content.pm.*;
import fi.iki.elonen.NanoHTTPD;
import java.util.*;
import java.io.*;
public class Web extends NanoHTTPD {
  static String token; static long expires;
  final Context c;
  Web(Context c) { super(8080); this.c = c; }
  static synchronized String newToken() {
    expires = System.currentTimeMillis() + 120000;
    return token = UUID.randomUUID().toString();
  }
  static int fails; static long blockedUntil;
  public synchronized Response serve(IHTTPSession q) {
    SharedPreferences p = c.getSharedPreferences("s", 0);
    String t = q.getParms().get("t");
    Set<String> ids = new HashSet<>(p.getStringSet("sessions", new HashSet<String>()));
    if (p.contains("session")) ids.add(p.getString("session", ""));
    if (t != null && t.equals(token) && System.currentTimeMillis() < expires) {
      ids.add(t);
      SharedPreferences.Editor e = p.edit().putStringSet("sessions", ids).putString("pending", t).remove("session");
      if (!p.contains("pin")) e.putString("pin", String.valueOf(100000 + new java.security.SecureRandom().nextInt(900000)));
      e.apply();
      return signIn(t);
    }
    String id = q.getCookies().read("s");
    String key = q.getParms().get("k");
    if (key != null && ids.contains(key)) id = key;
    if (id == null || !ids.contains(id)) {
      String note = "Nhập PIN bố mẹ để vào trang quản lý, hoặc quét mã QR trên TV.";
      if (q.getMethod() == Method.POST && p.contains("pin")) {
        try { q.parseBody(new HashMap<String, String>()); } catch (Exception e) { return page("Lỗi tải dữ liệu"); }
        if (System.currentTimeMillis() < blockedUntil) note = "Sai quá nhiều lần. Đợi 5 phút rồi thử lại.";
        else if (p.getString("pin", "").equals(q.getParms().get("pin"))) {
          fails = 0;
          String fresh = UUID.randomUUID().toString();
          ids.add(fresh);
          p.edit().putStringSet("sessions", ids).apply();
          return signIn(fresh);
        } else {
          note = "PIN chưa đúng.";
          if (++fails >= 5) { fails = 0; blockedUntil = System.currentTimeMillis() + 300000; }
        }
      }
      return page("<form method=post action=/ class=c>" + note + "<input name=pin type=password inputmode=numeric placeholder='PIN bố mẹ'><button class=w>Đăng nhập</button></form>");
    }
    Object pend = p.getAll().get("pending");
    if (id.equals(pend)) {
      p.edit().remove("pending").putBoolean("paired", true).putLong("grantUntil", 0).apply();
      setHidden(true);
    }
    if (key == null && q.getMethod() == Method.GET) return signIn(id);
    MonitorService.rollDay(p);
    Set<String> locked = new HashSet<>(p.getStringSet("locked", new HashSet<String>()));
    String msg = "";
    if (q.getMethod() == Method.POST) {
      Map<String, String> uploaded = new HashMap<>();
      try { q.parseBody(uploaded); } catch (Exception e) { return page("Lỗi tải dữ liệu"); }
      String act = "" + q.getParms().get("a"), k = q.getParms().get("p");
      if (act.equals("grant")) Adb.grant(c);
      else if (act.equals("share")) {
        p.edit().putLong("grantUntil", System.currentTimeMillis() + 120000).apply();
        setHidden(false);
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Adb.run(c, "input keyevent 224; am start -n com.mhd.kidsguard/.MainActivity");
      } else if (act.equals("release")) {
        if (p.getString("pin", "").equals(q.getParms().get("pin"))) { AdminReceiver.release(c); setHidden(false); }
        else return page("<div class=c>PIN chưa đúng. <a href=/>Quay lại</a></div>");
      } else if (act.equals("yes10") || act.equals("yes20") || act.equals("yes30")) {
        String w = p.getString("ask", "");
        int minutes = Integer.parseInt(act.substring(3));
        locked.add(w);
        p.edit().putStringSet("locked", locked).putLong("r_" + w, minutes * 60000L)
          .remove("ask").remove("askMinutes").apply();
      } else if (act.equals("no")) {
        p.edit().putString("ask", "no").apply();
      } else if (act.equals("tvlock")) {
        p.edit().putBoolean("lockNow", !p.getBoolean("lockNow", false)).apply();
      } else if (act.equals("msg")) {
        String text = q.getParms().get("quick");
        if (text == null) text = q.getParms().get("text");
        if ((text != null && text.trim().length() > 0) || uploaded.get("image") != null) {
          if (text == null) text = "";
          SharedPreferences.Editor edit = p.edit().putString("msg", text.substring(0, Math.min(200, text.length())))
            .putString("msgRead", "Con chưa đọc");
          String tempImage = uploaded.get("image");
          if (tempImage != null) {
            File source = new File(tempImage);
            if (source.isFile() && source.length() <= 8L * 1024L * 1024L) {
              File target = new File(c.getFilesDir(), "tv_message_image");
              try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
                edit.putString("msgImage", target.getAbsolutePath());
              } catch (Exception ex) { android.util.Log.e("TVTime", "message image", ex); }
            } else {
              edit.remove("msgImage");
              new File(c.getFilesDir(), "tv_message_image").delete();
            }
          } else {
            edit.remove("msgImage");
            new File(c.getFilesDir(), "tv_message_image").delete();
          }
          edit.apply();
        }
      } else if (act.equals("clearlog")) {
        p.edit().remove("log").apply();
      } else if (act.equals("sched")) {
        String r = "" + q.getParms().get("r"), from = "" + q.getParms().get("from"), to = "" + q.getParms().get("to");
        if (from.matches("\\d\\d:\\d\\d") && to.matches("\\d\\d:\\d\\d"))
          p.edit().putBoolean("so_" + r, q.getParms().get("on") != null).putString("sa_" + r, from).putString("sb_" + r, to).apply();
      } else if (act.equals("lockapps")) {
        p.edit().putBoolean("lockApps", !p.getBoolean("lockApps", true)).putBoolean("relock", true).apply();
      } else if (act.equals("locksettings")) {
        p.edit().putBoolean("lockSettings", !p.getBoolean("lockSettings", false)).apply();
      } else if (k != null) {
        long left = p.getLong("r_" + k, 0);
        if (act.equals("lock")) { if (!locked.remove(k)) locked.add(k); }
        else if (act.equals("save")) {
          try { left = Math.max(0, Math.min(600, Integer.parseInt(q.getParms().get("m").trim()))) * 60000L; locked.add(k); } catch (Exception e) {}
        }
        p.edit().putStringSet("locked", locked).putLong("r_" + k, left).apply();
      }
      return signIn(id);
    }
    PackageManager pm = c.getPackageManager();
    StringBuilder list = new StringBuilder();
    long total = 0;
    for (Map.Entry<String, String> a : apps(pm).entrySet()) {
      String k = a.getKey();
      long used = p.getLong("u_" + k, 0), left = (p.getLong("r_" + k, 0) + 59999) / 60000;
      total += used;
      boolean on = locked.contains(k);
      list.append("<form method=post class=c><input type=hidden name=p value='").append(k)
        .append("'><button name=a value=save style=display:none></button><div class=row><div class=g><b>").append(android.text.TextUtils.htmlEncode(a.getValue()))
        .append("</b><small>Đã xem hôm nay: ").append(used / 60000).append(" phút</small></div><button class='k")
        .append(on ? " on" : "").append("' name=a value=lock aria-label='Khoá hoặc mở khoá'>").append(on ? "🔒" : "🔓")
        .append("</button></div><small>").append(on ? "Còn " + left + " phút" : "Không giới hạn")
        .append("</small><div class=row><input type=number name=m min=0 max=600 inputmode=numeric style='flex:1;min-width:0' value=").append(left)
        .append("> phút <button name=a value=save>Lưu</button></div></form>");
    }
    String head = "<h2>Khoá Trẻ Em</h2><div class='c mid'>Tổng thời gian xem hôm nay<div class=big>" + total / 3600000 + " giờ " + total / 60000 % 60 + " phút</div>PIN bố mẹ: <b>" + p.getString("pin", "") + "</b></div>";
    if (!Adb.granted(c)) head += "<form method=post class=c>App đang thiếu quyền nên chưa khoá được. Bấm cấp quyền, rồi chấp nhận hộp thoại trên TV.<button class=w name=a value=grant>Cấp quyền còn thiếu</button></form>";
    StringBuilder sch = new StringBuilder("<h2>Hẹn giờ khoá tự động</h2>");
    for (String[] r : MonitorService.RULES)
      sch.append("<form method=post class=c><input type=hidden name=r value=").append(r[0])
        .append("><label class=row><b class=g>").append(r[1]).append("</b><input type=checkbox name=on ")
        .append(p.getBoolean("so_" + r[0], false) ? "checked" : "").append("> Bật</label><div class=row>Khoá <input type=time required name=from value=")
        .append(p.getString("sa_" + r[0], r[3])).append("> Mở <input type=time required name=to value=")
        .append(p.getString("sb_" + r[0], r[4])).append("></div><small>").append(r[2]).append("</small><button class=w name=a value=sched>Lưu</button></form>");
    String top = "", w = p.getString("ask", ""), tp = MonitorService.topic(p);
    if (w.length() > 0 && !w.equals("no")) {
      int requested = p.getInt("askMinutes", 10);
      top = "<form method=post class=c><b>Bé xin xem thêm " + requested + " phút: "
        + android.text.TextUtils.htmlEncode(apps(pm).containsKey(w) ? apps(pm).get(w) : w)
        + "</b><button class=w name=a value=yes10>Đồng ý 10 phút</button>"
        + "<button class=w name=a value=yes20>Đồng ý 20 phút</button>"
        + "<button class=w name=a value=yes30>Đồng ý 30 phút</button>"
        + "<button class=w name=a value=no>Chưa được</button></form>";
    }
    sch.append("<div class=c><b>Nhận thông báo</b><br>Cài app ntfy rồi đăng ký chủ đề:<br><small style='word-break:break-all;user-select:all'>")
      .append(tp).append("</small><a href='ntfy://ntfy.sh/").append(tp).append("'>Mở trong ntfy</a></div>");
    String foot = "<form method=post class=c><b>Quản lý</b><button class=w name=a value=share>Cấp quyền quản lý</button></form><form method=post class=c><b>Gỡ ứng dụng</b><input name=pin inputmode=numeric placeholder='Nhập PIN'><button class=w name=a value=release>Cho phép gỡ</button></form>";
    String guardCard = "<form method=post class=c><b>Bảo vệ Cài đặt hệ thống</b><button class='w" + (p.getBoolean("lockApps", true) ? " on" : "") + "' name=a value=lockapps>"
      + (p.getBoolean("lockApps", true) ? "🔒 Đang khoá: " : "🔓 Đang mở: ") + "Quản lý ứng dụng</button><button class='w" + (p.getBoolean("lockSettings", false) ? " on" : "") + "' name=a value=locksettings>"
      + (p.getBoolean("lockSettings", false) ? "🔒 Đang khoá: " : "🔓 Đang mở: ") + "Toàn bộ Cài đặt</button><small>Màn hình Cài đặt gần nhất: "
      + android.text.TextUtils.htmlEncode(p.getString("lastSettings", "chưa có")) + "</small></form>";
    return page(top + head + remote(p, pm) + list + guardCard + sch + foot);
  }
  static String remote(SharedPreferences p, PackageManager pm) {
    Map<String, String> names = apps(pm);
    String front = p.getString("front", "");
    StringBuilder h = new StringBuilder("<form method=post class=c>");
    h.append(names.containsKey(front) ? "🟢 Đang mở " + android.text.TextUtils.htmlEncode(names.get(front)) : "Không mở ứng dụng nào")
      .append("<button class=w name=a value=tvlock>").append(p.getBoolean("lockNow", false) ? "Mở khoá tivi" : "Khoá tivi ngay").append("</button></form>");
    h.append("<form method=post enctype=multipart/form-data class=c><b>💌 Gửi lời nhắn lên TV</b><input type=hidden name=a value=msg>")
      .append("<input name=text maxlength=200 placeholder='Nhập lời nhắn cho con'>")
      .append("<label style='display:block;margin-top:12px;font-weight:bold'>Gửi kèm hình ảnh</label>")
      .append("<input type=file name=image accept='image/*' style='width:100%;min-height:44px'>")
      .append("<small>Ảnh tối đa 8 MB. Có thể gửi ảnh kèm lời nhắn hoặc gửi ảnh riêng.</small>")
      .append("<button class=w>Gửi lời nhắn</button>");
    for (String s : new String[]{"🍚 Con ơi, đến giờ ăn cơm rồi! Cả nhà mình cùng ăn nhé.", "📚 Đến giờ học bài rồi con! Học xong mình xem tiếp nhé.", "🌙 Đến giờ đi ngủ rồi! Chúc con ngủ ngon nhé."})
      h.append("<button class=w name=quick value='").append(s).append("'>").append(s).append("</button>");
    h.append("<small>").append(p.getString("msgRead", "")).append("</small></form>");
    String log = p.getString("log", "").trim();
    if (log.length() > 0)
      h.append("<form method=post class=c><b>Con mở ứng dụng bị khoá</b><small>").append(android.text.TextUtils.htmlEncode(log).replace("\n", "<br>"))
        .append("</small><button class=w name=a value=clearlog>Xoá hết</button></form>");
    return h.toString();
  }
  static Map<String, String> apps(PackageManager pm) {
    Map<String, String> m = new LinkedHashMap<>();
    for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
      for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
        String k = r.activityInfo.packageName;
        if (!k.equals("com.mhd.kidsguard")) m.put(k, r.loadLabel(pm).toString());
      }
    return m;
  }
  void setHidden(boolean hidden) {
    c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, "com.mhd.kidsguard.Launcher"),
      hidden ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
      PackageManager.DONT_KILL_APP);
  }
  static Response signIn(String id) {
    Response r = redirect();
    r.addHeader("Location", "/?k=" + id);
    r.addHeader("Set-Cookie", "s=" + id + "; Max-Age=31536000; Path=/; HttpOnly; SameSite=Lax");
    return r;
  }
  static Response redirect() {
    Response r = newFixedLengthResponse(Response.Status.REDIRECT_SEE_OTHER, "text/plain", "");
    return r;
  }
  static Response page(String b) {
    return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8",
      "<meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><style>"
      + "body{font-family:sans-serif;margin:0;padding:16px;min-height:100vh;color:#3b1d00;background:radial-gradient(circle at 10% 10%,#ffd08a,transparent 45%),radial-gradient(circle at 90% 60%,#ff5e3a,transparent 50%),#ff8a1f fixed}"
      + "h2{color:#fff;text-align:center}.c{display:block;margin:0 0 14px;padding:16px;border-radius:26px;background:rgba(255,255,255,.55);border:1px solid rgba(255,255,255,.8);box-shadow:inset 0 1px 8px #fff,0 8px 24px rgba(120,45,0,.25);backdrop-filter:blur(18px) saturate(180%);-webkit-backdrop-filter:blur(18px) saturate(180%)}"
      + ".row{display:flex;align-items:center;gap:10px;margin:4px 0}.g{flex:1}.mid{text-align:center}.big{font-size:32px;font-weight:bold;margin:6px}small{display:block;opacity:.7}"
      + "button,input{font-size:18px;min-height:48px;min-width:56px;border-radius:24px;border:1px solid #fff;background:rgba(255,255,255,.7);color:#3b1d00}.on{background:#e8710a;color:#fff}input[type=time]{flex:1;min-width:0}input[type=checkbox]{min-height:0;min-width:0;width:24px;height:24px}.w,input[name=pin],input[name=text]{min-height:48px;display:block;width:100%;box-sizing:border-box;margin-top:10px;padding:0 14px}.w{background:linear-gradient(135deg,#ffe6a8,#ffc65b);color:#713000;font-weight:700;border-color:#ffcf73}input[type=file]{display:block;width:100%;box-sizing:border-box;margin-top:8px;padding:8px;background:rgba(255,255,255,.72);color:#713000}button:active{transform:scale(.98)}h2{text-shadow:0 2px 8px rgba(130,55,0,.28)}.k.on,.w.on{background:#d32f2f!important;color:#fff!important;border-color:#8e0000!important;box-shadow:0 0 0 3px rgba(211,47,47,.35)}</style>" + b);
  }
}
