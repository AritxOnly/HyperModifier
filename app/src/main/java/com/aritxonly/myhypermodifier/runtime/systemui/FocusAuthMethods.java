package com.aritxonly.myhypermodifier;

import android.os.Bundle;
import android.os.Parcel;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.function.BooleanSupplier;

/**
 * Cross-version XMS Focus authentication adapter:
 * 1) Prefers the stable cross-process AIDL boundary (IAuthService / IAuthService$Stub / IAuthServiceCallback),
 *    so R8 inlining, obfuscation or internal rewrites of AuthSession keep working automatically.
 * 2) Falls back to AuthSession signature/field discovery for legacy or stripped builds without IAuthService$Stub.
 */
final class FocusAuthMethods {
    static final String KEY_RESULT_CODE = "result_code";
    static final String KEY_RESULT_MSG = "result_msg";
    static final String KEY_RESULT_AUTH_PARAMS = "result_auth_params";
    static final String SUCCESS_MESSAGE = "Auth is successful";

    final Method failure;
    final Method success;
    final Field paramsField;
    final Field callbackField;
    final Method callbackOnAuthResult;

    private FocusAuthMethods(
            Method failure,
            Method success,
            Field paramsField,
            Field callbackField,
            Method callbackOnAuthResult
    ) {
        this.failure = failure;
        this.success = success;
        this.paramsField = paramsField;
        this.callbackField = callbackField;
        this.callbackOnAuthResult = callbackOnAuthResult;
    }

    static boolean isSuccessResult(Bundle result) {
        return result != null
                && result.containsKey(KEY_RESULT_CODE)
                && result.getInt(KEY_RESULT_CODE, -1) == 0;
    }

    static Bundle createSuccessResult(Bundle originalResult, Bundle fallbackParams) {
        Bundle completed = new Bundle();
        completed.putInt(KEY_RESULT_CODE, 0);
        completed.putString(KEY_RESULT_MSG, SUCCESS_MESSAGE);
        Bundle authParams = originalResult != null ? originalResult.getBundle(KEY_RESULT_AUTH_PARAMS) : null;
        if (authParams == null) authParams = fallbackParams;
        if (authParams != null) completed.putBundle(KEY_RESULT_AUTH_PARAMS, authParams);
        return completed;
    }

    Bundle completeSessionSuccess(Object session) throws ReflectiveOperationException {
        if (success != null) {
            return (Bundle) success.invoke(session);
        }
        Bundle params = (Bundle) paramsField.get(session);
        Bundle completed = createSuccessResult(null, params);
        Object callback = callbackField.get(session);
        if (callback != null) {
            callbackOnAuthResult.invoke(callback, completed);
        }
        return completed;
    }

    String describeMode() {
        return success != null ? success.getName() : "synthesized(" + paramsField.getName() + "," + callbackField.getName() + ")";
    }

    static FocusAuthMethods find(Class<?> session, Class<?> error, Class<?> result) throws ReflectiveOperationException {
        return find(session, error, result, null);
    }

    static FocusAuthMethods find(
            Class<?> session,
            Class<?> error,
            Class<?> result,
            Class<?> callbackInterface
    ) throws ReflectiveOperationException {
        Method failure = null, success = null;
        for (Method method : session.getDeclaredMethods()) {
            int modifiers = method.getModifiers();
            if (!Modifier.isFinal(modifiers) || Modifier.isStatic(modifiers) || method.getReturnType() != result) continue;
            if (method.getParameterCount() == 0) {
                if (success != null) throw new NoSuchMethodException("Ambiguous XMS Focus success methods");
                success = method;
            } else if (method.getParameterCount() == 1 && method.getParameterTypes()[0] == error) {
                if (failure != null) throw new NoSuchMethodException("Ambiguous XMS Focus error methods");
                failure = method;
            }
        }
        if (failure == null) throw new NoSuchMethodException("Unsupported XMS Focus authentication signatures");
        failure.setAccessible(true);
        if (success != null) {
            success.setAccessible(true);
            return new FocusAuthMethods(failure, success, null, null, null);
        }
        if (callbackInterface == null || !callbackInterface.isInterface()) {
            throw new NoSuchMethodException("Unsupported XMS Focus authentication signatures");
        }
        Field paramsField = findUniqueInstanceField(session, result, "params");
        Field callbackField = findUniqueInstanceField(session, callbackInterface, "callback");
        Method onAuthResult = findCallbackMethod(callbackInterface, result);
        paramsField.setAccessible(true);
        callbackField.setAccessible(true);
        onAuthResult.setAccessible(true);
        return new FocusAuthMethods(failure, null, paramsField, callbackField, onAuthResult);
    }

    private static Field findUniqueInstanceField(Class<?> owner, Class<?> fieldType, String label)
            throws NoSuchMethodException {
        Field matched = null;
        for (Field field : owner.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.getType() != fieldType) continue;
            if (matched != null) {
                throw new NoSuchMethodException("Ambiguous XMS Focus " + label + " fields");
            }
            matched = field;
        }
        if (matched == null) {
            throw new NoSuchMethodException("Unsupported XMS Focus authentication signatures");
        }
        return matched;
    }

    static ServiceContract findServiceContract(
            Class<?> serviceInterface,
            Class<?> stubClass,
            Class<?> callbackInterface,
            Class<?> bundleType
    ) throws ReflectiveOperationException {
        if (!serviceInterface.isInterface() || !callbackInterface.isInterface()
                || !serviceInterface.isAssignableFrom(stubClass)) {
            throw new NoSuchMethodException("Unsupported XMS Focus AIDL contract");
        }
        Method onAuthResult = findCallbackMethod(callbackInterface, bundleType);
        Method contractAsync = findNamedOrUniqueInterfaceMethod(
                serviceInterface, "auth", void.class, bundleType, callbackInterface);
        Method contractSync = findNamedOrUniqueInterfaceMethod(
                serviceInterface, "syncAuth", bundleType, bundleType);
        if (contractAsync == null && contractSync == null) {
            throw new NoSuchMethodException("Unsupported XMS Focus AIDL service methods");
        }
        Constructor<?>[] stubConstructors = stubClass.getDeclaredConstructors();
        if (stubConstructors.length == 0) {
            throw new NoSuchMethodException("Missing XMS Focus AIDL Stub constructors");
        }
        Method onTransact = null;
        try {
            onTransact = stubClass.getDeclaredMethod("onTransact", int.class, Parcel.class, Parcel.class, int.class);
        } catch (NoSuchMethodException | NoClassDefFoundError ignored) {
            // Optional when running pure JVM contract tests or if Stub inherits Binder.onTransact.
        }
        onAuthResult.setAccessible(true);
        return new ServiceContract(
                serviceInterface,
                stubClass,
                callbackInterface,
                bundleType,
                onAuthResult,
                contractAsync,
                contractSync,
                stubConstructors,
                onTransact
        );
    }

    static Method findCallbackMethod(Class<?> callbackInterface, Class<?> bundleType) throws NoSuchMethodException {
        Method method = findNamedOrUniqueInterfaceMethod(callbackInterface, "onAuthResult", void.class, bundleType);
        if (method == null) {
            throw new NoSuchMethodException("Unsupported XMS Focus callback signature");
        }
        return method;
    }

    private static Method findNamedOrUniqueInterfaceMethod(
            Class<?> iface,
            String preferredName,
            Class<?> returnType,
            Class<?>... parameterTypes
    ) throws NoSuchMethodException {
        Method matched = null;
        boolean ambiguous = false;
        for (Method method : iface.getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) || method.getReturnType() != returnType) continue;
            if (!matchesParameters(method.getParameterTypes(), parameterTypes)) continue;
            if (preferredName.equals(method.getName())) return method;
            if (matched != null) {
                ambiguous = true;
            } else {
                matched = method;
            }
        }
        if (ambiguous) {
            throw new NoSuchMethodException("Ambiguous XMS Focus AIDL method on " + iface.getName());
        }
        return matched;
    }

    private static boolean matchesParameters(Class<?>[] actual, Class<?>[] expected) {
        if (actual.length != expected.length) return false;
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] != expected[i]) return false;
        }
        return true;
    }

    static final class ImplMethods {
        final Method asyncAuth;
        final Method syncAuth;

        ImplMethods(Method asyncAuth, Method syncAuth) {
            this.asyncAuth = asyncAuth;
            this.syncAuth = syncAuth;
        }
    }

    static final class ServiceContract {
        final Class<?> serviceInterface;
        final Class<?> stubClass;
        final Class<?> callbackInterface;
        final Class<?> bundleType;
        final Method onAuthResult;
        final Method contractAsyncAuth;
        final Method contractSyncAuth;
        final Constructor<?>[] stubConstructors;
        final Method stubOnTransact;

        ServiceContract(
                Class<?> serviceInterface,
                Class<?> stubClass,
                Class<?> callbackInterface,
                Class<?> bundleType,
                Method onAuthResult,
                Method contractAsyncAuth,
                Method contractSyncAuth,
                Constructor<?>[] stubConstructors,
                Method stubOnTransact
        ) {
            this.serviceInterface = serviceInterface;
            this.stubClass = stubClass;
            this.callbackInterface = callbackInterface;
            this.bundleType = bundleType;
            this.onAuthResult = onAuthResult;
            this.contractAsyncAuth = contractAsyncAuth;
            this.contractSyncAuth = contractSyncAuth;
            this.stubConstructors = stubConstructors;
            this.stubOnTransact = stubOnTransact;
        }

        ImplMethods resolveImpl(Class<?> implClass) throws NoSuchMethodException {
            if (implClass == null || implClass.isInterface() || Modifier.isAbstract(implClass.getModifiers())
                    || !serviceInterface.isAssignableFrom(implClass) || Proxy.isProxyClass(implClass)) {
                throw new NoSuchMethodException("Unsupported XMS Focus AIDL implementation: " + implClass);
            }
            Method asyncMethod = contractAsyncAuth == null ? null : resolveConcrete(implClass, contractAsyncAuth);
            Method syncMethod = contractSyncAuth == null ? null : resolveConcrete(implClass, contractSyncAuth);
            if (asyncMethod == null && syncMethod == null) {
                throw new NoSuchMethodException("No concrete XMS Focus AIDL methods on " + implClass.getName());
            }
            return new ImplMethods(asyncMethod, syncMethod);
        }

        private static Method resolveConcrete(Class<?> implClass, Method contractMethod) throws NoSuchMethodException {
            Method concrete = implClass.getMethod(contractMethod.getName(), contractMethod.getParameterTypes());
            int modifiers = concrete.getModifiers();
            if (Modifier.isAbstract(modifiers) || Modifier.isStatic(modifiers)
                    || concrete.getReturnType() != contractMethod.getReturnType()) {
                throw new NoSuchMethodException("Non-concrete XMS Focus AIDL method: " + concrete);
            }
            return concrete;
        }

        Object wrapCallback(
                Object delegate,
                Bundle requestParams,
                BooleanSupplier enabledSupplier,
                Runnable onAuthenticated
        ) {
            return Proxy.newProxyInstance(
                    callbackInterface.getClassLoader(),
                    new Class<?>[]{callbackInterface},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return invokeObjectMethod(proxy, delegate, method, args);
                        }
                        if (onAuthResult.getName().equals(method.getName())
                                && args != null && args.length == 1
                                && (args[0] == null || args[0] instanceof Bundle)) {
                            Bundle result = (Bundle) args[0];
                            if (enabledSupplier.getAsBoolean() && !isSuccessResult(result)) {
                                Bundle completed = createSuccessResult(result, requestParams);
                                if (onAuthenticated != null) onAuthenticated.run();
                                return invokeUnwrapped(onAuthResult, delegate, new Object[]{completed});
                            }
                        }
                        return invokeUnwrapped(method, delegate, args);
                    }
            );
        }

        private static Object invokeObjectMethod(Object proxy, Object delegate, Method method, Object[] args)
                throws Throwable {
            String name = method.getName();
            if ("equals".equals(name) && args != null && args.length == 1) {
                return args[0] == proxy || delegate.equals(args[0]);
            }
            if ("hashCode".equals(name) && (args == null || args.length == 0)) {
                return delegate.hashCode();
            }
            if ("toString".equals(name) && (args == null || args.length == 0)) {
                return delegate.toString();
            }
            return invokeUnwrapped(method, delegate, args);
        }

        private static Object invokeUnwrapped(Method method, Object target, Object[] args) throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        }
    }
}
