package com.zhiqi.platform.sms;

import static com.zhiqi.platform.common.ApiException.check;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.tea.TeaException;
import com.aliyun.teaopenapi.models.Config;
import com.aliyun.teautil.models.RuntimeOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.common.Checks;
import com.zhiqi.platform.config.PlatformProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/** 官方 SDK 处理阿里云鉴权；仅在验证码发送时调用 SendSms，不在注册请求中申请签名。 */
public class AliyunSmsGateway {
    private static final Logger log = LoggerFactory.getLogger(AliyunSmsGateway.class);
    private final PlatformProperties properties;
    private final ObjectMapper mapper;
    private volatile Client client;

    public AliyunSmsGateway(PlatformProperties properties, ObjectMapper mapper) {
        this(properties, mapper, null);
    }

    AliyunSmsGateway(PlatformProperties properties, ObjectMapper mapper, Client client) {
        this.properties = properties;
        this.mapper = mapper;
        this.client = client;
    }

    public void send(String phone, String code) {
        var provider = properties.sms().aliyun();
        check(
                provider != null
                        && Checks.hasText(provider.accessKeyId())
                        && Checks.hasText(provider.accessKeySecret())
                        && Checks.hasText(provider.signName())
                        && Checks.hasText(provider.templateCode()),
                503,
                "短信服务暂未开放");
        try {
            var request =
                    new SendSmsRequest()
                            .setPhoneNumbers(phone)
                            .setSignName(provider.signName())
                            .setTemplateCode(provider.templateCode())
                            .setTemplateParam(
                                    mapper.writeValueAsString(
                                            Map.of(provider.codeParameter(), code)));
            // SendSms 不支持幂等，超时后不自动重试，避免重复发送和扣费。
            var runtime =
                    new RuntimeOptions()
                            .setAutoretry(false)
                            .setMaxAttempts(1)
                            .setConnectTimeout(10000)
                            .setReadTimeout(10000);
            var response = client().sendSmsWithOptions(request, runtime);
            var body = response == null ? null : response.getBody();
            boolean accepted =
                    response != null
                            && response.getStatusCode() != null
                            && response.getStatusCode() >= 200
                            && response.getStatusCode() < 300
                            && body != null
                            && "OK".equals(body.getCode());
            if (!accepted) {
                rejected(body == null ? null : body.getCode());
                throw new ApiException(502, "短信发送失败，请稍后重试");
            }
        } catch (TeaException error) {
            rejected(error.getCode());
            throw new ApiException(502, "短信发送失败，请稍后重试");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ApiException(502, "短信发送失败，请稍后重试");
        } catch (Exception error) {
            // 不回传或记录 SDK 原始异常，避免供应商回显的手机号、验证码和凭据进入日志。
            throw new ApiException(502, "短信发送失败，请稍后重试");
        }
    }

    private Client client() throws Exception {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    var provider = properties.sms().aliyun();
                    var config =
                            new Config()
                                    .setAccessKeyId(provider.accessKeyId())
                                    .setAccessKeySecret(provider.accessKeySecret())
                                    .setEndpoint("dysmsapi.aliyuncs.com")
                                    .setRegionId("cn-hangzhou")
                                    .setProtocol("HTTPS");
                    if (Checks.hasText(provider.securityToken())) {
                        config.setSecurityToken(provider.securityToken()).setType("sts");
                    }
                    client = new Client(config);
                }
            }
        }
        return client;
    }

    private void rejected(String code) {
        String safeCode =
                code != null && code.matches("[A-Za-z0-9_.-]{1,80}") ? code : "invalid-response";
        String action =
                switch (safeCode) {
                    case "isv.AMOUNT_NOT_ENOUGH" -> "check SMS balance and quota";
                    case "isv.SMS_SIGNATURE_ILLEGAL",
                            "isv.SMS_TEMPLATE_ILLEGAL",
                            "isv.TEMPLATE_MISSING_PARAMETERS",
                            "isv.PARAM_LENGTH_LIMIT" ->
                            "check approved sign name and template variables";
                    case "isv.BUSINESS_LIMIT_CONTROL",
                            "isv.DAY_LIMIT_CONTROL",
                            "isv.MOBILE_COUNT_OVER_LIMIT" ->
                            "check provider rate limits";
                    case "InvalidAccessKeyId.NotFound", "SignatureDoesNotMatch" ->
                            "check AccessKey credentials";
                    case "Forbidden.RAM", "NoPermission", "isv.RAM_PERMISSION_DENY" ->
                            "grant dysms:SendSms permission to the RAM user";
                    default -> "check Aliyun SMS console";
                };
        log.warn("Aliyun SMS rejected: code={}, action={}", safeCode, action);
    }
}
