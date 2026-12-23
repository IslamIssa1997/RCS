package com.islam.rcsunblock;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Hooks android.app.SharedPreferencesImpl#getString(String, String) in
 * com.google.android.apps.messaging and returns "42001" whenever the key
 * is "RcsFlags__mcc_mnc". That key is Bugle's RCS activation allowlist;
 * server-side Phenotype keeps it empty for carriers Google hasn't enabled
 * Jibe for (STC Saudi Arabia among them). Bugle's own flag read is the
 * last layer we can touch locally.
 */
public final class RcsUnblock extends XposedModule {

    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

    public RcsUnblock(XposedInterface base, ModuleLoadedParam param) {
        super(base, param);
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        if (!BUGLE_PKG.equals(param.getPackageName())) return;
        if (!param.isFirstPackage()) return;

        try {
            Method getString = param.getClassLoader()
                    .loadClass("android.app.SharedPreferencesImpl")
                    .getDeclaredMethod("getString", String.class, String.class);
            hook(getString, GetStringHooker.class);
            log("[RcsUnblock] hook installed in " + param.getPackageName());
        } catch (Throwable t) {
            log("[RcsUnblock] hook failed: " + t);
        }
    }

    public static final class GetStringHooker implements Hooker {
        @Override
        public Object intercept(Chain chain) throws Throwable {
            Object[] args = chain.getArgs();
            if (args.length > 0 && TARGET_KEY.equals(args[0])) {
                return OVERRIDE_VALUE;
            }
            return chain.proceed();
        }
    }
}
