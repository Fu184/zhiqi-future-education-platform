package com.zhiqi.platform.sms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.config.PlatformProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

class SmsGatewayTest {
    private static final String URL = "https://sms.example.test/msg/sms/v2/tpl/send";
    private static final String PASSWORD = "test-api-password";
    private final ObjectMapper mapper = new ObjectMapper();
    private HttpClient client;
    private HttpResponse<String> response;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() throws Exception {
        client = mock(HttpClient.class);
        response = mock(HttpResponse.class);
        when(client.send(
                        any(HttpRequest.class),
                        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(response);
        when(response.statusCode()).thenReturn(200);
        when(response.body())
                .thenReturn("{\"code\":\"000000\",\"successNum\":\"1\",\"failNum\":\"0\"}");
    }

    private SmsGateway gateway(String mode, String signature) {
        var config =
                new PlatformProperties(
                        false,
                        "",
                        null,
                        new PlatformProperties.Sms(
                                mode,
                                "test-code-secret",
                                "https://webhook.example.test/send",
                                "test-webhook-token",
                                new PlatformProperties.Chuanglan(
                                        URL, "YZM_TEST", PASSWORD, "1021143438", signature),
                                null));
        return new SmsGateway(config, mapper, client);
    }

    @Test
    void signatureMatchesIndependentHmacVector() throws Exception {
        assertEquals(
                "28476b4737118cc63647fa5705d1ae0ebfa6efdf244edcfa2e421b10c669889f",
                SmsGateway.signature(PASSWORD, "1752143733", "2e6eceb5737b473284c930c8ef79090e"));
    }

    @Test
    void sendsOneOtpWithTemplateAndFreshAuthenticationWithoutRawPassword() throws Exception {
        var gateway = gateway("chuanglan", "【测试签名】");
        long before = System.currentTimeMillis() / 1000;
        gateway.send("13900000001", "123456");
        gateway.send("13900000001", "654321");
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client, times(2))
                .send(requests.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        var first = requests.getAllValues().get(0);
        var second = requests.getAllValues().get(1);
        JsonNode body = body(first);
        assertEquals(URL, first.uri().toString());
        assertEquals("POST", first.method());
        assertEquals(
                "application/json; charset=UTF-8",
                first.headers().firstValue("Content-Type").orElseThrow());
        assertEquals(10, first.timeout().orElseThrow().getSeconds());
        assertEquals("YZM_TEST", body.path("account").asText());
        assertEquals("13900000001", body.path("phoneNumbers").asText());
        assertEquals("1021143438", body.path("templateId").asText());
        assertEquals("【测试签名】", body.path("signature").asText());
        assertEquals(
                mapper.readTree("[{\"param1\":\"123456\"}]"),
                mapper.readTree(body.path("templateParamJson").asText()));
        assertFalse(body.has("password"));
        assertFalse(body.toString().contains(PASSWORD));
        assertTrue(body.path("timestamp").asLong() >= before);
        assertTrue(body.path("timestamp").asLong() <= System.currentTimeMillis() / 1000);
        assertTrue(body.path("nonce").asText().matches("[a-f0-9]{32}"));
        assertTrue(
                first.headers()
                        .firstValue("X-QA-Hmac-Signature")
                        .orElseThrow()
                        .matches("[a-f0-9]{64}"));
        assertFalse(first.headers().firstValue("Authorization").isPresent());
        assertNotEquals(body.path("nonce"), body(second).path("nonce"));
        assertNotEquals(
                first.headers().firstValue("X-QA-Hmac-Signature"),
                second.headers().firstValue("X-QA-Hmac-Signature"));
    }

    @Test
    void omitsOptionalSmsSignatureForTemplateWithBoundSignature() throws Exception {
        gateway("chuanglan", "").send("13900000001", "123456");
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client)
                .send(request.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        assertFalse(body(request.getValue()).has("signature"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"code\":\"102\",\"errorMsg\":\"test-api-password 123456\"}",
                "{\"code\":\"109\"}",
                "{\"code\":\"117\"}",
                "{\"code\":\"124\"}",
                "{\"code\":0}",
                "{\"code\":\"000000\",\"successNum\":\"0\",\"failNum\":\"1\"}",
                "{\"code\":\"000000\",\"successNum\":\"1\",\"failNum\":\"1\"}",
                "{\"code\":\"000000\"}",
                "{}",
                "null",
                "[]",
                "<html>gateway error</html>"
            })
    void rejectsBusinessErrorsAndMalformedSuccessWithoutExposingProviderBody(String payload)
            throws Exception {
        when(response.body()).thenReturn(payload);
        var error =
                assertThrows(
                        ApiException.class,
                        () -> gateway("chuanglan", "").send("13900000001", "123456"));
        assertEquals(502, error.getStatus());
        assertEquals("短信发送失败，请稍后重试", error.getMessage());
        verify(client)
                .send(
                        any(HttpRequest.class),
                        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 400, 401, 429, 500})
    void rejectsHttpErrorsAndDoesNotRetry(int status) {
        when(response.statusCode()).thenReturn(status);
        assertEquals(
                502,
                assertThrows(
                                ApiException.class,
                                () -> gateway("chuanglan", "").send("13900000001", "123456"))
                        .getStatus());
    }

    @Test
    void timesOutWithoutRetryingOrExposingTransportDetails() throws Exception {
        when(client.send(
                        any(HttpRequest.class),
                        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new HttpTimeoutException("transport details"));
        var error =
                assertThrows(
                        ApiException.class,
                        () -> gateway("chuanglan", "").send("13900000001", "123456"));
        assertEquals(502, error.getStatus());
        assertFalse(error.getMessage().contains("transport details"));
        verify(client)
                .send(
                        any(HttpRequest.class),
                        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    }

    @Test
    void preservesInterruptStatus() throws Exception {
        when(client.send(
                        any(HttpRequest.class),
                        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new InterruptedException());
        try {
            assertThrows(
                    ApiException.class,
                    () -> gateway("chuanglan", "").send("13900000001", "123456"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void keepsWebhookProtocolCompatibleWithEmptySuccessfulResponse() throws Exception {
        when(response.statusCode()).thenReturn(204);
        when(response.body()).thenReturn("");
        gateway("webhook", "").send("13900000001", "123456");
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client)
                .send(request.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        assertEquals("https://webhook.example.test/send", request.getValue().uri().toString());
        assertEquals(
                "Bearer test-webhook-token",
                request.getValue().headers().firstValue("Authorization").orElseThrow());
        assertEquals(
                mapper.readTree(
                        "{\"phone\":\"13900000001\",\"code\":\"123456\",\"expiresIn\":300,\"purpose\":\"register\"}"),
                body(request.getValue()));
    }

    @Test
    void localAndDisabledModesNeverContactProvider() {
        gateway("console", "").send("13900000001", "123456");
        assertEquals(
                503,
                assertThrows(
                                ApiException.class,
                                () -> gateway("disabled", "").send("13900000001", "123456"))
                        .getStatus());
        verifyNoInteractions(client);
    }

    private JsonNode body(HttpRequest request) throws Exception {
        var result = new CompletableFuture<String>();
        request.bodyPublisher()
                .orElseThrow()
                .subscribe(
                        new Flow.Subscriber<ByteBuffer>() {
                            private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

                            @Override
                            public void onSubscribe(Flow.Subscription subscription) {
                                subscription.request(Long.MAX_VALUE);
                            }

                            @Override
                            public void onNext(ByteBuffer buffer) {
                                byte[] chunk = new byte[buffer.remaining()];
                                buffer.get(chunk);
                                bytes.writeBytes(chunk);
                            }

                            @Override
                            public void onError(Throwable error) {
                                result.completeExceptionally(error);
                            }

                            @Override
                            public void onComplete() {
                                result.complete(bytes.toString(StandardCharsets.UTF_8));
                            }
                        });
        return mapper.readTree(result.get(3, TimeUnit.SECONDS));
    }
}
