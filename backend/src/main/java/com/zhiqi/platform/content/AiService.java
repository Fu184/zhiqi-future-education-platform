package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.auth.RateLimiter;
import com.zhiqi.platform.common.ApiException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Server-owned webhook adapter. The browser cannot change credentials or gateway URLs. */
@Service
public class AiService {
    private final PlatformStore db;
    private final PlatformAccess access;
    private final RateLimiter limits;
    private final String url, token, model;
    private final int dailyLimit;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public AiService(
            PlatformStore db,
            PlatformAccess access,
            RateLimiter limits,
            @Value("${AI_WEBHOOK_URL:}") String url,
            @Value("${AI_WEBHOOK_TOKEN:}") String token,
            @Value("${AI_MODEL:learning-assistant}") String model,
            @Value("${AI_DAILY_LIMIT:30}") int dailyLimit) {
        this.db = db;
        this.access = access;
        this.limits = limits;
        this.url = url;
        this.token = token;
        this.model = model;
        this.dailyLimit = Math.min(1000, Math.max(1, dailyLimit));
    }

    private boolean configured() {
        try {
            URI uri = URI.create(url);
            return uri.getScheme().equals("https")
                    && uri.getHost() != null
                    && uri.getUserInfo() == null
                    && !token.isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    public Object status(boolean admin, long actor) {
        if (admin) access.admin(actor);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("configured", configured());
        result.put("model", model);
        result.put("dailyLimit", dailyLimit);
        result.put("message", configured() ? "AI 服务已配置" : "AI 服务尚未配置，请联系管理员");
        if (admin) {
            result.put("gatewayHost", configured() ? URI.create(url).getHost() : "");
            result.put("credential", token.isBlank() ? "未配置" : "已配置（隐藏）");
            result.put("requests", db.count("SELECT COUNT(*) FROM ai_usage"));
            result.put("tokens", db.count("SELECT COALESCE(SUM(tokens_used),0) FROM ai_usage"));
            result.put(
                    "recent",
                    db.rows(
                            "SELECT a.id,a.model_name,a.status,a.tokens_used,a.created_at,u.name AS"
                                + " user_name FROM ai_usage a JOIN users u ON u.id=a.user_id ORDER"
                                + " BY a.id DESC LIMIT 30"));
        }
        return result;
    }

    public Object ask(long actor, JsonNode input) {
        access.learner(actor);
        check(configured(), 503, "AI 服务尚未配置，请联系管理员");
        String prompt = text(input, "prompt", 4000, true);
        limits.consume("ai-minute:" + actor, 5, 60000);
        limits.consume("ai-day:" + actor, dailyLimit, 86400000);
        long usage =
                db.insert(
                        "INSERT INTO ai_usage(user_id,model_name,status) VALUES(?,?,'pending')",
                        actor,
                        model);
        try {
            var request =
                    HttpRequest.newBuilder(URI.create(url))
                            .timeout(Duration.ofSeconds(45))
                            .header("Authorization", "Bearer " + token)
                            .header("Content-Type", "application/json")
                            .POST(
                                    HttpRequest.BodyPublishers.ofString(
                                            db.encode(
                                                    Map.of(
                                                            "prompt", prompt, "model", model,
                                                            "userId", actor))))
                            .build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                check(
                        response.statusCode() >= 200 && response.statusCode() < 300,
                        502,
                        "AI 服务暂时不可用");
                byte[] bytes = body.readNBytes(131073);
                check(bytes.length <= 131072, 502, "AI 响应过大");
                var data = db.json().readTree(bytes);
                String answer = text(data, "answer", 20000, true);
                long tokens =
                        data.path("tokens").isIntegralNumber()
                                ? Math.max(0, Math.min(100000, data.path("tokens").asLong()))
                                : 0;
                db.jdbc()
                        .update(
                                "UPDATE ai_usage SET status='success',tokens_used=? WHERE id=?",
                                tokens,
                                usage);
                return Map.of("answer", answer);
            }
        } catch (Exception e) {
            db.jdbc().update("UPDATE ai_usage SET status='failed' WHERE id=?", usage);
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ApiException(502, "AI 服务请求失败，请稍后重试");
        }
    }
}
