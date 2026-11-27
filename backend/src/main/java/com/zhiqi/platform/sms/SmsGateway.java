package com.zhiqi.platform.sms;

import static com.zhiqi.platform.common.ApiException.check;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.config.PlatformProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Component
public class SmsGateway {
    private static final Logger log = LoggerFactory.getLogger(SmsGateway.class);
    private final PlatformProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient client;
    private final AliyunSmsGateway aliyun;

    @Autowired
    public SmsGateway(PlatformProperties properties, ObjectMapper mapper) {
        this(
                properties,
                mapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    SmsGateway(PlatformProperties properties, ObjectMapper mapper, HttpClient client) {
        this(properties, mapper, client, new AliyunSmsGateway(properties, mapper));
    }

    SmsGateway(
            PlatformProperties properties,
            ObjectMapper mapper,
            HttpClient client,
            AliyunSmsGateway aliyun) {
        this.properties = properties;
        this.mapper = mapper;
        this.client = client;
        this.aliyun = aliyun;
    }

    public void send(String phone, String code) {
        String mode = properties.sms().mode();
        if ("console".equals(mode)) return;
        if ("aliyun".equals(mode)) {
            aliyun.send(phone, code);
            return;
        }
        check("webhook".equals(mode) || "chuanglan".equals(mode), 503, "短信服务暂未开放");
        try {
            var request =
                    "chuanglan".equals(mode)
                            ? chuanglanRequest(phone, code)
                            : webhookRequest(phone, code);
            var response =
                    client.send(
                            request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            check(response.statusCode() >= 200 && response.statusCode() < 300, 502, "短信发送失败，请稍后重试");
            if ("chuanglan".equals(mode)) {
                var body = mapper.readTree(response.body());
                String providerCode = body == null ? "" : body.path("code").asText("");
                boolean accepted =
                        "000000".equals(providerCode)
                                && "1".equals(body.path("successNum").asText())
                                && "0".equals(body.path("failNum").asText());
                if (!accepted) {
                    // 供应商可能在 errorMsg 中回显请求信息；只记录安全的业务码。
                    log.warn(
                            "Chuanglan SMS rejected: code={}, action={}",
                            providerCode.matches("[0-9]{1,6}") ? providerCode : "invalid-response",
                            failureHint(providerCode));
                    throw new ApiException(502, "短信发送失败，请稍后重试");
                }
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ApiException(502, "短信发送失败，请稍后重试");
        } catch (Exception error) {
            throw new ApiException(502, "短信发送失败，请稍后重试");
        }
    }

    private HttpRequest webhookRequest(String phone, String code) throws Exception {
        return request(properties.sms().webhookUrl())
                .header("Authorization", "Bearer " + properties.sms().webhookToken())
                .POST(
                        HttpRequest.BodyPublishers.ofString(
                                mapper.writeValueAsString(
                                        Map.of(
                                                "phone",
                                                phone,
                                                "code",
                                                code,
                                                "expiresIn",
                                                300,
                                                "purpose",
                                                "register"))))
                .build();
    }

    private HttpRequest chuanglanRequest(String phone, String code) throws Exception {
        var config = properties.sms().chuanglan();
        String timestamp = Long.toString(System.currentTimeMillis() / 1000);
        String nonce = UUID.randomUUID().toString().replace("-", "");
        var body = new LinkedHashMap<String, Object>();
        body.put("account", config.account());
        body.put("timestamp", timestamp);
        body.put("nonce", nonce);
        body.put("phoneNumbers", phone);
        body.put("templateId", config.templateId());
        body.put("templateParamJson", mapper.writeValueAsString(List.of(Map.of("param1", code))));
        if (config.signature() != null && !config.signature().isBlank()) {
            body.put("signature", config.signature());
        }
        return request(config.url())
                .header("X-QA-Hmac-Signature", signature(config.password(), timestamp, nonce))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=UTF-8");
    }

    // 官方 v2 模板接口：MD5(API 密码) 作 HMAC 密钥，三字段排序后拼接签名。
    static String signature(String password, String timestamp, String nonce) throws Exception {
        String key =
                HexFormat.of()
                        .formatHex(
                                MessageDigest.getInstance("MD5")
                                        .digest(password.getBytes(StandardCharsets.UTF_8)));
        String[] fields = {key, timestamp, nonce};
        Arrays.sort(fields);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of()
                .formatHex(mac.doFinal(String.join("", fields).getBytes(StandardCharsets.UTF_8)));
    }

    private String failureHint(String code) {
        return switch (code) {
            case "101", "102", "145" -> "check API account/password/signature";
            case "109", "111", "134" -> "check SMS balance and quota";
            case "116", "124", "125", "152" -> "check approved template and SMS signature";
            case "117" -> "check server IP allowlist";
            case "103", "120", "135", "159" -> "check provider rate limits";
            case "139" -> "check server clock";
            default -> "check provider console";
        };
    }
}
