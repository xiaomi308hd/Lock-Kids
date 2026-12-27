package com.mhd.kidsguard;
import android.content.*;
import android.content.pm.*;
import fi.iki.elonen.NanoHTTPD;
import java.util.*;
public class Web extends NanoHTTPD {
  static String token; static long expires;
  final Context c;
  Web(Context c) { super(8080); this.c = c; }
  static synchronized String newToken() {
    expires = System.currentTimeMillis() + 120000;
    return token = UUID.randomUUID().toString();
  }
  public synchronized Response serve(IHTTPSession q) {
    SharedPreferences p = c.getSharedPreferences("s", 0);
    String t = q.getParms().get("t");
    if (t != null && t.equals(token) && System.currentTimeMillis() < expires) {
      p.edit().putString("session", t).putBoolean("pending", true).apply();
      if (!p.contains("pin"))
        p.edit().putString("pin", String.valueOf(100000 + new java.security.SecureRandom().nextInt(900000))).apply();
      Response r = redirect();
      r.addHeader("Set-Cookie", "s=" + t + "; Max-Age=2592000; Path=/; HttpOnly; SameSite=Lax");
      return r;
    }
    String id = p.getString("session", null);
    if (id == null || !id.equals(q.getCookies().read("s")))
      return page("<h3>Hãy quét mã QR mới trên TV</h3>");
    if (p.getBoolean("pending", false)) {
      p.edit().putBoolean("pending", false).putBoolean("paired", true).apply();
      setHidden(true);
    }
    Set<String> locked = new HashSet<>(p.getStringSet("locked", new HashSet<String>()));
    if (q.getMethod() == Method.POST) {
      try { q.parseBody(new HashMap<String, String>()); } catch (Exception e) { return page("Lỗi"); }
      String act = q.getParms().get("a");
      if ("show".equals(act)) { setHidden(false); return redirect(); }
      if ("release".equals(act)) { AdminReceiver.release(c); setHidden(false); return redirect(); }
      String pkg = q.getParms().get("p");
      int m = 0;
      try { m = Math.max(0, Math.min(600, Integer.parseInt(q.getParms().get("m")))); } catch (Exception e) {}
      if (pkg != null) {
        if (q.getParms().get("lock") != null) locked.add(pkg); else locked.remove(pkg);
        p.edit().putStringSet("locked", locked).putLong("r_" + pkg, m * 60000L).apply();
      }
      return redirect();
    }
    StringBuilder h = new StringBuilder("<h2>Quản lý giờ xem</h2><p>PIN bố mẹ: <b>" + p.getString("pin", "") + "</b></p>");
    h.append("<form method=post><button name=a value=show>Hiện lại app trên TV</button> <button name=a value=release>Cho phép gỡ app</button></form>");
    PackageManager pm = c.getPackageManager();
    for (Map.Entry<String, String> a : apps(pm).entrySet()) {
      String k = a.getKey();
      long left = (p.getLong("r_" + k, 0) + 59999) / 60000;
      h.append("<form method=post><b>").append(android.text.TextUtils.htmlEncode(a.getValue()))
       .append("</b><br><input type=hidden name=p value='").append(k)
       .append("'><label><input type=checkbox name=lock ").append(locked.contains(k) ? "checked" : "")
       .append("> Khoá</label> · Cho xem <input type=number name=m min=0 max=600 value=").append(left)
       .append("> phút <button>Lưu</button></form>");
    }
    return page(h.toString());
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
  static Response redirect() {
    Response r = newFixedLengthResponse(Response.Status.REDIRECT_SEE_OTHER, "text/plain", "");
    r.addHeader("Location", "/");
    return r;
  }
  static Response page(String b) {
    return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8",
      "<meta charset=utf-8><meta name=viewport content='width=device-width'><style>body{font-family:sans-serif;margin:16px}form{border-bottom:1px solid #ccc;padding:10px 0}input[type=number]{width:60px}</style>" + b);
  }
}
