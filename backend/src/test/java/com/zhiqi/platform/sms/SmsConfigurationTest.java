package com.zhiqi.platform.sms;

import static org.junit.jupiter.api.Assertions.*;

import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.config.PlatformProperties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SmsConfigurationTest {
    private PlatformProperties.Chuanglan provider(String templateId) {
        return new PlatformProperties.Chuanglan(
                "https://smssh.253.com/msg/sms/v2/tpl/send",
                "YZM_TEST",
                "test-api-password",
                templateId,
                "");
    }

    private SmsService service(
            boolean production,
            String origin,
            String secret,
            PlatformProperties.Chuanglan provider) {
        return new SmsService(
                null,
                null,
                null,
                new PlatformProperties(
                        production,
                        origin,
                        null,
                        new PlatformProperties.Sms("chuanglan", secret, "", "", provider, null)),
                null,
                null);
    }

    @Test
    void validProductionConfigurationAllowsChuanglan() {
        var service =
                service(true, "https://education.example", "s".repeat(32), provider("1021143438"));
        assertDoesNotThrow(service::validateConfiguration);
        assertTrue(service.available());
    }

    @Test
    void missingTemplateClosesRegistrationAndSendingWithoutPreventingStartup() {
        var service = service(false, "", "test-secret", provider(""));
        assertDoesNotThrow(service::validateConfiguration);
        assertFalse(service.available());
        assertEquals(
                503,
                assertThrows(ApiException.class, () -> service.send("13900000001", "test-ip"))
                        .getStatus());
        assertEquals(
                503,
                assertThrows(ApiException.class, () -> service.verify("13900000001", "123456"))
                        .getStatus());
    }

    @Test
    void requiresHttpsAndApiCredentials() {
        for (var invalid :
                new PlatformProperties.Chuanglan[] {
                    null,
                    new PlatformProperties.Chuanglan(
                            "http://sms.example", "account", "password", "1", ""),
                    new PlatformProperties.Chuanglan(
                            "https://sms.example", "", "password", "1", ""),
                    new PlatformProperties.Chuanglan("https://sms.example", "account", "", "1", "")
                }) {
            assertThrows(
                    ApiException.class,
                    () -> service(false, "", "test-secret", invalid).validateConfiguration());
        }
    }

    @Test
    void productionStillRequiresStrongOtpSecretAndHttpsOrigin() {
        assertThrows(
                ApiException.class,
                () ->
                        service(true, "https://education.example", "short", provider("1"))
                                .validateConfiguration());
        assertThrows(
                ApiException.class,
                () ->
                        service(true, "http://education.example", "s".repeat(32), provider("1"))
                                .validateConfiguration());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-template", "123 abc", "-1", "123456789012345678901234567890123"})
    void rejectsInvalidTemplateId(String templateId) {
        assertThrows(
                ApiException.class,
                () ->
                        service(false, "", "test-secret", provider(templateId))
                                .validateConfiguration());
    }
}
