package com.aritxonly.myhypermodifier;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Activity lifecycle bridge for Meituan's main tab bar and independent sub-business bottom bars.
 * Non-target Activities exit in O(1) via Class cache without touching the view hierarchy.
 */
final class MeituanHooks {
    private static final String TAG = "MyHyperModifier";
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    private MeituanHooks() {}

    static boolean isTarget(String packageName) {
        return MeituanNavigationPolicy.PACKAGE_NAME.equals(packageName);
    }

    static void install(XposedModule module, ClassLoader ignoredLoader) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            Method onPostCreate = findMethod(Activity.class, "onPostCreate", Bundle.class);
            Method onResume = findMethod(Activity.class, "onResume");
            Method onPause = findMethod(Activity.class, "onPause");
            Method onDestroy = findMethod(Activity.class, "onDestroy");
            Method onWindowFocusChanged = findMethod(
                    Activity.class, "onWindowFocusChanged", boolean.class);
            Method dispatchTouchEvent = findMethod(
                    Activity.class, "dispatchTouchEvent", MotionEvent.class);
            Method setLayoutParams = findMethod(
                    View.class, "setLayoutParams", ViewGroup.LayoutParams.class);

            module.hook(onPostCreate)
                    .setId("meituan-activity-post-create")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        // Hook onPostCreate rather than Activity.onCreate: subclasses like
                        // HtcHomepageActivity call setTheme(App_NoTitleBar) and status-bar setup
                        // AFTER super.onCreate(), so touching getDecorView() when Activity.onCreate
                        // returns would prematurely installDecor() with the manifest fullscreen theme.
                        Object result = chain.proceed();
                        Activity activity = targetActivity(chain.getThisObject());
                        if (activity != null) MeituanFloatingNavigation.attach(activity);
                        return result;
                    });

            module.hook(onResume)
                    .setId("meituan-activity-resume")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        Activity activity = targetActivity(chain.getThisObject());
                        if (activity != null) {
                            MeituanFloatingNavigation.setForeground(activity, true);
                            activity.getWindow().getDecorView().postDelayed(
                                    () -> {
                                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                                            MeituanFloatingNavigation.attach(activity);
                                        }
                                    },
                                    180L);
                        }
                        return result;
                    });

            module.hook(onPause)
                    .setId("meituan-activity-pause")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Activity activity = targetActivity(chain.getThisObject());
                        if (activity != null) {
                            MeituanFloatingNavigation.setForeground(activity, false);
                        }
                        return chain.proceed();
                    });

            module.hook(onDestroy)
                    .setId("meituan-activity-destroy")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Activity activity = targetActivity(chain.getThisObject());
                        if (activity != null) MeituanFloatingNavigation.dispose(activity);
                        return chain.proceed();
                    });

            module.hook(onWindowFocusChanged)
                    .setId("meituan-activity-focus")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        Activity activity = targetActivity(chain.getThisObject());
                        if (activity != null) {
                            MeituanFloatingNavigation.attach(activity);
                            MeituanFloatingNavigation.refresh(activity);
                        }
                        return result;
                    });

            module.hook(dispatchTouchEvent)
                    .setId("meituan-activity-touch")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        Activity activity = targetActivity(chain.getThisObject());
                        Object event = chain.getArg(0);
                        if (activity != null && event instanceof MotionEvent) {
                            MeituanFloatingNavigation.onTouchEvent(activity, (MotionEvent) event);
                        }
                        return result;
                    });

            // Version-independent guard against TakeoutActivity's OnLayoutChangeListener rewriting
            // its content container's bottomMargin on every root layout pass. Exits in a single
            // volatile reference comparison for every other View in the process.
            module.hook(setLayoutParams)
                    .setId("meituan-takeout-content-margin")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object receiver = chain.getThisObject();
                        if (receiver != MeituanFloatingNavigation.getActiveTakeoutContent()) {
                            return chain.proceed();
                        }
                        Object arg = chain.getArg(0);
                        if (arg instanceof ViewGroup.MarginLayoutParams
                                && MeituanFloatingNavigation.interceptTakeoutContentLayoutParams(
                                        (View) receiver, (ViewGroup.MarginLayoutParams) arg)) {
                            return null;
                        }
                        return chain.proceed();
                    });
        } catch (Throwable error) {
            INSTALLED.set(false);
            module.log(Log.ERROR, TAG, "Could not install Meituan navigation hooks", error);
            HookDiagnostics.failure(
                    MeituanNavigationPolicy.PACKAGE_NAME,
                    "美团悬浮底栏",
                    error);
        }
    }

    private static Activity targetActivity(Object receiver) {
        if (!(receiver instanceof Activity)) return null;
        Activity activity = (Activity) receiver;
        return MeituanFloatingNavigation.resolvePageKind(activity) != null ? activity : null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Class<?> current = type;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + name);
    }
}
