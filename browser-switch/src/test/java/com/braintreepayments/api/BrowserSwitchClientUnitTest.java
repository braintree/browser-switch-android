package com.braintreepayments.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultCaller;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.ActivityResultRegistry;
import androidx.browser.auth.AuthTabIntent;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.robolectric.Robolectric;
import org.robolectric.junit.jupiter.RobolectricExtension;
import org.robolectric.android.controller.ActivityController;
import org.skyscreamer.jsonassert.JSONAssert;

@ExtendWith(RobolectricExtension.class)
public class BrowserSwitchClientUnitTest {

    private BrowserSwitchInspector browserSwitchInspector;
    private AuthTabInternalClient authTabInternalClient;
    private ActivityResultLauncher mockLauncher;

    private Uri browserSwitchDestinationUrl;
    private Context applicationContext;

    private ComponentActivity componentActivity;

    @BeforeEach
    public void beforeEach() {
        browserSwitchInspector = mock(BrowserSwitchInspector.class);
        authTabInternalClient = mock(AuthTabInternalClient.class);
        mockLauncher = mock(ActivityResultLauncher.class);

        browserSwitchDestinationUrl = Uri.parse("https://example.com/browser_switch_destination");

        ActivityController<ComponentActivity> componentActivityController =
                Robolectric.buildActivity(ComponentActivity.class).setup();
        componentActivity = spy(componentActivityController.get());

        applicationContext = componentActivity.getApplicationContext();
    }

    @Test
    public void start_whenActivityIsFinishing_throwsException() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(true);

        when(componentActivity.isFinishing()).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);

        BrowserSwitchStartResult request = sut.start(componentActivity, options);
        assertTrue(request instanceof BrowserSwitchStartResult.Failure);
        assertEquals("Unable to start browser switch while host Activity is finishing.",
                ((BrowserSwitchStartResult.Failure) request).getError().getMessage());
    }

    @Test
    public void start_whenSuccessful_returnsBrowserSwitchRequest() throws BrowserSwitchException, JSONException {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .launchType(LaunchType.ACTIVITY_CLEAR_TOP)
                .metadata(metadata);
        BrowserSwitchStartResult browserSwitchPendingRequest = sut.start(componentActivity, options);

        verify(authTabInternalClient).launchUrl(
                eq(componentActivity),
                eq(browserSwitchDestinationUrl),
                eq("return-url-scheme"),
                isNull(),
                isNull(),
                isNull(),
                eq(LaunchType.ACTIVITY_CLEAR_TOP),
                eq(false)
        );

        assertNotNull(browserSwitchPendingRequest);
        assertTrue(browserSwitchPendingRequest instanceof BrowserSwitchStartResult.Started);

        String pendingRequest =
                ((BrowserSwitchStartResult.Started) browserSwitchPendingRequest).getPendingRequest();
        BrowserSwitchRequest browserSwitchRequest =
                BrowserSwitchRequest.fromBase64EncodedJSON(pendingRequest);

        assertEquals(123, browserSwitchRequest.getRequestCode());
        assertEquals(browserSwitchDestinationUrl, browserSwitchRequest.getUrl());
        JSONAssert.assertEquals(browserSwitchRequest.getMetadata(), metadata, false);
    }

    @Test
    public void start_withAppLinkUri_passesItToAuthTab() {
        Uri appLinkUri = Uri.parse("https://example.com/auth");
        Uri successAppLinkUri = Uri.parse("https://example.com/auth");
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .appLinkUri(appLinkUri)
                .successAppLinkUri(successAppLinkUri)
                .metadata(metadata);

        BrowserSwitchStartResult browserSwitchPendingRequest = sut.start(componentActivity, options);

        verify(authTabInternalClient).launchUrl(
                eq(componentActivity),
                eq(browserSwitchDestinationUrl),
                isNull(),
                eq(appLinkUri),
                eq(successAppLinkUri),
                isNull(),
                isNull(),
                eq(false)
        );

        assertTrue(browserSwitchPendingRequest instanceof BrowserSwitchStartResult.Started);
    }

    @Test
    public void start_whenNoBrowserAvailable_returnsFailure() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(true);
        when(authTabInternalClient.isAuthTabSupported(any(Context.class))).thenReturn(false);
        doThrow(new ActivityNotFoundException()).when(authTabInternalClient).launchUrl(
                eq(componentActivity),
                eq(browserSwitchDestinationUrl),
                eq("return-url-scheme"),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(false)
        );

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);

        BrowserSwitchStartResult request = sut.start(componentActivity, options);
        assertTrue(request instanceof BrowserSwitchStartResult.Failure);
        assertEquals("Unable to start browser switch without a web browser.",
                ((BrowserSwitchStartResult.Failure) request).getError().getMessage());
    }

    @Test
    public void start_whenRequestCodeIsIntegerMinValue_returnsFailure() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(Integer.MIN_VALUE)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);
        BrowserSwitchStartResult request = sut.start(componentActivity, options);
        assertTrue(request instanceof BrowserSwitchStartResult.Failure);
        assertEquals("Request code cannot be Integer.MIN_VALUE",
                ((BrowserSwitchStartResult.Failure) request).getError().getMessage());
    }

    @Test
    public void start_whenDeviceIsNotConfiguredForDeepLinking_returnsFailure() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(false);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);

        BrowserSwitchStartResult request = sut.start(componentActivity, options);
        assertTrue(request instanceof BrowserSwitchStartResult.Failure);
        assertEquals("The return url scheme was not set up, incorrectly set up, or more than one " +
                "Activity on this device defines the same url scheme in it's Android Manifest. " +
                "See https://github.com/braintree/browser-switch-android for more information on " +
                "setting up a return url scheme.", ((BrowserSwitchStartResult.Failure) request).getError().getMessage());
    }

    @Test
    public void start_whenNoAppLinkUriOrReturnUrlSchemeSet_throwsError() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(applicationContext, "return-url-scheme")).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .returnUrlScheme(null)
                .appLinkUri(null)
                .url(browserSwitchDestinationUrl)
                .metadata(metadata);
        BrowserSwitchStartResult request = sut.start(componentActivity, options);
        assertTrue(request instanceof BrowserSwitchStartResult.Failure);
        assertEquals("An appLinkUri or returnUrlScheme is required.", ((BrowserSwitchStartResult.Failure) request).getError().getMessage());
    }

    @Test
    public void initializeAuthTabLauncher_registersLauncherWithActivity() {

        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {

            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    any(ComponentActivity.class),
                    any(ActivityResultCallback.class)
            )).thenReturn(mockLauncher);

            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            mockedAuthTab.verify(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    any(ActivityResultCallback.class)
            ));

            ArgumentCaptor<ActivityResultCallback<AuthTabIntent.AuthResult>> callbackCaptor =
                    ArgumentCaptor.forClass(ActivityResultCallback.class);
            mockedAuthTab.verify(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    callbackCaptor.capture()
            ));

            assertNotNull(callbackCaptor.getValue());
        }
    }

    @Test
    public void initializeAuthTabLauncher_withActivityResultRegistry_callsRegister() {
        ActivityResultRegistry registry = mock(ActivityResultRegistry.class);
        BrowserSwitchClient sut = new BrowserSwitchClient(registry, browserSwitchInspector, authTabInternalClient);

        verify(registry).register(
                eq(sut.registryKey),
                any(AuthTabIntent.AuthenticateUserResultContract.class),
                eq(sut.authTabCallback)
        );
    }

    @Test
    public void initializeAuthTabLauncher_withActivityResultRegistryAndKey_registersUnderProvidedKey() {
        ActivityResultRegistry registry = mock(ActivityResultRegistry.class);
        BrowserSwitchClient sut = new BrowserSwitchClient(
                registry, "stable-key", browserSwitchInspector, authTabInternalClient);

        assertEquals("stable-key", sut.registryKey);
        verify(registry).register(
                eq("stable-key"),
                any(AuthTabIntent.AuthenticateUserResultContract.class),
                eq(sut.authTabCallback)
        );
    }

    @Test
    public void registryKey_withoutProvidedKey_isDifferentForEachClient() {
        BrowserSwitchClient first = new BrowserSwitchClient(browserSwitchInspector, authTabInternalClient);
        BrowserSwitchClient second = new BrowserSwitchClient(browserSwitchInspector, authTabInternalClient);

        assertNotEquals(first.registryKey, second.registryKey);
    }

    @Test
    public void registryKey_withDifferentProvidedKeys_registersEachClientUnderItsOwnKey() {
        ActivityResultRegistry registry = mock(ActivityResultRegistry.class);

        BrowserSwitchClient first = new BrowserSwitchClient(
                registry, "first-key", browserSwitchInspector, authTabInternalClient);
        BrowserSwitchClient second = new BrowserSwitchClient(
                registry, "second-key", browserSwitchInspector, authTabInternalClient);

        verify(registry).register(
                eq("first-key"),
                any(AuthTabIntent.AuthenticateUserResultContract.class),
                eq(first.authTabCallback)
        );
        verify(registry).register(
                eq("second-key"),
                any(AuthTabIntent.AuthenticateUserResultContract.class),
                eq(second.authTabCallback)
        );
        assertNotSame(first.authTabCallback, second.authTabCallback);
    }

    @Test
    public void registryKey_withProvidedKeyAndDefaultKey_doNotCollide() {
        ActivityResultRegistry registry = mock(ActivityResultRegistry.class);

        new BrowserSwitchClient(registry, browserSwitchInspector, authTabInternalClient);
        new BrowserSwitchClient(registry, "provided-key", browserSwitchInspector, authTabInternalClient);

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(registry, times(2)).register(
                keyCaptor.capture(),
                any(AuthTabIntent.AuthenticateUserResultContract.class),
                any()
        );
        assertEquals("provided-key", keyCaptor.getAllValues().get(1));
        assertNotEquals(keyCaptor.getAllValues().get(0), keyCaptor.getAllValues().get(1));
    }

    @Test
    public void authTabResult_withTwoClientsOnSameRegistry_isOnlyDeliveredToItsOwnClient()
            throws BrowserSwitchException {
        ActivityResultRegistry registry = mock(ActivityResultRegistry.class);
        BrowserSwitchClient first = new BrowserSwitchClient(
                registry, "first-key", browserSwitchInspector, authTabInternalClient);
        BrowserSwitchClient second = new BrowserSwitchClient(
                registry, "second-key", browserSwitchInspector, authTabInternalClient);

        BrowserSwitchRequest request = new BrowserSwitchRequest(
                123, browserSwitchDestinationUrl, new JSONObject(), "return-url-scheme", null);
        String pendingRequest = request.toBase64EncodedJSON();
        first.restorePendingRequest(pendingRequest);
        second.restorePendingRequest(pendingRequest);

        Uri resultUri = Uri.parse("return-url-scheme://success");
        AuthTabIntent.AuthResult authResult = mock(AuthTabIntent.AuthResult.class, withSettings()
                .useConstructor(AuthTabIntent.RESULT_OK, resultUri)
                .defaultAnswer(CALLS_REAL_METHODS));

        // the registry hands a result to the callback registered under "first-key" only
        first.authTabCallback.onActivityResult(authResult);

        assertTrue(first.completeRequest(new Intent(), pendingRequest) instanceof BrowserSwitchFinalResult.Success);
        assertTrue(second.completeRequest(new Intent(), pendingRequest) instanceof BrowserSwitchFinalResult.NoResult);
    }

    @Test
    public void start_withAuthTabLauncherInitialized_usesPendingAuthTabRequest() throws BrowserSwitchException {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {
            when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(
                    componentActivity.getApplicationContext(),
                    "return-url-scheme"
            )).thenReturn(true);
            when(authTabInternalClient.isAuthTabSupported(componentActivity)).thenReturn(true);
            ArgumentCaptor<ActivityResultCallback<AuthTabIntent.AuthResult>> callbackCaptor =
                    ArgumentCaptor.forClass(ActivityResultCallback.class);
            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    callbackCaptor.capture()
            )).thenReturn(mockLauncher);
            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            mockedAuthTab.verify(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    any(ActivityResultCallback.class)
            ));

            JSONObject metadata = new JSONObject();
            BrowserSwitchOptions options = new BrowserSwitchOptions()
                    .requestCode(123)
                    .url(browserSwitchDestinationUrl)
                    .returnUrlScheme("return-url-scheme")
                    .metadata(metadata);
            BrowserSwitchStartResult result = sut.start(componentActivity, options);
            assertTrue(result instanceof BrowserSwitchStartResult.Started);

            verify(authTabInternalClient).launchUrl(
                    eq(componentActivity),
                    eq(browserSwitchDestinationUrl),
                    eq("return-url-scheme"),
                    isNull(),
                    isNull(),
                    eq(mockLauncher),
                    isNull(),
                    eq(false)
            );

            String pendingRequestString = ((BrowserSwitchStartResult.Started) result).getPendingRequest();
            assertNotNull(pendingRequestString);
        }
    }

    @Test
    public void authTabCallback_withResultOK_setsInternalCallbackResult() {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {

            ArgumentCaptor<ActivityResultCallback<AuthTabIntent.AuthResult>> callbackCaptor =
                    ArgumentCaptor.forClass(ActivityResultCallback.class);

            when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(
                    componentActivity.getApplicationContext(),
                    "return-url-scheme"
            )).thenReturn(true);
            when(authTabInternalClient.isAuthTabSupported(componentActivity)).thenReturn(true);

            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    callbackCaptor.capture()
            )).thenReturn(mockLauncher);

            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            JSONObject metadata = new JSONObject();
            BrowserSwitchOptions options = new BrowserSwitchOptions()
                    .requestCode(123)
                    .url(browserSwitchDestinationUrl)
                    .returnUrlScheme("return-url-scheme")
                    .metadata(metadata);

            BrowserSwitchStartResult startResult = sut.start(componentActivity, options);
            String pendingRequest = ((BrowserSwitchStartResult.Started) startResult).getPendingRequest();

            Uri resultUri = Uri.parse("return-url-scheme://success");
            AuthTabIntent.AuthResult mockAuthResult = mock(AuthTabIntent.AuthResult.class, withSettings()
                    .useConstructor(AuthTabIntent.RESULT_OK, resultUri)
                    .defaultAnswer(CALLS_REAL_METHODS));

            callbackCaptor.getValue().onActivityResult(mockAuthResult);

            Intent dummyIntent = new Intent();
            BrowserSwitchFinalResult capturedResult = sut.completeRequest(dummyIntent, pendingRequest);
            assertTrue(capturedResult instanceof BrowserSwitchFinalResult.Success);

            BrowserSwitchFinalResult.Success successResult =
                    (BrowserSwitchFinalResult.Success) capturedResult;
            assertEquals(resultUri, successResult.getReturnUrl());
            assertEquals(123, successResult.getRequestCode());
        }
    }

    @Test
    public void authTabCallback_withResultCanceled_callsCallbackWithNoResult() {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {
            ArgumentCaptor<ActivityResultCallback<AuthTabIntent.AuthResult>> callbackCaptor =
                    ArgumentCaptor.forClass(ActivityResultCallback.class);
            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    eq(componentActivity),
                    callbackCaptor.capture()
            )).thenReturn(mockLauncher);

            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            AuthTabIntent.AuthResult mockAuthResult = mock(AuthTabIntent.AuthResult.class, withSettings()
                    .useConstructor(AuthTabIntent.RESULT_CANCELED, null)
                    .defaultAnswer(CALLS_REAL_METHODS));

            callbackCaptor.getValue().onActivityResult(mockAuthResult);

            Intent dummyIntent = new Intent();
            BrowserSwitchFinalResult capturedResult = sut.completeRequest(dummyIntent, "dummyPendingRequest");
            assertTrue(capturedResult instanceof BrowserSwitchFinalResult.NoResult);
        }
    }

    @Test
    public void start_withoutAuthTabLauncher_fallsBackToCustomTabs() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(
                componentActivity.getApplicationContext(),
                "return-url-scheme"
        )).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector, authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);

        BrowserSwitchStartResult result = sut.start(componentActivity, options);

        assertTrue(result instanceof BrowserSwitchStartResult.Started);

        verify(authTabInternalClient).launchUrl(
                eq(componentActivity),
                eq(browserSwitchDestinationUrl),
                eq("return-url-scheme"),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(false)
        );
    }

    @Test
    public void start_whenAuthTabLauncherIsNull_fallsBackToCustomTabs() {
        when(browserSwitchInspector.isDeviceConfiguredForDeepLinking(
                componentActivity.getApplicationContext(),
                "return-url-scheme"
        )).thenReturn(true);

        when(authTabInternalClient.isAuthTabSupported(componentActivity)).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector, authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchOptions options = new BrowserSwitchOptions()
                .requestCode(123)
                .url(browserSwitchDestinationUrl)
                .returnUrlScheme("return-url-scheme")
                .metadata(metadata);

        BrowserSwitchStartResult result = sut.start(componentActivity, options);

        assertTrue(result instanceof BrowserSwitchStartResult.Started);

        verify(authTabInternalClient).launchUrl(
                eq(componentActivity),
                eq(browserSwitchDestinationUrl),
                eq("return-url-scheme"),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(false)
        );
    }

    @Test
    public void isAuthTabSupported_returnsFalseWhenLauncherNotInitialized() {
        when(authTabInternalClient.isAuthTabSupported(applicationContext)).thenReturn(true);

        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        boolean result = sut.isAuthTabSupported(applicationContext);

        assertFalse(result);
    }

    @Test
    public void isAuthTabSupported_returnsTrueWhenLauncherInitialized() {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {
            when(authTabInternalClient.isAuthTabSupported(applicationContext)).thenReturn(true);

            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    any(ComponentActivity.class),
                    any(ActivityResultCallback.class)
            )).thenReturn(mockLauncher);

            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            boolean result = sut.isAuthTabSupported(applicationContext);

            assertTrue(result);
            verify(authTabInternalClient).isAuthTabSupported(applicationContext);
        }
    }

    @Test
    public void isAuthTabSupported_returnsFalseWhenBrowserDoesNotSupportAuthTab() {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {
            mockedAuthTab.when(() -> AuthTabIntent.registerActivityResultLauncher(
                    any(ActivityResultCaller.class),
                    any(ActivityResultCallback.class)
            )).thenReturn(mockLauncher);

            when(authTabInternalClient.isAuthTabSupported(any())).thenReturn(false);

            BrowserSwitchClient sut = new BrowserSwitchClient(
                    componentActivity,
                    browserSwitchInspector,
                    authTabInternalClient
            );

            boolean result = sut.isAuthTabSupported(componentActivity);

            assertFalse(result);
        }
    }

    @Test
    public void defaultConstructor_doesNotInitializeAuthTabLauncher() {
        try (MockedStatic<AuthTabIntent> mockedAuthTab = mockStatic(AuthTabIntent.class)) {
            BrowserSwitchClient sut = new BrowserSwitchClient();

            mockedAuthTab.verifyNoInteractions();

            when(authTabInternalClient.isAuthTabSupported(applicationContext)).thenReturn(true);
            boolean result = sut.isAuthTabSupported(applicationContext);
            assertFalse(result);
        }
    }

    @Test
    public void restorePendingRequest_setsInternalPendingAuthTabRequest() throws BrowserSwitchException {
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject metadata = new JSONObject();
        BrowserSwitchRequest originalRequest = new BrowserSwitchRequest(
                123,
                browserSwitchDestinationUrl,
                metadata,
                "return-url-scheme",
                null
        );
        String pendingRequestString = originalRequest.toBase64EncodedJSON();

        sut.restorePendingRequest(pendingRequestString);

        Uri deepLinkUrl = Uri.parse("return-url-scheme://success");
        Intent intent = new Intent(Intent.ACTION_VIEW, deepLinkUrl);
        BrowserSwitchFinalResult result = sut.completeRequest(intent, pendingRequestString);

        assertTrue(result instanceof BrowserSwitchFinalResult.Success);
        BrowserSwitchFinalResult.Success successResult = (BrowserSwitchFinalResult.Success) result;
        assertEquals(deepLinkUrl, successResult.getReturnUrl());
        assertEquals(123, successResult.getRequestCode());
        assertEquals(browserSwitchDestinationUrl, successResult.getRequestUrl());
    }

    @Test
    public void restorePendingRequest_whenPendingRequestIsNull_throwsException() {
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        BrowserSwitchException exception = assertThrows(BrowserSwitchException.class, () -> {
            sut.restorePendingRequest(null);
        });

        assertEquals("Pending request is null", exception.getMessage());
    }

    @Test
    public void completeRequest_whenAppLinkMatches_successReturnedWithAppLink() throws BrowserSwitchException, JSONException {
        Uri appLinkUri = Uri.parse("https://example.com");
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject requestMetadata = new JSONObject();
        BrowserSwitchRequest request = new BrowserSwitchRequest(
                123,
                browserSwitchDestinationUrl,
                requestMetadata,
                null,
                appLinkUri
        );

        Intent intent = new Intent(Intent.ACTION_VIEW, appLinkUri);
        BrowserSwitchFinalResult result =
                sut.completeRequest(intent, request.toBase64EncodedJSON());

        assertTrue(result instanceof BrowserSwitchFinalResult.Success);

        BrowserSwitchFinalResult.Success successResult =
                (BrowserSwitchFinalResult.Success) result;
        assertEquals(appLinkUri, successResult.getReturnUrl());
        assertEquals(123, successResult.getRequestCode());
        JSONAssert.assertEquals(requestMetadata, successResult.getRequestMetadata(), true);
        assertEquals(browserSwitchDestinationUrl, successResult.getRequestUrl());
    }

    @Test
    public void completeRequest_whenActiveRequestMatchesDeepLinkResultURLScheme_returnsBrowserSwitchSuccessResult() throws BrowserSwitchException, JSONException {
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject requestMetadata = new JSONObject();
        BrowserSwitchRequest request = new BrowserSwitchRequest(
                123,
                browserSwitchDestinationUrl,
                requestMetadata,
                "fake-url-scheme",
                null
        );

        Uri deepLinkUrl = Uri.parse("fake-url-scheme://success");
        Intent intent = new Intent(Intent.ACTION_VIEW, deepLinkUrl);
        BrowserSwitchFinalResult result =
                sut.completeRequest(intent, request.toBase64EncodedJSON());

        assertTrue(result instanceof BrowserSwitchFinalResult.Success);

        BrowserSwitchFinalResult.Success successResult =
                (BrowserSwitchFinalResult.Success) result;
        assertEquals(deepLinkUrl, successResult.getReturnUrl());
        assertEquals(123, successResult.getRequestCode());
        JSONAssert.assertEquals(requestMetadata, successResult.getRequestMetadata(), true);
        assertEquals(browserSwitchDestinationUrl, successResult.getRequestUrl());
    }

    @Test
    public void completeRequest_whenDeepLinkResultURLSchemeDoesntMatch_returnsNoResult() throws BrowserSwitchException {
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject requestMetadata = new JSONObject();
        BrowserSwitchRequest request = new BrowserSwitchRequest(
                123,
                browserSwitchDestinationUrl,
                requestMetadata,
                "fake-url-scheme",
                null
        );

        Uri deepLinkUrl = Uri.parse("a-different-url-scheme://success");
        Intent intent = new Intent(Intent.ACTION_VIEW, deepLinkUrl);
        BrowserSwitchFinalResult result =
                sut.completeRequest(intent, request.toBase64EncodedJSON());

        assertTrue(result instanceof BrowserSwitchFinalResult.NoResult);
    }

    @Test
    public void completeRequest_whenIntentIsNull_returnsNoResult() throws BrowserSwitchException {
        BrowserSwitchClient sut = new BrowserSwitchClient(browserSwitchInspector,
                authTabInternalClient);

        JSONObject requestMetadata = new JSONObject();
        BrowserSwitchRequest request =
                new BrowserSwitchRequest(123, browserSwitchDestinationUrl, requestMetadata, "fake-url-scheme", null);

        Intent mockIntent = mock(Intent.class);
        when(mockIntent.getData()).thenReturn(null);

        BrowserSwitchFinalResult result =
                sut.completeRequest(mockIntent, request.toBase64EncodedJSON());
        assertTrue(result instanceof BrowserSwitchFinalResult.NoResult);
    }
}