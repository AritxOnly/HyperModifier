package com.aritxonly.myhypermodifier;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** Main-process-only lifecycle adapter for Xiaohongshu. */
final class XhsHooks {
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final Set<String> HOOK_IDS = new HashSet<>();
    private static final String ACTIVITY_CLASS = "com.xingin.xhs.index.v2.IndexActivityV2";

    private XhsHooks() {}

    static boolean isTarget(String packageName) {
        return ModuleScopePackage.XHS.equals(packageName);
    }

    static void install(XposedModule module, ClassLoader loader, String packageName) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            Class<?> activityClass = Class.forName(ACTIVITY_CLASS, false, loader);
            installLifecycle(module, activityClass, packageName);
            module.log(Log.INFO, "MyHyperModifier",
                    "Xiaohongshu navigation hooks installed for " + packageName);
        } catch (Throwable error) {
            INSTALLED.set(false);
            HookDiagnostics.failure(packageName, "小红书柔光底栏", error);
        }
    }

    private static void installLifecycle(
            XposedModule module, Class<?> type, String packageName) throws NoSuchMethodException {
        Method onCreate = findMethod(type, "onCreate", Bundle.class);
        Method onResume = findMethod(type, "onResume");
        Method onPause = findMethod(type, "onPause");
        Method onDestroy = findMethod(type, "onDestroy");
        Method onFocus = findMethod(type, "onWindowFocusChanged", boolean.class);
        Method dispatchTouch = findMethod(type, "dispatchTouchEvent", MotionEvent.class);
        String stem = packageName + "-xhs";

        module.hook(onCreate)
                .setId(unique(stem + "-create"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Activity activity = type.isInstance(chain.getThisObject())
                            ? (Activity) chain.getThisObject() : null;
                    if (activity != null) XhsFloatingNavigation.prepare(activity);
                    Object result = chain.proceed();
                    if (activity != null) XhsFloatingNavigation.attach(activity);
                    return result;
                });
        module.hook(onResume)
                .setId(unique(stem + "-resume"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = type.isInstance(chain.getThisObject())
                            ? (Activity) chain.getThisObject() : null;
                    if (activity != null) XhsFloatingNavigation.attach(activity);
                    return result;
                });
        module.hook(onPause)
                .setId(unique(stem + "-pause"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (type.isInstance(chain.getThisObject())) {
                        XhsFloatingNavigation.setForeground(
                                (Activity) chain.getThisObject(), false);
                    }
                    return chain.proceed();
                });
        module.hook(onDestroy)
                .setId(unique(stem + "-destroy"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (type.isInstance(chain.getThisObject())) {
                        XhsFloatingNavigation.dispose((Activity) chain.getThisObject());
                    }
                    return chain.proceed();
                });
        module.hook(onFocus)
                .setId(unique(stem + "-focus"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (type.isInstance(chain.getThisObject())) {
                        Activity activity = (Activity) chain.getThisObject();
                        XhsFloatingNavigation.attach(activity);
                        XhsFloatingNavigation.refresh(activity);
                    }
                    return result;
                });
        module.hook(dispatchTouch)
                .setId(unique(stem + "-touch"))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (type.isInstance(chain.getThisObject())) {
                        Activity activity = (Activity) chain.getThisObject();
                        XhsFloatingNavigation.attach(activity);
                        if (chain.getArg(0) instanceof MotionEvent) {
                            XhsFloatingNavigation.onTouchEvent(
                                    activity, (MotionEvent) chain.getArg(0));
                        }
                    }
                    return result;
                });
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params)
            throws NoSuchMethodException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name, params);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + name);
    }

    private static String unique(String id) {
        synchronized (HOOK_IDS) {
            return HOOK_IDS.add(id) ? id : id + "-duplicate";
        }
    }
}
