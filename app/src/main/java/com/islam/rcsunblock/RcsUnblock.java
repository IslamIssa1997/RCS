package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Hooks android.app.SharedPreferencesImpl#getString(String, String) in
 * com.google.android.apps.messaging and returns "42001" whenever the key
 * is "RcsFlags__mcc_mnc".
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
            Method getString = param.getDefaultClassLoader()
                    .loadClass("android.app.SharedPreferencesImpl")
                    .getDeclaredMethod("getString", String.class, String.class);

            hook(getString).intercept(chain -> {
                List<Object> args = chain.getArgs();
                if (!args.isEmpty() && TARGET_KEY.equals(args.get(0))) {
                    Object original = chain.proceed();
                    log(Log.INFO, TAG, "HIT key=" + TARGET_KEY
                            + " original=" + original
                            + " → " + OVERRIDE_VALUE);
                    return OVERRIDE_VALUE;
                }
                return chain.proceed();
            });

            log(Log.INFO, TAG, "hook installed on " + getString);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed", t);
        }
    }
}
