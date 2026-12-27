package com.mhd.kidsguard;
import android.app.admin.*;
import android.content.*;
public class AdminReceiver extends DeviceAdminReceiver {
  static DevicePolicyManager dpm(Context c) { return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE); }
  static ComponentName name(Context c) { return new ComponentName(c, AdminReceiver.class); }
  static boolean protect(Context c) {
    if (!dpm(c).isDeviceOwnerApp(c.getPackageName())) return false;
    dpm(c).setUninstallBlocked(name(c), c.getPackageName(), true);
    return true;
  }
  static void release(Context c) {
    if (dpm(c).isDeviceOwnerApp(c.getPackageName())) {
      dpm(c).setUninstallBlocked(name(c), c.getPackageName(), false);
      dpm(c).clearDeviceOwnerApp(c.getPackageName());
    }
    if (dpm(c).isAdminActive(name(c))) dpm(c).removeActiveAdmin(name(c));
  }
}
