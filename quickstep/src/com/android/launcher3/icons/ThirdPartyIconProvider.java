package com.android.launcher3.icons;

import static com.android.launcher3.icons.BaseIconFactory.CONFIG_HINT_NO_WRAP;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.ComponentInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.launcher3.LauncherModel;
import com.android.launcher3.customization.IconDatabase;
import com.android.launcher3.dagger.ApplicationContext;
import com.android.launcher3.dagger.LauncherAppSingleton;
import com.android.launcher3.graphics.ThemeManager;
import com.android.launcher3.icons.calendar.DateChangeReceiver;
import com.android.launcher3.icons.calendar.DynamicCalendar;
import com.android.launcher3.icons.pack.IconPackManager;
import com.android.launcher3.icons.pack.IconResolver;
import com.android.launcher3.util.AppReloader;
import com.android.launcher3.util.ComponentKey;
import com.android.launcher3.util.DaggerSingletonTracker;
import com.android.launcher3.util.Executors;
import com.android.launcher3.util.LockedUserState;
import com.android.launcher3.util.PluginManagerWrapper;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.inject.Inject;
import javax.inject.Provider;

/**
 * Icon provider which resolves icons from the selected icon pack before falling back to the
 * system provided icon.
 */
@LauncherAppSingleton
public class ThirdPartyIconProvider extends LauncherIconProviderImpl {
    private final Context mContext;
    private final DateChangeReceiver mCalendars;
    private final Map<String, String> mPackSignatureCache = new ConcurrentHashMap<>();

    @Inject
    public ThirdPartyIconProvider(
            @ApplicationContext Context context,
            ThemeManager themeManager,
            Provider<LauncherModel> modelProvider,
            IconChangeTracker iconChangeTracker,
            Provider<IconCache> iconCacheProvider,
            PluginManagerWrapper pluginManagerWrapper,
            DaggerSingletonTracker lifecycle,
            LockedUserState lockedUserState) {
        super(context, themeManager, modelProvider, iconChangeTracker, iconCacheProvider,
                pluginManagerWrapper, lifecycle);
        mContext = context;
        mCalendars = new DateChangeReceiver(context);
        // Ensure icon pack package updates/removals are tracked even when all icons hit cache.
        IconPackManager.get(mContext);

        if (!lockedUserState.isUserUnlocked()) {
            lockedUserState.runOnUserUnlocked(Executors.MODEL_EXECUTOR, () -> {
                updateSystemState();
                if (IconDatabase.hasOverrides(mContext)) {
                    AppReloader.get(mContext).reloadOverrides();
                }
            });
        }
    }

    @Override
    public void updateSystemState() {
        super.updateSystemState();
        mPackSignatureCache.clear();
    }

    @Override
    public PersistedItemState getStateForApp(@Nullable ApplicationInfo appInfo) {
        PersistedItemState state = super.getStateForApp(appInfo);
        if (appInfo == null) {
            return state;
        }
        UserHandle user = UserHandle.getUserHandleForUid(appInfo.uid);
        if (registerDynamicCalendarsIfNeeded(appInfo.packageName, user)) {
            return state.withAdditionalValues(Integer.toString(DynamicCalendar.getDayOfMonth()));
        }
        return state;
    }

    @NonNull
    @Override
    protected PersistedItemState getApplicationInfoHash(@NonNull ApplicationInfo appInfo) {
        PersistedItemState state = super.getApplicationInfoHash(appInfo);
        String globalPack = IconDatabase.getGlobal(mContext);
        String globalSig = getIconPackSignature(globalPack);
        UserHandle user = UserHandle.getUserHandleForUid(appInfo.uid);
        Map<String, String> overrides =
                IconDatabase.getOverridesForPackage(mContext, appInfo.packageName, user);
        String overridesSig = buildOverridesSignature(overrides);
        return state.withAdditionalValues(globalSig, overridesSig);
    }

    private String buildOverridesSignature(Map<String, String> overrides) {
        if (overrides.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(entry.getKey()).append('=').append(getIconPackSignature(entry.getValue()));
        }
        return sb.toString();
    }

    private String getIconPackSignature(String packPackage) {
        if (packPackage == null || packPackage.isEmpty()) {
            return "";
        }
        return mPackSignatureCache.computeIfAbsent(packPackage, pkg -> {
            try {
                ApplicationInfo ai = mContext.getPackageManager().getApplicationInfo(pkg, 0);
                long lastModified =
                        ai.sourceDir != null ? new File(ai.sourceDir).lastModified() : 0L;
                return pkg + ":"
                        + (ai.sourceDir != null ? ai.sourceDir.hashCode() : 0) + ":"
                        + ai.longVersionCode + ":"
                        + lastModified;
            } catch (PackageManager.NameNotFoundException e) {
                return pkg + ":missing";
            }
        });
    }

    private boolean registerDynamicCalendarsIfNeeded(String packageName, UserHandle user) {
        boolean isDynamic = false;
        String globalPack = IconDatabase.getGlobal(mContext);
        Set<String> packsToCheck = new HashSet<>();
        if (!globalPack.isEmpty()) {
            packsToCheck.add(globalPack);
        }
        Map<String, String> overrides =
                IconDatabase.getOverridesForPackage(mContext, packageName, user);
        for (String pack : overrides.values()) {
            if (!pack.isEmpty()) {
                packsToCheck.add(pack);
            }
        }
        IconPackManager ipm = IconPackManager.get(mContext);
        for (String pack : packsToCheck) {
            List<ComponentName> cns = ipm.getCalendarComponentsForPackage(pack, packageName);
            for (ComponentName cn : cns) {
                mCalendars.setIsDynamic(new ComponentKey(cn, user), true);
                isDynamic = true;
            }
        }
        if (DynamicCalendar.CALENDAR.equals(packageName)) {
            LauncherApps launcherApps = mContext.getSystemService(LauncherApps.class);
            if (launcherApps != null) {
                for (LauncherActivityInfo lai : launcherApps.getActivityList(packageName, user)) {
                    mCalendars.setIsDynamic(new ComponentKey(lai.getComponentName(), user), true);
                }
            }
            isDynamic = true;
        }
        return isDynamic;
    }

    @Override
    public Drawable getIcon(ComponentInfo info, int iconDpi) {
        ComponentKey key = new ComponentKey(
                info.getComponentName(), UserHandle.getUserHandleForUid(info.applicationInfo.uid));

        IconResolver resolver = IconPackManager.get(mContext).resolve(key);
        mCalendars.setIsDynamic(key, (resolver != null && resolver.isCalendar())
                || key.componentName.getPackageName().equals(DynamicCalendar.CALENDAR));

        IconResolver.DefaultDrawableProvider fallback = () -> super.getIcon(info, iconDpi);
        Drawable icon = ThirdPartyIconUtils.getByKey(mContext, key, iconDpi, fallback);

        if (icon == null) {
            return fallback.get();
        }
        icon.setChangingConfigurations(icon.getChangingConfigurations() | CONFIG_HINT_NO_WRAP);
        return icon;
    }
}
