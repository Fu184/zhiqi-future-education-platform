package com.zhiqi.platform.sms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.aliyun.dysmsapi20170525.models.SendSmsResponseBody;
import com.aliyun.tea.TeaException;
import com.aliyun.teautil.models.RuntimeOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.config.PlatformProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.util.Map;

class AliyunSmsGatewayTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private Client client;

    static PlatformProperties config(String sign, String template, String parameter) {
        return new PlatformProperties(
                false,
                "",
                null,
                new PlatformProperties.Sms(
                        "aliyun",
                        "test-code-secret",
                        "",
                        "",
                        null,
                        new PlatformProperties.Aliyun(
                                "test-key-id", "test-key-secret", "", sign, template, parameter)));
    }

    @BeforeEach
    void setup() throws Exception {
        client = mock(Client.class);
        when(client.sendSmsWithOptions(any(SendSmsRequest.class), any(RuntimeOptions.class)))
                .thenReturn(
                        new SendSmsResponse()
                                .setStatusCode(200)
                                .setBody(
                                        new SendSmsResponseBody()
                                                .setCode("OK")
                                                .setBizId("test-biz-id")));
    }

    private AliyunSmsGateway gateway(String parameter) {
        return new AliyunSmsGateway(config("已审核签名", "SMS_123456", parameter), mapper, client);
    }

    @Test
    void sendsSingleRegistrationCodeWithApprovedSignAndTemplateWithoutAutomaticRetries()
            throws Exception {
        gateway("code").send("13900000001", "123456");
        var request = ArgumentCaptor.forClass(SendSmsRequest.class);
        var runtime = ArgumentCaptor.forClass(RuntimeOptions.class);
        verify(client).sendSmsWithOptions(request.capture(), runtime.capture());
        assertEquals("13900000001", request.getValue().getPhoneNumbers());
        assertEquals("已审核签名", request.getValue().getSignName());
        assertEquals("SMS_123456", request.getValue().getTemplateCode());
        assertEquals(
                mapper.readTree("{\"code\":\"123456\"}"),
                mapper.readTree(request.getValue().getTemplateParam()));
        assertFalse(request.getValue().toMap().toString().contains("test-key-secret"));
        assertEquals(false, runtime.getValue().getAutoretry());
        assertEquals(1, runtime.getValue().getMaxAttempts());
        assertEquals(10000, runtime.getValue().getReadTimeout());
        assertEquals(10000, runtime.getValue().getConnectTimeout());
        assertNotEquals(true, runtime.getValue().getIgnoreSSL());
    }

    @Test
    void supportsApprovedTemplateWithDifferentCodeVariableName() throws Exception {
        gateway("verify_code").send("13900000001", "123456");
        var request = ArgumentCaptor.forClass(SendSmsRequest.class);
        verify(client).sendSmsWithOptions(request.capture(), any(RuntimeOptions.class));
        assertEquals(
                mapper.readTree("{\"verify_code\":\"123456\"}"),
                mapper.readTree(request.getValue().getTemplateParam()));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "isv.AMOUNT_NOT_ENOUGH",
                "isv.SMS_SIGNATURE_ILLEGAL",
                "isv.SMS_TEMPLATE_ILLEGAL",
                "isv.BUSINESS_LIMIT_CONTROL",
                "isv.RAM_PERMISSION_DENY",
                "ok",
                ""
            })
    void businessFailuresNeverReportSuccessOrExposeProviderMessage(String code) throws Exception {
        when(client.sendSmsWithOptions(any(), any()))
                .thenReturn(
                        new SendSmsResponse()
                                .setStatusCode(200)
                                .setBody(
                                        new SendSmsResponseBody()
                                                .setCode(code)
                                                .setMessage("test-key-secret 13900000001 123456")));
        var error =
                assertThrows(
                        ApiException.class, () -> gateway("code").send("13900000001", "123456"));
        assertEquals(502, error.getStatus());
        assertEquals("短信发送失败，请稍后重试", error.getMessage());
        verify(client).sendSmsWithOptions(any(), any());
    }

    @Test
    void handlesHttpErrorsMissingResponseAndMissingBody() throws Exception {
        for (var response :
                new SendSmsResponse[] {
                    null,
                    new SendSmsResponse().setStatusCode(200),
                    new SendSmsResponse()
                            .setStatusCode(500)
                            .setBody(new SendSmsResponseBody().setCode("OK")),
                    new SendSmsResponse().setBody(new SendSmsResponseBody().setCode("OK"))
                }) {
            when(client.sendSmsWithOptions(any(), any())).thenReturn(response);
            assertEquals(
                    502,
                    assertThrows(
                                    ApiException.class,
                                    () -> gateway("code").send("13900000001", "123456"))
                            .getStatus());
        }
    }

    @Test
    void accessDeniedAndTimeoutAreSanitizedAndNotRetried() throws Exception {
        for (var error :
                new Exception[] {
                    new TeaException(
                            Map.of("code", "Forbidden.RAM", "message", "test-key-secret 123456")),
                    new SocketTimeoutException("request with secret and code")
                }) {
            reset(client);
            when(client.sendSmsWithOptions(any(), any())).thenThrow(error);
            var result =
                    assertThrows(
                            ApiException.class,
                            () -> gateway("code").send("13900000001", "123456"));
            assertEquals(502, result.getStatus());
            assertEquals("短信发送失败，请稍后重试", result.getMessage());
            verify(client).sendSmsWithOptions(any(), any());
        }
    }

    @Test
    void keepsThreadInterruptedOnInterruptedSend() throws Exception {
        when(client.sendSmsWithOptions(any(), any())).thenThrow(new InterruptedException());
        try {
            assertThrows(ApiException.class, () -> gateway("code").send("13900000001", "123456"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void missingSignOrTemplateDoesNotContactAliyun() {
        for (var config :
                new PlatformProperties[] {
                    config("", "SMS_123", "code"), config("已审核签名", "", "code")
                }) {
            var gateway = new AliyunSmsGateway(config, mapper, client);
            assertEquals(
                    503,
                    assertThrows(ApiException.class, () -> gateway.send("13900000001", "123456"))
                            .getStatus());
        }
        verifyNoInteractions(client);
    }

    @Test
    void aliyunModeUsesSdkAdapterAndDoesNotCallOtherProvider() {
        var aliyun = mock(AliyunSmsGateway.class);
        var http = mock(HttpClient.class);
        new SmsGateway(config("已审核签名", "SMS_123", "code"), mapper, http, aliyun)
                .send("13900000001", "123456");
        verify(aliyun).send("13900000001", "123456");
        verifyNoInteractions(http);
    }
}
