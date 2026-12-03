package com.android.launcher3.customization;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.os.UserManager;

import com.android.launcher3.BuildConfig;
import com.android.launcher3.LauncherPrefs;
import com.android.launcher3.R;
import com.android.launcher3.util.ComponentKey;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public class IconDatabase {

    private static final String PREF_FILE_NAME = BuildConfig.APPLICATION_ID + ".ICON_DATABASE";
    public static final String KEY_ICON_PACK = "pref_icon_pack";
    public static final String VALUE_DEFAULT = "";

    private static boolean isUserUnlocked(Context context) {
        UserManager userManager = context.getSystemService(UserManager.class);
        return userManager == null || userManager.isUserUnlocked();
    }

    public static String getGlobal(Context context) {
        // These prefs live in credential encrypted storage, absent until the user unlocks.
        if (!isUserUnlocked(context)) {
            return VALUE_DEFAULT;
        }
        return LauncherPrefs.getPrefs(context).getString(KEY_ICON_PACK, VALUE_DEFAULT);
    }

    public static String getGlobalLabel(Context context) {
        final String defaultLabel = context.getString(R.string.icon_pack_default_label);
        final String pkgName = getGlobal(context);
        if (VALUE_DEFAULT.equals(pkgName)) {
            return defaultLabel;
        }

        final PackageManager pm = context.getPackageManager();
        try {
            final ApplicationInfo ai = pm.getApplicationInfo(pkgName, 0);
            return (String) pm.getApplicationLabel(ai);
        } catch (PackageManager.NameNotFoundException e) {
            return defaultLabel;
        }
    }

    public static void setGlobal(Context context, String value) {
        LauncherPrefs.getPrefs(context).edit().putString(KEY_ICON_PACK, value).apply();
    }

    public static void resetGlobal(Context context) {
        LauncherPrefs.getPrefs(context).edit().remove(KEY_ICON_PACK).apply();
    }

    public static String getByComponent(Context context, ComponentKey key) {
        if (!isUserUnlocked(context)) {
            return VALUE_DEFAULT;
        }
        return getIconPackPrefs(context).getString(key.toString(), getGlobal(context));
    }

    /** Returns a deterministically ordered map of per-component overrides for the given package. */
    public static Map<String, String> getOverridesForPackage(
            Context context, String packageName, UserHandle user) {
        if (!isUserUnlocked(context) || packageName == null || user == null) {
            return Collections.emptyMap();
        }
        Map<String, ?> all = getIconPackPrefs(context).getAll();
        if (all.isEmpty()) {
            return Collections.emptyMap();
        }
        String prefix = packageName + "/";
        String suffix = "#" + user.hashCode();
        Map<String, String> matches = new TreeMap<>();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String k = entry.getKey();
            Object v = entry.getValue();
            if (k != null && k.startsWith(prefix) && k.endsWith(suffix) && v instanceof String) {
                matches.put(k, (String) v);
            }
        }
        return matches;
    }

    public static boolean hasOverrides(Context context) {
        return isUserUnlocked(context) && !getIconPackPrefs(context).getAll().isEmpty();
    }

    public static boolean hasOverrideForPack(Context context, String packPackage) {
        if (!isUserUnlocked(context) || packPackage == null) {
            return false;
        }
        return getIconPackPrefs(context).getAll().containsValue(packPackage);
    }

    public static void setForComponent(Context context, ComponentKey key, String value) {
        getIconPackPrefs(context).edit().putString(key.toString(), value).apply();
    }

    public static void resetForComponent(Context context, ComponentKey key) {
        getIconPackPrefs(context).edit().remove(key.toString()).apply();
    }

    private static SharedPreferences getIconPackPrefs(Context context) {
        return context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE);
    }
}
