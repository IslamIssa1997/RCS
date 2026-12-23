package com.islam.rcsunblock;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * Forces Google Messages (Bugle) to report RCS as AVAILABLE on carriers Google
 * has not allow-listed server-side (e.g. STC Saudi Arabia).
 *
 * Decompile of Messages_messages_android_20261203_04_RC03 (classes3.dex):
 *   - Lgrhh;                                 BugleRcsAvailability enum
 *     Lgrhh;->h = "AVAILABLE"
 *     Lgrhh;->x = "DISABLED_VIA_FLAGS"
 *   - Ldxjc;                                 RcsAvailability wrapper
 *     <init>(Lgrhh;)V                        constructor taking the enum
 *     a()Lgrhh;                              getter for the enum
 *   - Ldxkl;->o(Lfavh;)Lgrhh;                the actual calculator — given a SIM,
 *                                            returns the enum directly. Matches the
 *                                            "dxkl: RcsAvailability for simId ..." log tag.
 *   - Lfbfe;->b(Lfavc;)Ldxjc;                sync wrappers that return the RcsAvailability
 *   - Lfbfe;->c(Ljava/lang/String;)Ldxjc;      object. Called by Bugle's higher-level code and
 *   - Lfbfe;->d(I)Ldxjc;                       by ConversationScreen2 etc.
 *
 * We force all of these to report AVAILABLE. Phenotype RcsFlags__mcc_mnc override
 * is still injected as a safety net (older availability code paths).
 */
public final class RcsUnblock extends XposedModule {

    private static final String TAG = "RcsUnblock";
    private static final String BUGLE_PKG = "com.google.android.apps.messaging";
    private static final String TARGET_KEY = "RcsFlags__mcc_mnc";
    private static final String OVERRIDE_VALUE = "42001";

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

        ClassLoader cl = param.getDefaultClassLoader();
        installPhenotypeHook(cl);
        installAvailabilityHooks(cl);
    }

    // ---------- Phenotype flag override (safety net) ----------

    private void installPhenotypeHook(ClassLoader cl) {
        try {
            Class<?> spImpl = cl.loadClass("android.app.SharedPreferencesImpl");
            Method getAll = spImpl.getDeclaredMethod("getAll");
            Field mFileField = findField(spImpl, "mFile", "mFilename", "file");
            if (mFileField != null) mFileField.setAccessible(true);
            final Field fileField = mFileField;

            hook(getAll).intercept(chain -> {
                Object result = chain.proceed();
                if (!(result instanceof Map)) return result;

                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) result;

                String fileName = "?";
                Object thisObj = chain.getThisObject();
                if (fileField != null && thisObj != null) {
                    try {
                        Object f = fileField.get(thisObj);
                        if (f != null) fileName = f.toString();
                    } catch (Throwable ignored) {}
                }

                boolean isPhenotype = fileName.contains("Phenotype")
                        || map.containsKey(TARGET_KEY);
                if (!isPhenotype) return result;

                Map<String, Object> copy = new HashMap<>(map);
                copy.put(TARGET_KEY, OVERRIDE_VALUE);
                return copy;
            });
            log(Log.INFO, TAG, "phenotype getAll hook installed");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "phenotype hook failed", t);
        }
    }

    // ---------- Bugle availability hook (the real win) ----------

    private void installAvailabilityHooks(ClassLoader cl) {
        // Construct the AVAILABLE enum value and a RcsAvailability wrapper around it,
        // once at hook-install time. Reused by every intercepted call.
        final Object availableEnum;
        final Object availableWrapper;
        try {
            Class<?> grhh = cl.loadClass("grhh");
            Field hField = grhh.getDeclaredField("h");  // AVAILABLE
            availableEnum = hField.get(null);
            if (availableEnum == null) {
                log(Log.ERROR, TAG, "Lgrhh;->h was null - enum not initialized");
                return;
            }
            log(Log.INFO, TAG, "resolved Lgrhh;->h (AVAILABLE) = " + availableEnum);

            Class<?> dxjc = cl.loadClass("dxjc");
            Constructor<?> dxjcCtor = dxjc.getDeclaredConstructor(grhh);
            dxjcCtor.setAccessible(true);
            availableWrapper = dxjcCtor.newInstance(availableEnum);
            log(Log.INFO, TAG, "constructed AVAILABLE Ldxjc wrapper = " + availableWrapper);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "could not construct AVAILABLE objects", t);
            return;
        }

        // --- Ldxkl;  o/p/q return Lgrhh; synchronously.
        // CRITICAL: do NOT call chain.proceed(). The body logs 'RcsAvailability for simId ...:
        // DISABLED_VIA_FLAGS' and populates internal caches BEFORE returning. Skipping the body
        // entirely keeps those side effects from firing.
        try {
            Class<?> dxkl = cl.loadClass("dxkl");
            Class<?> favh = cl.loadClass("favh");
            shortCircuitReturn(dxkl, "o", new Class<?>[]{favh}, availableEnum);
            shortCircuitReturn(dxkl, "p", new Class<?>[]{favh, boolean.class}, availableEnum);
            shortCircuitReturn(dxkl, "q", new Class<?>[]{favh, boolean.class}, availableEnum);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "dxkl class load failed", t);
        }

        // --- Ldxnp; — the second calculator
        //     getters (c/d/e/h/i) return the enum; our hooks force AVAILABLE on each.
        //     g(Lfavf; Ldxmz;)V   is the update method. It calls e() internally (we hook that),
        //     then runs further checks that reference Lgrhh;->y (DISABLED_BY_EMM) and
        //     Lgrhh;->x (DISABLED_VIA_FLAGS, twice) before storing. These post-checks override
        //     our AVAILABLE back to DISABLED_VIA_FLAGS. Neutralize g() entirely.
        //     b(Lfavf; Ldxmz;)Lglha;  also uses the "updateAvailabilityForRcsProvisioningId"
        //     string and is likely the async variant — neutralize it the same way.
        try {
            Class<?> dxnp = cl.loadClass("dxnp");
            Class<?> favf = cl.loadClass("favf");
            Class<?> dxmz = cl.loadClass("dxmz");

            // short-circuit — skip body so no cached DISABLED_VIA_FLAGS gets written
            shortCircuitReturn(dxnp, "c", new Class<?>[]{favf}, availableEnum);
            shortCircuitReturn(dxnp, "d", new Class<?>[]{}, availableEnum);
            shortCircuitReturn(dxnp, "e", new Class<?>[]{String.class}, availableEnum);
            shortCircuitReturn(dxnp, "h", new Class<?>[]{favf}, availableEnum);
            shortCircuitReturn(dxnp, "i", new Class<?>[]{}, availableEnum);

            // Neutralize the update methods so post-checks can't downgrade our AVAILABLE
            noOpVoid(dxnp, "g", new Class<?>[]{favf, dxmz});
            noOpReturnNull(dxnp, "b", new Class<?>[]{favf, dxmz});
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "dxnp class load failed", t);
        }

        // --- Lfbfe; methods that return Ldxjc; ---
        try {
            Class<?> fbfe = cl.loadClass("fbfe");
            hookFbfeMethods(fbfe, cl, availableWrapper);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "fbfe class load failed", t);
        }
    }

    /** Short-circuit a void method so its body never runs. */
    private void noOpVoid(Class<?> cls, String methodName, Class<?>[] argTypes) {
        try {
            Method m = cls.getDeclaredMethod(methodName, argTypes);
            hook(m).intercept(chain -> {
                log(Log.INFO, TAG, cls.getSimpleName() + "." + methodName
                        + "() void hit — skipping body");
                return null;
            });
            log(Log.INFO, TAG, "hook installed (noop): L" + cls.getSimpleName() + ";->" + methodName);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "noOpVoid failed: " + cls.getSimpleName() + "." + methodName + " — " + t);
        }
    }

    /** Short-circuit a non-void method by returning null. */
    private void noOpReturnNull(Class<?> cls, String methodName, Class<?>[] argTypes) {
        try {
            Method m = cls.getDeclaredMethod(methodName, argTypes);
            hook(m).intercept(chain -> {
                log(Log.INFO, TAG, cls.getSimpleName() + "." + methodName
                        + "() hit — returning null");
                return null;
            });
            log(Log.INFO, TAG, "hook installed (null): L" + cls.getSimpleName() + ";->" + methodName);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "noOpReturnNull failed: " + cls.getSimpleName() + "." + methodName + " — " + t);
        }
    }

    /**
     * Short-circuit a method: return the given value without running the original body.
     * Does NOT call chain.proceed() — so no side effects
     * (cache writes, log prints, downstream state changes) from the original run.
     */
    private void shortCircuitReturn(Class<?> cls, String methodName,
                                    Class<?>[] argTypes, Object returnValue) {
        try {
            Method m = cls.getDeclaredMethod(methodName, argTypes);
            hook(m).intercept(chain -> {
                log(Log.INFO, TAG, cls.getSimpleName() + "." + methodName
                        + "() short-circuit — returning " + returnValue);
                return returnValue;
            });
            log(Log.INFO, TAG, "hook installed (short-circuit): L"
                    + cls.getSimpleName() + ";->" + methodName);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "short-circuit hook failed: "
                    + cls.getSimpleName() + "." + methodName + " — " + t);
        }
    }

    private void hookFbfeMethods(Class<?> fbfe, ClassLoader cl, Object availableWrapper) {
        // c(String) — getAvailabilityForRcsProvisioningIdSync
        tryHookReturnWrapper(fbfe, "c", availableWrapper, new Class<?>[]{String.class});
        // d(int)  — presumably by subId
        tryHookReturnWrapper(fbfe, "d", availableWrapper, new Class<?>[]{int.class});
        // b(Lfavc;) — by some Bugle-internal type
        try {
            Class<?> favc = cl.loadClass("favc");
            tryHookReturnWrapper(fbfe, "b", availableWrapper, new Class<?>[]{favc});
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "favc load failed, skipping fbfe.b hook", t);
        }
    }

    private void tryHookReturnWrapper(Class<?> cls, String methodName,
                                      Object wrapper, Class<?>[] argTypes) {
        try {
            Method m = cls.getDeclaredMethod(methodName, argTypes);
            hook(m).intercept(chain -> {
                log(Log.INFO, TAG, cls.getSimpleName() + "." + methodName + "() hit — returning AVAILABLE");
                return wrapper;
            });
            log(Log.INFO, TAG, "hook installed: L" + cls.getSimpleName() + ";->" + methodName);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed: " + cls.getSimpleName() + "." + methodName + " — " + t);
        }
    }

    private static Field findField(Class<?> cls, String... candidates) {
        for (String name : candidates) {
            try { return cls.getDeclaredField(name); } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }
}
