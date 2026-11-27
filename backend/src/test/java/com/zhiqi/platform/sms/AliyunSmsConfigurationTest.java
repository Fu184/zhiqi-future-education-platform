package com.zhiqi.platform.sms;

import static org.junit.jupiter.api.Assertions.*;

import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.config.PlatformProperties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

class AliyunSmsConfigurationTest {
    @Test
    void localPropertiesFileBindsChineseSignWithoutMojibake(@TempDir Path directory)
            throws Exception {
        Path file = directory.resolve(".env");
        Files.writeString(
                file,
                "SMS_MODE=aliyun\n"
                        + "ALIBABA_CLOUD_ACCESS_KEY_ID=test-key-id\n"
                        + "ALIBABA_CLOUD_ACCESS_KEY_SECRET=test-key-secret\n"
                        + "SMS_ALIYUN_SIGN_NAME=\\u6d4b\\u8bd5\\u7b7e\\u540d\n"
                        + "SMS_ALIYUN_TEMPLATE_CODE=SMS_123456\n",
                StandardCharsets.UTF_8);
        var environment = new StandardEnvironment();
        var sources = environment.getPropertySources();
        sources.addFirst(
                new PropertiesPropertySourceLoader()
                        .load("test-env", new FileSystemResource(file))
                        .get(0));
        sources.addLast(
                new YamlPropertySourceLoader()
                        .load("application", new ClassPathResource("application.yml"))
                        .get(0));
        var properties = Binder.get(environment).bind("app", PlatformProperties.class).get();
        assertEquals("aliyun", properties.sms().mode());
        assertEquals("测试签名", properties.sms().aliyun().signName());
        assertEquals("SMS_123456", properties.sms().aliyun().templateCode());
        assertEquals("code", properties.sms().aliyun().codeParameter());
        assertEquals("test-key-id", properties.sms().aliyun().accessKeyId());
    }

    private SmsService service(PlatformProperties properties) {
        return new SmsService(null, null, null, properties, null, null);
    }

    @Test
    void completeAliyunConfigurationEnablesRegistrationInProduction() {
        var base = AliyunSmsGatewayTest.config("已审核签名", "SMS_123456", "code");
        var service =
                service(
                        new PlatformProperties(
                                true,
                                "https://education.example",
                                null,
                                new PlatformProperties.Sms(
                                        "aliyun",
                                        "s".repeat(32),
                                        "",
                                        "",
                                        null,
                                        base.sms().aliyun())));
        assertDoesNotThrow(service::validateConfiguration);
        assertTrue(service.available());
    }

    @Test
    void missingSignOrTemplateDisablesRegistrationWithoutPreventingStartup() {
        for (var properties :
                new PlatformProperties[] {
                    AliyunSmsGatewayTest.config("", "SMS_123", "code"),
                    AliyunSmsGatewayTest.config("已审核签名", "", "code")
                }) {
            var service = service(properties);
            assertDoesNotThrow(service::validateConfiguration);
            assertFalse(service.available());
            assertEquals(
                    503,
                    assertThrows(ApiException.class, () -> service.send("13900000001", "test-ip"))
                            .getStatus());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "SMS_", "SMS_123 abc", "SMS_123\n"})
    void rejectsInvalidTemplateCodes(String template) {
        assertThrows(
                ApiException.class,
                () ->
                        service(AliyunSmsGatewayTest.config("已审核签名", template, "code"))
                                .validateConfiguration());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123code", "${code}", "code param"})
    void rejectsInvalidTemplateVariableNames(String parameter) {
        assertThrows(
                ApiException.class,
                () ->
                        service(AliyunSmsGatewayTest.config("已审核签名", "SMS_123", parameter))
                                .validateConfiguration());
    }

    @Test
    void requiresCredentialsAndStrongProductionSecret() {
        var config = AliyunSmsGatewayTest.config("已审核签名", "SMS_123", "code");
        var missing = new PlatformProperties.Aliyun("", "", "", "已审核签名", "SMS_123", "code");
        assertThrows(
                ApiException.class,
                () ->
                        service(
                                        new PlatformProperties(
                                                false,
                                                "",
                                                null,
                                                new PlatformProperties.Sms(
                                                        "aliyun",
                                                        "test-secret",
                                                        "",
                                                        "",
                                                        null,
                                                        missing)))
                                .validateConfiguration());
        assertThrows(
                ApiException.class,
                () ->
                        service(
                                        new PlatformProperties(
                                                true,
                                                "https://education.example",
                                                null,
                                                config.sms()))
                                .validateConfiguration());
        assertThrows(
                ApiException.class,
                () ->
                        service(
                                        new PlatformProperties(
                                                true,
                                                "http://education.example",
                                                null,
                                                new PlatformProperties.Sms(
                                                        "aliyun",
                                                        "s".repeat(32),
                                                        "",
                                                        "",
                                                        null,
                                                        config.sms().aliyun())))
                                .validateConfiguration());
    }

    @Test
    void aliyunSignNameMustNotContainDecorativeBrackets() {
        assertThrows(
                ApiException.class,
                () ->
                        service(AliyunSmsGatewayTest.config("【已审核签名】", "SMS_123", "code"))
                                .validateConfiguration());
    }
}
