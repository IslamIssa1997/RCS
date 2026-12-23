package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Hooks android.app.SharedPreferencesImpl#getString(String, String) in
 * com.google.android.apps.messaging and returns "42001" whenever the key
 * is "RcsFlags__mcc_mnc" — Bugle's RCS carrier allowlist.
 *
 * Verbose logging:
 *   - module load / package load callbacks
 *   - hook install success/failure
 *   - every call that reads our target key (shows original value + override)
 *   - periodic hit/skip counters so we can see Bugle is calling SharedPreferences
 *     even when it never asks for our key (= wrong hook target)
 */
public final class RcsUnblock extends XposedModule {

    private static final String TAG = "RcsUnblock";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

    /** Count every getString call that flows through the hook. */
    private final AtomicInteger totalCalls = new AtomicInteger(0);
    /** Count calls where the key matched TARGET_KEY (i.e. a hit on our override). */
    private final AtomicInteger matches = new AtomicInteger(0);

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log(Log.INFO, TAG, "onModuleLoaded: process=" + param.getProcessName()
                + " isSystemServer=" + param.isSystemServer());
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        log(Log.INFO, TAG, "onPackageLoaded: pkg=" + param.getPackageName()
                + " firstPackage=" + param.isFirstPackage());

        if (!BUGLE_PKG.equals(param.getPackageName())) {
            log(Log.INFO, TAG, "  not Bugle, skipping");
            return;
        }
        if (!param.isFirstPackage()) {
            log(Log.INFO, TAG, "  not first package, skipping (sub-process load)");
            return;
        }

        try {
            Class<?> spImpl = param.getDefaultClassLoader()
                    .loadClass("android.app.SharedPreferencesImpl");
            Method getString = spImpl.getDeclaredMethod(
                    "getString", String.class, String.class);

            log(Log.INFO, TAG, "resolved target: " + getString);

            hook(getString).intercept(new GetStringHooker());

            log(Log.INFO, TAG, "hook installed on SharedPreferencesImpl#getString"
                    + " — will intercept key='" + TARGET_KEY + "' and return '"
                    + OVERRIDE_VALUE + "'");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed: " + t.getClass().getSimpleName()
                    + ": " + t.getMessage(), t);
        }
    }

    /** Non-static so it can use module state (counters, log()). */
    private final class GetStringHooker implements Hooker {
        @Override
        public Object intercept(Chain chain) throws Throwable {
            int n = totalCalls.incrementAndGet();
            List<Object> args = chain.getArgs();

            if (args.isEmpty()) {
                return chain.proceed();
            }

            Object key = args.get(0);
            if (TARGET_KEY.equals(key)) {
                int hitCount = matches.incrementAndGet();
                Object originalValue = chain.proceed();
                log(Log.INFO, TAG, "HIT #" + hitCount
                        + " key='" + TARGET_KEY + "'"
                        + " original=" + quote(originalValue)
                        + " → returning '" + OVERRIDE_VALUE + "'");
                return OVERRIDE_VALUE;
            }

            // Every 500 non-target calls, emit a heartbeat so we can see
            // Bugle IS exercising this method even when it never asks for our key.
            if (n % 500 == 0) {
                log(Log.INFO, TAG, "heartbeat: " + n + " getString calls, "
                        + matches.get() + " hits on '" + TARGET_KEY + "' so far");
            }
            return chain.proceed();
        }

        private String quote(Object v) {
            if (v == null) return "null";
            return "'" + v + "'";
        }
    }
}
