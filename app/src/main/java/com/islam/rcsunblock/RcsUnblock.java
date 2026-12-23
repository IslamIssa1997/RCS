package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Hooks SharedPreferencesImpl.getAll() in Bugle; injects RcsFlags__mcc_mnc=42001.
 *
 * Previous run proved:
 *   - getAll() fires on PhenotypePrefs and our 42001 is injected into the map
 *   - but provisioning_engine state remains rcsState=0 / iccids=''
 *     / configRefreshRequested=false, so mcc_mnc isn't the actual gate on this device.
 *
 * To find the real gate: on the FIRST PhenotypePrefs getAll, dump every RcsFlags
 * key and every rcs/jibe/provisioning/mcc_mnc key to the log. That shows which
 * other flags are off, which could be the actual gate. One-shot dump so the log
 * doesn't flood.
 */
public final class RcsUnblock extends XposedModule {

    private static final String TAG = "RcsUnblock";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

    private final AtomicBoolean dumped = new AtomicBoolean(false);

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log(Log.INFO, TAG, "onModuleLoaded: process=" + param.getProcessName());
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

            Method getAll = spImpl.getDeclaredMethod("getAll");
            Field mFileField = findField(spImpl, "mFile", "mFilename", "file");
            if (mFileField != null) mFileField.setAccessible(true);
            final Field fileField = mFileField;

            hook(getAll).intercept(chain -> {
                Object result = chain.proceed();
                if (!(result instanceof Map)) return result;

                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) result;

                Object thisObj = chain.getThisObject();
                String fileName = "?";
                if (fileField != null && thisObj != null) {
                    try {
                        Object f = fileField.get(thisObj);
                        if (f != null) fileName = f.toString();
                    } catch (Throwable ignored) {}
                }

                boolean isPhenotype = fileName.contains("Phenotype")
                        || fileName.contains("phenotype")
                        || map.containsKey(TARGET_KEY);
                if (!isPhenotype) return result;

                // One-shot dump: on the first PhenotypePrefs read, log every RCS-related flag.
                if (dumped.compareAndSet(false, true)) {
                    dumpRcsFlags(fileName, map);
                }

                // Still do the injection on every call
                Map<String, Object> copy = new HashMap<>(map);
                copy.put(TARGET_KEY, OVERRIDE_VALUE);
                return copy;
            });
            log(Log.INFO, TAG, "hook installed on " + getAll);

        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed", t);
        }
    }

    private void dumpRcsFlags(String fileName, Map<String, Object> map) {
        log(Log.INFO, TAG, "=== DUMP PhenotypePrefs file=" + fileName
                + " totalKeys=" + map.size() + " ===");

        // Sort for stable output
        Map<String, Object> rcsFlags = new TreeMap<>();
        Map<String, Object> rcsMisc = new TreeMap<>();
        int rcsFlagsCount = 0;

        for (Map.Entry<String, Object> e : map.entrySet()) {
            String key = e.getKey();
            if (key.startsWith("RcsFlags__")) {
                rcsFlags.put(key, e.getValue());
                rcsFlagsCount++;
            } else if (key.toLowerCase().contains("rcs")
                    || key.toLowerCase().contains("jibe")
                    || key.toLowerCase().contains("mcc_mnc")
                    || key.toLowerCase().contains("provisioning")
                    || key.toLowerCase().contains("carrier_services")
                    || key.toLowerCase().contains("sms_over_ims")) {
                rcsMisc.put(key, e.getValue());
            }
        }

        log(Log.INFO, TAG, "found " + rcsFlagsCount + " RcsFlags__ entries, "
                + rcsMisc.size() + " other rcs-related entries");

        for (Map.Entry<String, Object> e : rcsFlags.entrySet()) {
            String v = String.valueOf(e.getValue());
            if (v.length() > 180) v = v.substring(0, 180) + "...(+" + (v.length() - 180) + ")";
            log(Log.INFO, TAG, "RCSFLAG " + e.getKey() + " = " + v);
        }
        for (Map.Entry<String, Object> e : rcsMisc.entrySet()) {
            String v = String.valueOf(e.getValue());
            if (v.length() > 180) v = v.substring(0, 180) + "...(+" + (v.length() - 180) + ")";
            log(Log.INFO, TAG, "RCSMISC " + e.getKey() + " = " + v);
        }
        log(Log.INFO, TAG, "=== DUMP END ===");
    }

    private static Field findField(Class<?> cls, String... candidates) {
        for (String name : candidates) {
            try { return cls.getDeclaredField(name); } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }
}
