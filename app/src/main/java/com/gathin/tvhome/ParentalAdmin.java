package com.gathin.tvhome;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * Parental control's protection against removal: while this is an active device administrator, Android refuses to
 * uninstall the launcher (from Settings, a store or anywhere else). It uses no device policy at all.
 */
public class ParentalAdmin extends DeviceAdminReceiver {
    static ComponentName name(Context ctx) {
        return new ComponentName(ctx, ParentalAdmin.class);
    }

    static boolean active(Context ctx) {
        DevicePolicyManager dpm = ctx.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(name(ctx));
    }

    static void remove(Context ctx) {
        DevicePolicyManager dpm = ctx.getSystemService(DevicePolicyManager.class);
        if (dpm != null) dpm.removeActiveAdmin(name(ctx));
    }

    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return context.getString(R.string.parental_admin_disable_warning);
    }
}
