package com.zhiqi.platform;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.zhiqi.platform.auth.AuthService;
import com.zhiqi.platform.user.*;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.datasource.url=jdbc:h2:mem:content-tests;DB_CLOSE_DELAY=-1",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.sql.init.schema-locations=classpath:schema.sql",
            "app.bootstrap.enabled=false",
            "app.sms.mode=console",
            "app.sms.secret=tests-only-secret",
            "app.public-origin=",
            "AI_WEBHOOK_URL=",
            "AI_WEBHOOK_TOKEN=",
            "MEDIA_DIRECTORY=./target/test-media"
        })
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class PlatformContentTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    long adminId, learnerId, ordinaryId;
    Cookie admin, learner, ordinary;
    String passwordHash;
    int phone;

    @BeforeEach
    void setup() {
        passwordHash = passwords.encode("Content-test-password-123");
        phone = 0;
        adminId = user(Role.ADMIN, null);
        learnerId = user(Role.LEARNER, null);
        ordinaryId = user(Role.ORDINARY, null);
        admin = session(adminId);
        learner = session(learnerId);
        ordinary = session(ordinaryId);
    }

    long user(Role role, Long parent) {
        return users.insert(
                "139200" + String.format("%05d", ++phone),
                role.label(),
                passwordHash,
                role,
                parent,
                100,
                100);
    }

    Cookie session(long id) {
        var response = new MockHttpServletResponse();
        auth.issueSession(users.find(id), response);
        String[] pair = response.getHeader("Set-Cookie").split(";", 2)[0].split("=", 2);
        return new Cookie(pair[0], pair[1]);
    }

    MvcResult request(String method, String path, Cookie cookie, Object data) throws Exception {
        var r =
                MockMvcRequestBuilders.request(HttpMethod.valueOf(method), "/api" + path)
                        .contentType(MediaType.APPLICATION_JSON);
        if (cookie != null) r.cookie(cookie);
        if (data != null) r.content(json.writeValueAsBytes(data));
        return mvc.perform(r).andReturn();
    }

    JsonNode result(int status, String method, String path, Cookie cookie, Object data)
            throws Exception {
        var r = request(method, path, cookie, data);
        assertEquals(status, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json.readTree(r.getResponse().getContentAsByteArray());
    }

    @Test
    void malformedPublicQueriesReturnClientErrorsWithoutInternalDetails() throws Exception {
        var missing = result(400, "GET", "/public/content", null, null);
        assertEquals("无效的 JSON 或参数类型", missing.path("message").asText());
        result(400, "GET", "/public/works?page=invalid", null, null);
        result(404, "GET", "/public/no-such-endpoint", null, null);
    }

    JsonNode content(String kind, String slug, Map<String, Object> data) throws Exception {
        return result(
                200,
                "POST",
                "/admin/content",
                admin,
                Map.of("kind", kind, "slug", slug, "sortOrder", 0, "data", data));
    }

    JsonNode publish(JsonNode item) throws Exception {
        return result(
                200,
                "POST",
                "/admin/content/" + item.path("id").asLong() + "/publish",
                admin,
                Map.of("version", item.path("version").asLong()));
    }

    Map<String, Object> news(String title) {
        return Map.of("title", title, "category", "中心新闻", "body", "正式正文", "excerpt", "摘要");
    }

    JsonNode upload(Cookie actor, String name, String visibility, byte[] bytes, int expected)
            throws Exception {
        var r =
                mvc.perform(
                                MockMvcRequestBuilders.multipart("/api/media")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        name,
                                                        "application/octet-stream",
                                                        bytes))
                                        .param("visibility", visibility)
                                        .cookie(actor))
                        .andReturn();
        assertEquals(expected, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json.readTree(r.getResponse().getContentAsByteArray());
    }

    @Test
    void draftsPublishVersionConflictAndRestore() throws Exception {
        var draft = content("news", "hello", news("第一版"));
        long id = draft.path("id").asLong();
        assertEquals(0, result(200, "GET", "/public/content?kind=news", null, null).size());
        publish(draft);
        var update =
                Map.of(
                        "kind",
                        "news",
                        "slug",
                        "hello",
                        "sortOrder",
                        0,
                        "version",
                        1,
                        "data",
                        news("第二版"));
        var changed = result(200, "PUT", "/admin/content/" + id, admin, update);
        assertEquals(
                "第一版",
                result(200, "GET", "/public/content?kind=news", null, null)
                        .get(0)
                        .path("title")
                        .asText());
        result(409, "PUT", "/admin/content/" + id, admin, update);
        result(409, "POST", "/admin/content/" + id + "/publish", admin, Map.of("version", 1));
        publish(changed);
        var restored =
                result(
                        200,
                        "POST",
                        "/admin/content/" + id + "/restore",
                        admin,
                        Map.of("version", 2, "revision", 1));
        assertEquals(3, restored.path("version").asInt());
        assertEquals("第一版", restored.path("draft").path("title").asText());
        assertEquals(
                "第二版",
                result(200, "GET", "/public/content?kind=news", null, null)
                        .get(0)
                        .path("title")
                        .asText());
        publish(restored);
        result(200, "POST", "/admin/content/" + id + "/unpublish", admin, Map.of("version", 3));
        assertEquals(0, result(200, "GET", "/public/content?kind=news", null, null).size());
        assertEquals(
                3, result(200, "GET", "/admin/content/" + id + "/revisions", admin, null).size());
    }

    @Test
    void contentPermissionsLinksAndDraftImport() throws Exception {
        result(401, "GET", "/admin/content?kind=news", null, null);
        result(403, "GET", "/admin/content?kind=news", learner, null);
        result(403, "GET", "/admin/content?kind=news", session(user(Role.GOVERNMENT, null)), null);
        result(
                400,
                "POST",
                "/admin/content",
                admin,
                Map.of(
                        "kind",
                        "banner",
                        "slug",
                        "evil",
                        "sortOrder",
                        0,
                        "data",
                        Map.of("title", "bad", "image", "javascript:alert(1)")));
        result(
                400,
                "POST",
                "/admin/content",
                admin,
                Map.of(
                        "kind",
                        "page",
                        "slug",
                        "admin",
                        "sortOrder",
                        0,
                        "data",
                        Map.of("title", "bad", "path", "/admin")));
        assertTrue(
                result(200, "POST", "/admin/content/import", admin, Map.of())
                                .path("created")
                                .asInt()
                        > 30);
        assertEquals(
                0,
                result(200, "POST", "/admin/content/import", admin, Map.of())
                        .path("created")
                        .asInt());
        assertEquals(0, result(200, "GET", "/public/content?kind=course", null, null).size());
        result(200, "GET", "/admin/dashboard", admin, null);
        assertTrue(
                result(200, "GET", "/admin/events?search=save", admin, null).path("total").asInt()
                        > 0);
    }

    @Test
    void courseFilesAreProtectedAndPublicMetadataDoesNotLeakFiles() throws Exception {
        var asset = upload(admin, "lesson.txt", "learning", "lesson content".getBytes(), 200);
        String url = asset.path("url").asText();
        var course =
                content(
                        "course",
                        "python",
                        Map.of(
                                "title",
                                "Python",
                                "category",
                                "编程创造",
                                "chapters",
                                List.of(Map.of("title", "入门", "body", "学习正文", "attachment", url))));
        publish(course);
        long id = course.path("id").asLong();
        var publicData = result(200, "GET", "/public/content?kind=course", null, null).toString();
        assertFalse(publicData.contains(url));
        assertFalse(publicData.contains("学习正文"));
        result(401, "GET", url.substring(4), null, null);
        result(403, "GET", url.substring(4), ordinary, null);
        assertEquals(
                200, request("GET", url.substring(4), learner, null).getResponse().getStatus());
        result(403, "GET", "/learning/courses/" + id, ordinary, null);
        assertEquals(
                "学习正文",
                result(200, "GET", "/learning/courses/" + id, learner, null)
                        .path("chapters")
                        .get(0)
                        .path("body")
                        .asText());
        result(
                200,
                "POST",
                "/learning/courses/" + id + "/progress",
                learner,
                Map.of("completed", List.of(0), "favorite", true, "version", 1));
        assertEquals(
                1,
                result(200, "GET", "/learning/records", learner, null)
                        .path("items")
                        .get(0)
                        .path("completed")
                        .size());
        result(
                400,
                "POST",
                "/learning/courses/" + id + "/progress",
                learner,
                Map.of("completed", List.of(5), "version", 1));
        result(409, "DELETE", "/admin/media/" + asset.path("id").asLong(), admin, Map.of());
        result(200, "POST", "/admin/content/" + id + "/unpublish", admin, Map.of("version", 1));
        result(403, "GET", url.substring(4), learner, null);
    }

    @Test
    void chapterProgressSurvivesReorderingAndRejectsStaleCourseVersion() throws Exception {
        var course =
                content(
                        "course",
                        "stable-chapters",
                        Map.of(
                                "title",
                                "Stable course",
                                "category",
                                "编程创造",
                                "chapters",
                                List.of(Map.of("title", "First"), Map.of("title", "Second"))));
        publish(course);
        long id = course.path("id").asLong();
        result(
                200,
                "POST",
                "/learning/courses/" + id + "/progress",
                learner,
                Map.of("completed", List.of(0), "version", 1));
        var draft = course.path("draft");
        var reordered = json.createObjectNode();
        reordered.setAll((com.fasterxml.jackson.databind.node.ObjectNode) draft);
        var chapters = json.createArrayNode();
        chapters.add(draft.path("chapters").get(1));
        chapters.add(draft.path("chapters").get(0));
        reordered.set("chapters", chapters);
        var changed =
                result(
                        200,
                        "PUT",
                        "/admin/content/" + id,
                        admin,
                        Map.of(
                                "kind",
                                "course",
                                "slug",
                                "stable-chapters",
                                "sortOrder",
                                0,
                                "version",
                                1,
                                "data",
                                reordered));
        publish(changed);
        var progress = result(200, "GET", "/learning/courses/" + id + "/progress", learner, null);
        assertEquals(1, progress.path("completed").get(0).asInt());
        result(
                409,
                "POST",
                "/learning/courses/" + id + "/progress",
                learner,
                Map.of("completed", List.of(0), "version", 1));
        assertEquals(
                1,
                result(200, "GET", "/learning/courses/" + id + "/progress", learner, null)
                        .path("completed")
                        .get(0)
                        .asInt());
    }

    @Test
    void uploadValidationAndPrivateOwnership() throws Exception {
        upload(admin, "fake.png", "public", "not png".getBytes(), 400);
        upload(learner, "secret.txt", "public", "private".getBytes(), 403);
        upload(admin, "bad.svg", "public", "<svg/>".getBytes(), 400);
        var file = upload(learner, "secret.txt", "private", "private".getBytes(), 200);
        String url = file.path("url").asText().substring(4);
        result(401, "GET", url, null, null);
        result(403, "GET", url, session(user(Role.LEARNER, null)), null);
        assertEquals(200, request("GET", url, learner, null).getResponse().getStatus());
    }

    @Test
    void teachingScopeSubmissionReviewAndReturn() throws Exception {
        long principal = user(Role.PRINCIPAL, null),
                teacher = user(Role.TEACHER, principal),
                student = user(Role.LEARNER, teacher);
        long otherPrincipal = user(Role.PRINCIPAL, null),
                otherTeacher = user(Role.TEACHER, otherPrincipal),
                otherStudent = user(Role.LEARNER, otherTeacher);
        Cookie t = session(teacher),
                s = session(student),
                p = session(principal),
                other = session(otherTeacher);
        result(
                403,
                "POST",
                "/teaching/tasks",
                t,
                Map.of("title", "task", "description", "要求", "studentIds", List.of(otherStudent)));
        var task =
                result(
                        200,
                        "POST",
                        "/teaching/tasks",
                        t,
                        Map.of(
                                "title",
                                "task",
                                "description",
                                "要求",
                                "studentIds",
                                List.of(student)));
        long id = task.path("id").asLong();
        result(403, "GET", "/teaching/tasks/" + id + "/submissions", other, null);
        result(
                404,
                "POST",
                "/learning/tasks/" + id + "/submit",
                session(otherStudent),
                Map.of("answer", "越权"));
        var file = upload(s, "answer.txt", "private", "my answer".getBytes(), 200);
        result(
                200,
                "POST",
                "/learning/tasks/" + id + "/submit",
                s,
                Map.of("answer", "我的答案", "attachmentId", file.path("id").asLong()));
        assertEquals(
                200,
                request("GET", file.path("url").asText().substring(4), t, null)
                        .getResponse()
                        .getStatus());
        result(403, "GET", file.path("url").asText().substring(4), other, null);
        var submission =
                result(200, "GET", "/teaching/tasks/" + id + "/submissions", p, null)
                        .path("items")
                        .get(0);
        long sub = submission.path("id").asLong();
        result(
                403,
                "POST",
                "/teaching/submissions/" + sub + "/review",
                other,
                Map.of("action", "review", "score", 90));
        result(
                200,
                "POST",
                "/teaching/submissions/" + sub + "/review",
                t,
                Map.of(
                        "action",
                        "review",
                        "score",
                        92,
                        "feedback",
                        "清楚",
                        "version",
                        submission.path("version").asLong()));
        result(409, "POST", "/learning/tasks/" + id + "/submit", s, Map.of("answer", "修改"));
        result(
                200,
                "POST",
                "/teaching/submissions/" + sub + "/review",
                p,
                Map.of(
                        "action",
                        "return",
                        "feedback",
                        "补充步骤",
                        "version",
                        submission.path("version").asLong() + 1));
        result(200, "POST", "/learning/tasks/" + id + "/submit", s, Map.of("answer", "补充后的答案"));
        result(
                409,
                "POST",
                "/teaching/submissions/" + sub + "/review",
                t,
                Map.of(
                        "action",
                        "review",
                        "score",
                        90,
                        "version",
                        submission.path("version").asLong() + 1));
        result(
                200,
                "PUT",
                "/teaching/tasks/" + id,
                t,
                Map.of("title", "task", "description", "要求", "due", "", "active", false));
        result(409, "POST", "/learning/tasks/" + id + "/submit", s, Map.of("answer", "再修改"));
    }

    @Test
    void worksRequireReviewAndEditingResetsPublication() throws Exception {
        var input =
                Map.of(
                        "title",
                        "我的作品",
                        "type",
                        "Python",
                        "source",
                        "print('hello')",
                        "description",
                        "说明");
        var work = result(200, "POST", "/learning/works", learner, input);
        long id = work.path("id").asLong();
        assertEquals(0, result(200, "GET", "/public/works", null, null).path("total").asInt());
        result(
                403,
                "POST",
                "/admin/works/" + id + "/review",
                learner,
                Map.of("status", "published", "recommended", true, "version", 1));
        result(
                200,
                "POST",
                "/admin/works/" + id + "/review",
                admin,
                Map.of("status", "published", "recommended", true, "version", 1));
        var publicWork = result(200, "GET", "/public/works", null, null).path("items").get(0);
        assertFalse(publicWork.has("source"));
        assertTrue(publicWork.path("recommended").asBoolean());
        result(403, "PUT", "/learning/works/" + id, session(user(Role.LEARNER, null)), input);
        var edited = new HashMap<String, Object>(input);
        edited.put("version", 2);
        result(200, "PUT", "/learning/works/" + id, learner, edited);
        result(
                409,
                "POST",
                "/admin/works/" + id + "/review",
                admin,
                Map.of("status", "published", "recommended", true, "version", 2));
        assertEquals(0, result(200, "GET", "/public/works", null, null).path("total").asInt());
    }

    @Test
    void manualOrdersUsePriceSnapshotAndConfirmExactlyOnce() throws Exception {
        var product =
                content(
                        "product",
                        "learning-access",
                        Map.of("title", "学习权益", "description", "全站学习", "priceFen", 12345));
        publish(product);
        var order =
                result(
                        200,
                        "POST",
                        "/orders",
                        ordinary,
                        Map.of("productId", product.path("id").asLong(), "amountFen", 1));
        long id = order.path("id").asLong();
        assertEquals(12345, order.path("amount_fen").asInt());
        result(409, "POST", "/orders", ordinary, Map.of("productId", product.path("id").asLong()));
        result(403, "POST", "/orders/" + id + "/submit", learner, Map.of("reference", "PAY-001"));
        result(200, "POST", "/orders/" + id + "/submit", ordinary, Map.of("reference", "PAY-001"));
        result(403, "POST", "/orders/" + id + "/confirm", ordinary, Map.of("reference", "PAY-001"));
        result(200, "POST", "/orders/" + id + "/confirm", admin, Map.of("reference", "PAY-001"));
        assertEquals(Role.LEARNER, users.find(ordinaryId).role());
        result(409, "POST", "/orders/" + id + "/confirm", admin, Map.of("reference", "PAY-001"));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM purchases WHERE user_id=?",
                        Integer.class,
                        ordinaryId));
        result(200, "POST", "/orders/" + id + "/refund", admin, Map.of("note", "已通过原交易渠道完成人工退款"));
        assertEquals(Role.LEARNER, users.find(ordinaryId).role());
        assertEquals(1, result(200, "GET", "/orders", ordinary, null).path("total").asInt());
    }

    @Test
    void cadParametersAndDeletionAreValidatedAndScoped() throws Exception {
        var shape =
                Map.of(
                        "type",
                        "box",
                        "x",
                        10,
                        "y",
                        10,
                        "z",
                        0,
                        "width",
                        20,
                        "height",
                        20,
                        "depth",
                        20,
                        "rotation",
                        0,
                        "color",
                        "#347db5");
        var input =
                Map.of(
                        "title",
                        "三维模型",
                        "type",
                        "CAD",
                        "source",
                        json.writeValueAsString(List.of(shape)));
        var work = result(200, "POST", "/learning/works", learner, input);
        long id = work.path("id").asLong();
        assertTrue(
                result(200, "GET", "/learning/works/" + id, learner, null)
                        .path("source")
                        .asText()
                        .contains("box"));
        result(
                400,
                "POST",
                "/learning/works",
                learner,
                Map.of("title", "bad", "type", "CAD", "source", "{}"));
        var invalid = new HashMap<String, Object>(shape);
        invalid.put("width", -1);
        result(
                400,
                "POST",
                "/learning/works",
                learner,
                Map.of(
                        "title",
                        "bad",
                        "type",
                        "CAD",
                        "source",
                        json.writeValueAsString(List.of(invalid))));
        result(
                403,
                "DELETE",
                "/learning/works/" + id,
                session(user(Role.LEARNER, null)),
                Map.of("version", 1));
        result(409, "DELETE", "/learning/works/" + id, learner, Map.of("version", 2));
        result(200, "DELETE", "/learning/works/" + id, learner, Map.of("version", 1));
        result(404, "GET", "/learning/works/" + id, learner, null);
        var draft = content("news", "delete-me", news("草稿"));
        result(403, "DELETE", "/admin/content/" + draft.path("id"), learner, Map.of("version", 1));
        result(200, "DELETE", "/admin/content/" + draft.path("id"), admin, Map.of("version", 1));
        result(404, "GET", "/admin/content/" + draft.path("id"), admin, null);
        var published = content("news", "keep-history", news("已发布内容"));
        publish(published);
        result(
                409,
                "DELETE",
                "/admin/content/" + published.path("id"),
                admin,
                Map.of("version", 1));
    }

    @Test
    void unconfiguredAiIsExplicitAndNeverReturnsCannedAnswer() throws Exception {
        assertFalse(
                result(200, "GET", "/public/ai-status", null, null).path("configured").asBoolean());
        result(503, "POST", "/learning/assistant", learner, Map.of("prompt", "Python 是什么"));
        result(403, "GET", "/admin/ai", ordinary, null);
        assertEquals(
                "未配置", result(200, "GET", "/admin/ai", admin, null).path("credential").asText());
    }
}
