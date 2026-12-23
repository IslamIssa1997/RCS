package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Hooks android.app.SharedPreferencesImpl#getString(String, String) in
 * com.google.android.apps.messaging and returns "42001" whenever the key
 * is "RcsFlags__mcc_mnc" — Bugle's RCS carrier allowlist, kept empty
 * server-side by Phenotype for carriers Google hasn't enabled Jibe for.
 */
public final class RcsUnblock extends XposedModule {

    private static final String TAG = "RcsUnblock";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        if (!BUGLE_PKG.equals(param.getPackageName())) return;
        if (!param.isFirstPackage()) return;

        try {
            Method getString = param.getDefaultClassLoader()
                    .loadClass("android.app.SharedPreferencesImpl")
                    .getDeclaredMethod("getString", String.class, String.class);

            hook(getString).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    List<Object> args = chain.getArgs();
                    if (!args.isEmpty() && TARGET_KEY.equals(args.get(0))) {
                        return OVERRIDE_VALUE;
                    }
                    return chain.proceed();
                }
            });
            log(Log.INFO, TAG, "hook installed in " + param.getPackageName());
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed", t);
        }
    }
}
