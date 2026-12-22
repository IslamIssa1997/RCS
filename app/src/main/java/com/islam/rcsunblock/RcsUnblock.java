package com.islam.rcsunblock;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.AfterHookCallback;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;
import io.github.libxposed.api.annotations.AfterInvocation;
import io.github.libxposed.api.annotations.XposedHooker;

/**
 * Hooks android.app.SharedPreferencesImpl#getString(String, String) in
 * com.google.android.apps.messaging and returns "42001" (STC Saudi Arabia)
 * whenever the key is "RcsFlags__mcc_mnc", which Bugle reads from its
 * PhenotypePrefs.xml cache to decide whether to attempt Jibe RCS provisioning.
 *
 * Server-side Phenotype keeps this flag empty for unsupported carriers,
 * which is why Google Messages shows status code 1005 (DISABLED_VIA_FLAGS)
 * on SIMs Google hasn't allow-listed for Jibe. The hook flips that decision
 * on the client; whether Jibe's provisioning server accepts the request is
 * a separate matter decided server-side at provisioning time.
 */
public final class RcsUnblock extends XposedModule {

    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";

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

    @XposedHooker
    public static final class GetStringHooker implements Hooker {
        @AfterInvocation
        public static void afterHookedMethod(AfterHookCallback cb) {
            Object[] args = cb.getArgs();
            if (args.length > 0 && TARGET_KEY.equals(args[0])) {
                cb.setResult(OVERRIDE_VALUE);
            }
        }
    }
}
