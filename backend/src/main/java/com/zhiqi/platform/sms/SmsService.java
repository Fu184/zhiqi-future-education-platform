package com.zhiqi.platform.sms;

import static com.zhiqi.platform.common.ApiException.check;

import com.zhiqi.platform.auth.RateLimiter;
import com.zhiqi.platform.auth.TokenCodec;
import com.zhiqi.platform.common.ApiException;
import com.zhiqi.platform.common.Checks;
import com.zhiqi.platform.config.PlatformProperties;
import com.zhiqi.platform.user.UserRepository;

import jakarta.annotation.PostConstruct;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SmsService {
    private final SmsRepository repository;
    private final UserRepository users;
    private final RateLimiter limits;
    private final PlatformProperties properties;
    private final SmsGateway gateway;
    private final TransactionTemplate transactions;
    private final String secret;

    public SmsService(
            SmsRepository repository,
            UserRepository users,
            RateLimiter limits,
            PlatformProperties properties,
            SmsGateway gateway,
            TransactionTemplate transactions) {
        this.repository = repository;
        this.users = users;
        this.limits = limits;
        this.properties = properties;
        this.gateway = gateway;
        this.transactions = transactions;
        this.secret =
                Checks.hasText(properties.sms().secret())
                        ? properties.sms().secret()
                        : TokenCodec.token();
    }

    @PostConstruct
    public void validateConfiguration() {
        var config = properties.sms();
        if (properties.production()) {
            check(
                    "webhook".equals(config.mode())
                            || "chuanglan".equals(config.mode())
                            || "aliyun".equals(config.mode())
                            || "disabled".equals(config.mode()),
                    500,
                    "生产环境请配置真实短信或关闭公开注册");
            check(
                    validHttps(properties.publicOrigin())
                            && ("disabled".equals(config.mode())
                                    || (Checks.hasText(config.secret())
                                            && config.secret().length() >= 32)),
                    500,
                    "生产环境需 HTTPS PUBLIC_ORIGIN，启用短信时 SMS_SECRET 至少 32 字符");
        }
        check(
                "console".equals(config.mode())
                        || "webhook".equals(config.mode())
                        || "chuanglan".equals(config.mode())
                        || "aliyun".equals(config.mode())
                        || "disabled".equals(config.mode()),
                500,
                "SMS_MODE 必须为 console、webhook、chuanglan、aliyun 或 disabled");
        if ("webhook".equals(config.mode())) {
            check(
                    validHttps(config.webhookUrl()) && Checks.hasText(config.webhookToken()),
                    500,
                    "短信 webhook 需配置 HTTPS 地址与授权令牌");
        }
        if ("chuanglan".equals(config.mode())) {
            var provider = config.chuanglan();
            check(
                    provider != null
                            && validHttps(provider.url())
                            && Checks.hasText(provider.account())
                            && Checks.hasText(provider.password()),
                    500,
                    "创蓝短信需配置 HTTPS 地址、API 账号和 API 密码");
            check(
                    !Checks.hasText(provider.templateId())
                            || provider.templateId().matches("[0-9]{1,32}"),
                    500,
                    "SMS_CHUANGLAN_TEMPLATE_ID 需为模板管理中的数字 ID");
        }
        if ("aliyun".equals(config.mode())) {
            var provider = config.aliyun();
            check(
                    provider != null
                            && Checks.hasText(provider.accessKeyId())
                            && Checks.hasText(provider.accessKeySecret()),
                    500,
                    "阿里云短信需配置 ALIBABA_CLOUD_ACCESS_KEY_ID 和 ALIBABA_CLOUD_ACCESS_KEY_SECRET");
            check(
                    !Checks.hasText(provider.templateCode())
                            || provider.templateCode().matches("SMS_[A-Za-z0-9]{1,64}"),
                    500,
                    "SMS_ALIYUN_TEMPLATE_CODE 需为审核通过的 SMS_ 开头模板 Code");
            check(
                    Checks.hasText(provider.codeParameter())
                            && provider.codeParameter().matches("[A-Za-z][A-Za-z0-9_]{0,31}"),
                    500,
                    "SMS_ALIYUN_CODE_PARAMETER 需为模板中的验证码变量名，默认 code");
            check(
                    provider.signName() == null
                            || (!provider.signName().contains("【")
                                    && !provider.signName().contains("】")),
                    500,
                    "SMS_ALIYUN_SIGN_NAME 填写审核通过的签名名称，不含【】");
        }
    }

    private boolean validHttps(String value) {
        try {
            var uri = java.net.URI.create(value);
            return "https".equals(uri.getScheme()) && uri.getHost() != null;
        } catch (Exception error) {
            return false;
        }
    }

    public Map<String, Object> send(String phone, String ip) {
        check(available(), 503, "公开注册暂未开放，请联系管理员创建账号");
        limits.consume("sms-ip:" + ip, 20, 3600000);
        limits.consume("sms-phone:" + phone, 10, 86400000);
        String code = TokenCodec.code();
        long now = System.currentTimeMillis();
        transactions.executeWithoutResult(
                status -> {
                    users.lockPhone(phone);
                    var previous = repository.find(phone);
                    check(
                            previous == null || now - previous.sentAt() >= 60000,
                            429,
                            "请在 60 秒后重新获取验证码");
                    check(users.byPhone(phone) == null, 409, "手机号已注册");
                    // expires_at=0 表示发送中；供应商确认接受前不能用于注册。
                    repository.reserve(phone, TokenCodec.smsHash(secret, phone, code), 0, now);
                });
        try {
            gateway.send(phone, code);
            repository.activate(phone, now, System.currentTimeMillis() + 300000);
        } catch (Exception error) {
            repository.release(phone, now);
            throw new ApiException(502, "短信发送失败，请稍后重试");
        }
        var result = new LinkedHashMap<String, Object>();
        result.put("message", "验证码已发送");
        result.put("retryAfter", 60);
        result.put("expiresIn", 300);
        if (!properties.production() && "console".equals(properties.sms().mode())) {
            result.put("devCode", code);
            result.put("message", "本地测试验证码，未发送真实短信");
        }
        return result;
    }

    // 调用方注册事务持有手机号锁；失败次数提交，成功创建与销毁验证码原子提交。
    public void verify(String phone, String code) {
        check(available(), 503, "公开注册暂未开放，请联系管理员创建账号");
        var codeState = repository.find(phone);
        check(codeState != null, 400, "验证码过期或尝试次数已用完");
        check(
                codeState.expiresAt() > System.currentTimeMillis() && codeState.attempts() < 5,
                400,
                "验证码过期或尝试次数已用完");
        repository.attempt(phone);
        check(
                TokenCodec.equal(codeState.hash(), TokenCodec.smsHash(secret, phone, code)),
                400,
                "验证码错误");
    }

    public void consume(String phone) {
        repository.consume(phone);
    }

    public boolean available() {
        if ("aliyun".equals(properties.sms().mode())) {
            var provider = properties.sms().aliyun();
            return provider != null
                    && Checks.hasText(provider.accessKeyId())
                    && Checks.hasText(provider.accessKeySecret())
                    && Checks.hasText(provider.signName())
                    && Checks.hasText(provider.templateCode());
        }
        if ("chuanglan".equals(properties.sms().mode())) {
            var provider = properties.sms().chuanglan();
            // 尚未填写审核通过的模板时仍可登录，公开注册保持关闭。
            return provider != null
                    && Checks.hasText(provider.account())
                    && Checks.hasText(provider.password())
                    && Checks.hasText(provider.templateId());
        }
        return !"disabled".equals(properties.sms().mode());
    }
}
