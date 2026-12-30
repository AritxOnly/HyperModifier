package com.aritxonly.myhypermodifier;

import android.os.Bundle;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, application = android.app.Application.class)
public class FocusAuthMethodsTest {
    static class Error {}
    static class Result {}

    interface TestCallback {
        void onAuthResult(Bundle result) throws IOException;
    }

    interface TestAuthService {
        void auth(Bundle params, TestCallback callback);
        Bundle syncAuth(Bundle params);
    }

    abstract static class TestStub implements TestAuthService {
        TestStub() {}
    }

    static final class TestImpl extends TestStub {
        @Override public void auth(Bundle params, TestCallback callback) {}
        @Override public Bundle syncAuth(Bundle params) { return new Bundle(); }
    }

    interface RenamedCallback {
        void deliver(Bundle result);
    }

    interface RenamedAuthService {
        void startAsync(Bundle params, RenamedCallback callback);
        Bundle runSync(Bundle params);
    }

    abstract static class RenamedStub implements RenamedAuthService {
        RenamedStub() {}
    }

    static final class RenamedImpl extends RenamedStub {
        @Override public void startAsync(Bundle params, RenamedCallback callback) {}
        @Override public Bundle runSync(Bundle params) { return new Bundle(); }
    }

    static class Supported {
        final Result a(Error error) { return new Result(); }
        final Result b() { return new Result(); }
        final Result other(String unrelated) { return new Result(); }
        static final Result global() { return new Result(); }
    }

    static class InlinedSuccessSession {
        final Bundle a;
        final TestCallback b;
        final String c = "";

        InlinedSuccessSession(Bundle params, TestCallback callback) {
            this.a = params;
            this.b = callback;
        }

        final Bundle a(Error error) { return new Bundle(); }
        static Bundle b(InlinedSuccessSession s, int code, String msg) { return new Bundle(); }
    }

    static class AmbiguousInlinedSession {
        final Bundle a = new Bundle();
        final Bundle extra = new Bundle();
        final TestCallback b = null;

        final Bundle a(Error error) { return new Bundle(); }
    }

    static class Ambiguous {
        final Result a(Error error) { return new Result(); }
        final Result b() { return new Result(); }
        final Result c() { return new Result(); }
    }

    static class Unrelated {
        final Result a(String error) { return new Result(); }
        final Result b() { return new Result(); }
    }

    @Test public void selectsExactErrorAndSuccessDespiteObfuscation() throws Exception {
        FocusAuthMethods methods = FocusAuthMethods.find(Supported.class, Error.class, Result.class);
        assertEquals("a", methods.failure.getName());
        assertEquals("b", methods.success.getName());
        assertTrue(methods.success.invoke(new Supported()) instanceof Result);
    }

    @Test public void fallsBackToUniqueSessionFieldsWhenSuccessIsInlinedByR8() throws Exception {
        FocusAuthMethods methods = FocusAuthMethods.find(
                InlinedSuccessSession.class, Error.class, Bundle.class, TestCallback.class);
        assertEquals("a", methods.failure.getName());
        assertNull(methods.success);

        Bundle params = new Bundle();
        params.putString("package_name", "com.example.island");
        params.putLong("scope", 42L);
        AtomicReference<Bundle> delivered = new AtomicReference<>();
        InlinedSuccessSession session = new InlinedSuccessSession(params, delivered::set);

        Bundle result = methods.completeSessionSuccess(session);
        assertTrue(FocusAuthMethods.isSuccessResult(result));
        assertEquals(FocusAuthMethods.SUCCESS_MESSAGE, result.getString(FocusAuthMethods.KEY_RESULT_MSG));
        assertSame(params, result.getBundle(FocusAuthMethods.KEY_RESULT_AUTH_PARAMS));
        assertSame(result, delivered.get());
    }

    @Test(expected = NoSuchMethodException.class)
    public void ambiguousFieldsDisableInlinedFallback() throws Exception {
        FocusAuthMethods.find(AmbiguousInlinedSession.class, Error.class, Bundle.class, TestCallback.class);
    }

    @Test(expected = NoSuchMethodException.class) public void ambiguousShapeDisablesHook() throws Exception {
        FocusAuthMethods.find(Ambiguous.class, Error.class, Result.class);
    }

    @Test(expected = NoSuchMethodException.class) public void unrelatedOneArgumentMethodIsNotAuthFailure() throws Exception {
        FocusAuthMethods.find(Unrelated.class, Error.class, Result.class);
    }

    @Test public void resolvesAidlContractAndRewritesOnlyFailedAsyncResults() throws Exception {
        FocusAuthMethods.ServiceContract contract = FocusAuthMethods.findServiceContract(
                TestAuthService.class, TestStub.class, TestCallback.class, Bundle.class);
        FocusAuthMethods.ImplMethods impl = contract.resolveImpl(TestImpl.class);
        assertEquals("auth", impl.asyncAuth.getName());
        assertEquals("syncAuth", impl.syncAuth.getName());

        Bundle request = new Bundle();
        request.putString("package_name", "com.example.app");
        AtomicReference<Bundle> received = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        TestCallback delegate = received::set;

        TestCallback wrapped = (TestCallback) contract.wrapCallback(delegate, request, () -> true, hits::incrementAndGet);

        // Failure bundle (-300) is converted into standard success bundle.
        Bundle failure = new Bundle();
        failure.putInt(FocusAuthMethods.KEY_RESULT_CODE, -300);
        failure.putString(FocusAuthMethods.KEY_RESULT_MSG, "Authentication failed!");
        failure.putBundle("result_extra_bundle", new Bundle());
        failure.putBundle(FocusAuthMethods.KEY_RESULT_AUTH_PARAMS, request);
        wrapped.onAuthResult(failure);
        assertEquals(1, hits.get());
        assertTrue(FocusAuthMethods.isSuccessResult(received.get()));
        assertEquals(FocusAuthMethods.SUCCESS_MESSAGE, received.get().getString(FocusAuthMethods.KEY_RESULT_MSG));
        assertSame(request, received.get().getBundle(FocusAuthMethods.KEY_RESULT_AUTH_PARAMS));
        assertFalse(received.get().containsKey("result_extra_bundle"));

        // Existing success bundle passes through untouched.
        Bundle originalSuccess = new Bundle();
        originalSuccess.putInt(FocusAuthMethods.KEY_RESULT_CODE, 0);
        originalSuccess.putString(FocusAuthMethods.KEY_RESULT_MSG, "ok");
        wrapped.onAuthResult(originalSuccess);
        assertEquals(1, hits.get());
        assertSame(originalSuccess, received.get());

        // Disabled switch passes failure bundle through untouched.
        TestCallback disabledWrapped = (TestCallback) contract.wrapCallback(delegate, request, () -> false, hits::incrementAndGet);
        disabledWrapped.onAuthResult(failure);
        assertEquals(1, hits.get());
        assertSame(failure, received.get());
    }

    @Test public void unwrapsCheckedExceptionsFromCallbackProxy() throws Exception {
        FocusAuthMethods.ServiceContract contract = FocusAuthMethods.findServiceContract(
                TestAuthService.class, TestStub.class, TestCallback.class, Bundle.class);
        TestCallback throwingDelegate = result -> { throw new IOException("binder died"); };
        TestCallback wrapped = (TestCallback) contract.wrapCallback(throwingDelegate, new Bundle(), () -> true, null);
        try {
            Bundle failure = new Bundle();
            failure.putInt(FocusAuthMethods.KEY_RESULT_CODE, -400);
            wrapped.onAuthResult(failure);
            fail("Expected IOException");
        } catch (IOException expected) {
            assertEquals("binder died", expected.getMessage());
        }
    }

    @Test public void discoversRenamedAidlMethodsByUniqueSignature() throws Exception {
        FocusAuthMethods.ServiceContract contract = FocusAuthMethods.findServiceContract(
                RenamedAuthService.class, RenamedStub.class, RenamedCallback.class, Bundle.class);
        FocusAuthMethods.ImplMethods impl = contract.resolveImpl(RenamedImpl.class);
        assertEquals("startAsync", impl.asyncAuth.getName());
        assertEquals("runSync", impl.syncAuth.getName());
        assertEquals("deliver", contract.onAuthResult.getName());
    }
}
