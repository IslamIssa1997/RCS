package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Overrides RcsFlags__mcc_mnc in Google Messages so it returns "42001" instead of "".
 *
 * Earlier observation: hooking SharedPreferencesImpl.getString(String,String) catches
 * Bugle's own RCS prefs reads (rcs_user_id_*, provisioning_engine_rcs_configuration_*)
 * but NEVER the Phenotype flag key RcsFlags__mcc_mnc. Phenotype's client bulk-loads
 * the whole XML via SharedPreferences.getAll() into a static cache at process start,
 * then all per-flag reads come from that cache without touching the per-key SP methods.
 *
 * So this version also hooks getAll() on SharedPreferencesImpl and injects the override
 * into the returned map. Any caller that batch-loads that file gets our value.
 */
public final class RcsUnblock extends XposedModule {

    private static final String TAG = "RcsUnblock";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log(Log.INFO, TAG, "onModuleLoaded: process=" + param.getProcessName());
        log(Log.INFO, TAG, "framework: " + getFrameworkName()
                + " " + getFrameworkVersion() + " (" + getFrameworkVersionCode() + ")"
                + " API " + getApiVersion());
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        log(Log.INFO, TAG, "onPackageLoaded: " + param.getPackageName()
                + " firstPackage=" + param.isFirstPackage());

        if (!BUGLE_PKG.equals(param.getPackageName())) return;
        if (!param.isFirstPackage()) return;

        try {
            Class<?> spImpl = param.getDefaultClassLoader()
                    .loadClass("android.app.SharedPreferencesImpl");

            Method getString = spImpl.getDeclaredMethod(
                    "getString", String.class, String.class);
            hook(getString).intercept(chain -> {
                List<Object> args = chain.getArgs();
                if (args.isEmpty()) return chain.proceed();
                Object keyObj = args.get(0);
                if (!(keyObj instanceof String)) return chain.proceed();
                String key = (String) keyObj;

                if (TARGET_KEY.equals(key)) {
                    Object original = chain.proceed();
                    log(Log.INFO, TAG, "HIT getString key=" + TARGET_KEY
                            + " original=" + original + " → " + OVERRIDE_VALUE);
                    return OVERRIDE_VALUE;
                }

                if (key.contains("Rcs") || key.contains("rcs")
                        || key.contains("RCS") || key.contains("jibe")
                        || key.contains("mcc_mnc")) {
                    Object result = chain.proceed();
                    log(Log.INFO, TAG, "getString rcs-key='" + key
                            + "' returned=" + result);
                    return result;
                }
                return chain.proceed();
            });
            log(Log.INFO, TAG, "hook installed on " + getString);

            // Phenotype loads prefs via getAll() → inject override into the returned map
            Method getAll = spImpl.getDeclaredMethod("getAll");
            Field mFileField = findField(spImpl, "mFile", "mFilename", "file");
            if (mFileField != null) mFileField.setAccessible(true);
            final Field fileField = mFileField;

            hook(getAll).intercept(chain -> {
                Object result = chain.proceed();
                if (!(result instanceof Map)) return result;

                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) result;

                // Identify which SharedPreferences file this is by reading the field
                Object thisObj = chain.getThisObject();
                String fileName = "?";
                if (fileField != null && thisObj != null) {
                    try {
                        Object f = fileField.get(thisObj);
                        if (f != null) fileName = f.toString();
                    } catch (Throwable ignored) {}
                }

                boolean relevant = map.containsKey(TARGET_KEY)
                        || fileName.contains("Phenotype")
                        || fileName.contains("phenotype");

                if (relevant) {
                    Object original = map.get(TARGET_KEY);
                    log(Log.INFO, TAG, "HIT getAll file=" + fileName
                            + " size=" + map.size()
                            + " original[" + TARGET_KEY + "]=" + original
                            + " → injecting " + OVERRIDE_VALUE);
                    // Return a mutable copy with our override set
                    Map<String, Object> copy = new HashMap<>(map);
                    copy.put(TARGET_KEY, OVERRIDE_VALUE);
                    return copy;
                }
                return result;
            });
            log(Log.INFO, TAG, "hook installed on " + getAll);

        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed", t);
        }
    }

    private static Field findField(Class<?> cls, String... candidates) {
        for (String name : candidates) {
            try { return cls.getDeclaredField(name); } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }
}
