package com.aritxonly.myhypermodifier;

import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.util.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** Local Focus admission and cross-version XMS Focus-auth completion; no firewall/network mutations. */
final class SuperIslandWhitelistHooks {
    private static final String XMSF_PACKAGE = "com.xiaomi.xmsf";
    private static final String FEATURE_XMSF_FOCUS_AUTH = "超级岛焦点认证";
    private static final Object BINDER_IMPL_LOCK = new Object();
    private static final Set<Member> INSTALLED = ConcurrentHashMap.newKeySet();
    private static final Set<Class<?>> HOOKED_BINDER_IMPLS = ConcurrentHashMap.newKeySet();
    private static final Set<Class<?>> FAILED_BINDER_IMPLS = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean ADMITTED = new AtomicBoolean();
    private static final AtomicBoolean AUTHENTICATED = new AtomicBoolean();
    private static volatile Class<?> lastHookedBinderImpl;

    private SuperIslandWhitelistHooks() {}

    static void installSystemUi(XposedModule module, ClassLoader loader) throws Exception {
        if (ModuleSettings.disableMediaIslandHooks) return;
        Class<?> manager = Class.forName("com.miui.systemui.notification.NotificationSettingsManager", false, loader);
        Method gate = manager.getDeclaredMethod("isInSupportBlockFocusXmsList", String.class);
        if (gate.getReturnType() != boolean.class) throw new NoSuchMethodException("Unexpected Focus whitelist return type");
        if (!INSTALLED.add(gate)) return;
        try {
            module.hook(gate).setId("super-island-whitelist")
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                    ModuleSettings.ensureLoaded();
                    if (!enabled()) return chain.proceed();
                    if (ADMITTED.compareAndSet(false, true))
                        Log.i("MyHyperModifier", "Super Island: bypassed local Focus whitelist; package=" + chain.getArg(0));
                    // The caller still evaluates its saved focus state, including explicit user disable.
                    return true;
                });
            Log.i("MyHyperModifier", "Installed Super Island local whitelist gate");
        } catch (Throwable error) { INSTALLED.remove(gate); throw error; }
    }

    static void installXmsf(XposedModule module, ClassLoader loader) throws Exception {
        if (ModuleSettings.disableMediaIslandHooks) return;
        ReflectiveOperationException aidlFailure = null;
        try {
            installXmsfAidlBoundary(module, loader);
            return;
        } catch (ReflectiveOperationException error) {
            aidlFailure = error;
        }
        try {
            installXmsfAuthSessionFallback(module, loader);
        } catch (ReflectiveOperationException sessionFailure) {
            if (aidlFailure != null) sessionFailure.addSuppressed(aidlFailure);
            throw sessionFailure;
        }
    }

    private static void installXmsfAidlBoundary(XposedModule module, ClassLoader loader)
            throws ReflectiveOperationException {
        Class<?> service = Class.forName("com.xiaomi.xms.auth.IAuthService", false, loader);
        Class<?> stub = Class.forName("com.xiaomi.xms.auth.IAuthService$Stub", false, loader);
        Class<?> callback = Class.forName("com.xiaomi.xms.auth.IAuthServiceCallback", false, loader);
        FocusAuthMethods.ServiceContract contract =
                FocusAuthMethods.findServiceContract(service, stub, callback, Bundle.class);

        boolean newlyInstalled = false;
        for (Constructor<?> constructor : contract.stubConstructors) {
            if (!INSTALLED.add(constructor)) continue;
            try {
                module.hook(constructor).setId("super-island-focus-auth-stub")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object result = chain.proceed();
                        installBinderImplIfNeeded(module, contract, chain.getThisObject());
                        return result;
                    });
                newlyInstalled = true;
            } catch (Throwable error) {
                INSTALLED.remove(constructor);
                throw error;
            }
        }
        if (contract.stubOnTransact != null && INSTALLED.add(contract.stubOnTransact)) {
            try {
                module.hook(contract.stubOnTransact).setId("super-island-focus-auth-transact")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object target = chain.getThisObject();
                        if (target != null && target.getClass() != lastHookedBinderImpl) {
                            installBinderImplIfNeeded(module, contract, target);
                        }
                        return chain.proceed();
                    });
                module.deoptimize(contract.stubOnTransact);
                newlyInstalled = true;
            } catch (Throwable error) {
                INSTALLED.remove(contract.stubOnTransact);
                throw error;
            }
        }
        installAuthServiceOnBindObserver(module, loader, contract);
        if (newlyInstalled) {
            Log.i("MyHyperModifier", "Installed XMS Focus auth AIDL boundary on " + stub.getName());
        }
    }

    private static void installAuthServiceOnBindObserver(
            XposedModule module,
            ClassLoader loader,
            FocusAuthMethods.ServiceContract contract
    ) {
        try {
            Class<?> authService = Class.forName("com.xiaomi.xms.auth.AuthService", false, loader);
            Method onBind = authService.getDeclaredMethod("onBind", Intent.class);
            if (!INSTALLED.add(onBind)) return;
            try {
                module.hook(onBind).setId("super-island-focus-auth-service")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object binder = chain.proceed();
                        if (binder != null && binder.getClass() != lastHookedBinderImpl) {
                            installBinderImplIfNeeded(module, contract, binder);
                        }
                        return binder;
                    });
            } catch (Throwable error) {
                INSTALLED.remove(onBind);
            }
        } catch (ReflectiveOperationException ignored) {
            // Optional: AuthService may live in a deferred split APK or be renamed in future versions.
        }
    }

    private static void installBinderImplIfNeeded(
            XposedModule module,
            FocusAuthMethods.ServiceContract contract,
            Object candidate
    ) {
        if (!(candidate instanceof Binder) || !contract.serviceInterface.isInstance(candidate)) return;
        Class<?> implClass = candidate.getClass();
        if (implClass == lastHookedBinderImpl
                || HOOKED_BINDER_IMPLS.contains(implClass)
                || FAILED_BINDER_IMPLS.contains(implClass)) return;
        synchronized (BINDER_IMPL_LOCK) {
            if (HOOKED_BINDER_IMPLS.contains(implClass) || FAILED_BINDER_IMPLS.contains(implClass)) return;
            try {
                FocusAuthMethods.ImplMethods methods = contract.resolveImpl(implClass);
                if (methods.asyncAuth != null && INSTALLED.add(methods.asyncAuth)) {
                    try {
                        module.hook(methods.asyncAuth).setId("super-island-focus-auth-async")
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                                ModuleSettings.ensureLoaded();
                                if (!enabled()) return chain.proceed();
                                Object rawParams = chain.getArg(0);
                                Object rawCallback = chain.getArg(1);
                                if (!(rawParams instanceof Bundle) || rawCallback == null) return chain.proceed();
                                Object wrapped = contract.wrapCallback(
                                        rawCallback,
                                        (Bundle) rawParams,
                                        SuperIslandWhitelistHooks::enabledWithRefresh,
                                        () -> logAuthenticated("AIDL/" + methods.asyncAuth.getName())
                                );
                                return chain.proceed(new Object[]{rawParams, wrapped});
                            });
                    } catch (Throwable error) {
                        INSTALLED.remove(methods.asyncAuth);
                        throw error;
                    }
                }
                if (methods.syncAuth != null && INSTALLED.add(methods.syncAuth)) {
                    try {
                        module.hook(methods.syncAuth).setId("super-island-focus-auth-sync")
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                                ModuleSettings.ensureLoaded();
                                if (!enabled()) return chain.proceed();
                                Object rawParams = chain.getArg(0);
                                Object rawResult = chain.proceed();
                                if (!(rawParams instanceof Bundle)) return rawResult;
                                Bundle result = rawResult instanceof Bundle ? (Bundle) rawResult : null;
                                if (FocusAuthMethods.isSuccessResult(result)) return result;
                                logAuthenticated("AIDL/" + methods.syncAuth.getName());
                                return FocusAuthMethods.createSuccessResult(result, (Bundle) rawParams);
                            });
                    } catch (Throwable error) {
                        INSTALLED.remove(methods.syncAuth);
                        throw error;
                    }
                }
                HOOKED_BINDER_IMPLS.add(implClass);
                lastHookedBinderImpl = implClass;
                Log.i("MyHyperModifier", "Attached XMS Focus auth AIDL impl: " + implClass.getName()
                        + " (async=" + methods.asyncAuth + ", sync=" + methods.syncAuth + ")");
                HookDiagnostics.observed(XMSF_PACKAGE, FEATURE_XMSF_FOCUS_AUTH,
                        "已挂接 AIDL 实现: " + shortClassName(implClass));
            } catch (Throwable error) {
                FAILED_BINDER_IMPLS.add(implClass);
                HookDiagnostics.failure(XMSF_PACKAGE, FEATURE_XMSF_FOCUS_AUTH, error);
            }
        }
    }

    private static void installXmsfAuthSessionFallback(XposedModule module, ClassLoader loader)
            throws ReflectiveOperationException {
        Class<?> session = Class.forName("com.xiaomi.xms.auth.AuthSession", false, loader);
        Class<?> error = Class.forName("com.xiaomi.xms.auth.AuthError", false, loader);
        Class<?> callback = null;
        try {
            callback = Class.forName("com.xiaomi.xms.auth.IAuthServiceCallback", false, loader);
        } catch (ClassNotFoundException ignored) {
            // Optional when legacy AuthSession still keeps its un-inlined Bundle() method.
        }
        FocusAuthMethods methods = FocusAuthMethods.find(session, error, Bundle.class, callback);
        if (!INSTALLED.add(methods.failure)) return;
        try {
            module.hook(methods.failure).setId("super-island-focus-auth")
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                    ModuleSettings.ensureLoaded();
                    if (!enabled() || chain.getArg(0) == null) return chain.proceed();
                    Bundle result = methods.completeSessionSuccess(chain.getThisObject());
                    logAuthenticated("AuthSession/" + methods.describeMode());
                    return result;
                });
            Log.i("MyHyperModifier", "Installed XMS Focus auth fallback gate: "
                    + methods.failure + " -> " + methods.describeMode());
        } catch (Throwable failure) {
            INSTALLED.remove(methods.failure);
            throw failure;
        }
    }

    private static void logAuthenticated(String mode) {
        if (AUTHENTICATED.compareAndSet(false, true)) {
            Log.i("MyHyperModifier", "Super Island: completed XMS Focus authentication via " + mode);
        }
    }

    private static String shortClassName(Class<?> type) {
        String name = type.getName();
        int dot = name.lastIndexOf('.');
        return dot >= 0 && dot + 1 < name.length() ? name.substring(dot + 1) : name;
    }

    private static boolean enabledWithRefresh() {
        ModuleSettings.ensureLoaded();
        return enabled();
    }

    private static boolean enabled() {
        return !ModuleSettings.disableMediaIslandHooks && ModuleSettings.moduleHooksEnabled && ModuleSettings.superIslandWhitelistDisabled;
    }
}
