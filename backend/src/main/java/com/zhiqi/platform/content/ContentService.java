package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhiqi.platform.common.OperationLocks;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class ContentService {
    private static final Set<String> KINDS =
            Set.of(
                    "news",
                    "page",
                    "banner",
                    "section",
                    "course",
                    "product",
                    "settings",
                    "organization");
    private final PlatformStore db;
    private final PlatformAccess access;
    private final OperationLocks locks;

    public ContentService(PlatformStore db, PlatformAccess access, OperationLocks locks) {
        this.db = db;
        this.access = access;
        this.locks = locks;
    }

    public void kind(String kind) {
        check(KINDS.contains(kind), 400, "不支持的内容类型");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object importDrafts(long actor) {
        access.admin(actor);
        locks.acquire("content-import");
        int created = 0;
        try (var stream =
                new org.springframework.core.io.ClassPathResource("content-seeds.json")
                        .getInputStream()) {
            for (var seed : db.json().readTree(stream)) {
                String type = seed.path("kind").asText(), slug = seed.path("slug").asText();
                if (db.count(
                                "SELECT COUNT(*) FROM site_content WHERE kind=? AND slug=?",
                                type,
                                slug)
                        == 0) {
                    if (type.equals("settings")
                            && db.count("SELECT COUNT(*) FROM site_content WHERE kind='settings'")
                                    > 0) continue;
                    save(actor, null, seed);
                    created++;
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return Map.of("created", created);
    }

    public Map<String, Object> list(long actor, String kind, String search, int page, int size) {
        access.admin(actor);
        kind(kind);
        PlatformStore.page(page, size);
        check(search.length() <= 100, 400, "搜索过长");
        String where = " WHERE kind=? AND LOWER(title) LIKE ?";
        String term =
                "%"
                        + search.toLowerCase(Locale.ROOT)
                                .replace("!", "!!")
                                .replace("%", "!%")
                                .replace("_", "!_")
                        + "%";
        where += " ESCAPE '!'";
        return Map.of(
                "items",
                db.rows(
                        "SELECT"
                            + " id,kind,slug,title,version,published_version,live,sort_order,updated_at"
                            + " FROM site_content"
                                + where
                                + " ORDER BY sort_order,id DESC LIMIT ? OFFSET ?",
                        kind,
                        term,
                        size,
                        (page - 1) * size),
                "total",
                db.count("SELECT COUNT(*) FROM site_content" + where, kind, term),
                "page",
                page,
                "pageSize",
                size);
    }

    public Map<String, Object> detail(long actor, long id) {
        access.admin(actor);
        var row = db.one("SELECT * FROM site_content WHERE id=?", id);
        row.put("draft", db.parse(row.remove("draft_data")));
        Object published = row.remove("published_data");
        row.put("published", published == null ? null : db.parse(published));
        return row;
    }

    public static void safeUrl(String value) {
        if (value.isEmpty()) return;
        check(
                value.matches("/api/media/[0-9]+")
                        || value.matches("/(?!/)[A-Za-z0-9/_?=&#.%+\\-]*"),
                400,
                "请使用站内链接或已上传素材地址");
        check(
                !value.contains("..")
                        && !value.contains("\\")
                        && !value.toLowerCase(Locale.ROOT).contains("%2e"),
                400,
                "链接不合法");
    }

    private ObjectNode validate(String kind, JsonNode raw) {
        check(raw != null && raw.isObject(), 400, "内容必须为对象");
        ObjectNode data = ((ObjectNode) raw).deepCopy();
        check(db.encode(data).length() <= 500000, 400, "内容过大");
        data.put("title", text(data, "title", 200, true));
        for (String field : List.of("summary", "excerpt", "description"))
            if (data.has(field)) data.put(field, text(data, field, 2000, false));
        for (String field : List.of("body", "overview"))
            if (data.has(field)) data.put(field, text(data, field, 100000, false));
        for (String field : List.of("cover", "image", "logo", "to"))
            if (data.has(field)) safeUrl(text(data, field, 500, false));
        if (kind.equals("page")) {
            String path = text(data, "path", 160, true);
            check(path.matches("/[a-z0-9/-]+"), 400, "页面路径不合法");
            check(
                    !path.startsWith("/admin")
                            && !path.startsWith("/learn")
                            && !Set.of(
                                            "/login",
                                            "/users",
                                            "/government",
                                            "/account",
                                            "/tasks",
                                            "/assignments",
                                            "/my-works",
                                            "/create",
                                            "/assistant",
                                            "/orders",
                                            "/shop",
                                            "/courses",
                                            "/news",
                                            "/works")
                                    .contains(path),
                    400,
                    "此路径由业务功能使用，请维护对应业务模块");
        }
        if (kind.equals("news")) {
            check(
                    Set.of("中心新闻", "行业动态", "相关政策", "通知公告")
                            .contains(text(data, "category", 40, true)),
                    400,
                    "请选择有效资讯分类");
            String date = text(data, "date", 10, false);
            if (date.isEmpty())
                data.put("date", LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString());
            else
                try {
                    LocalDate.parse(date);
                } catch (Exception e) {
                    throw new com.zhiqi.platform.common.ApiException(400, "日期格式应为 yyyy-MM-dd");
                }
        }
        if (kind.equals("banner")) check(!text(data, "image", 500, true).isEmpty(), 400, "请上传轮播图片");
        if (kind.equals("section")) {
            check(
                    Set.of("courses", "products", "competitions", "teachers", "study-tours")
                            .contains(text(data, "key", 40, true)),
                    400,
                    "请选择首页栏目");
            check(data.path("visible").isBoolean(), 400, "栏目显示必须为布尔值");
        }
        if (kind.equals("course")) {
            check(
                    Set.of("人工智能", "编程创造", "机器人", "创意设计")
                            .contains(text(data, "category", 40, true)),
                    400,
                    "课程分类不合法");
            var chapters = data.get("chapters");
            check(
                    chapters != null && chapters.isArray() && chapters.size() <= 100,
                    400,
                    "章节必须是数组且不超过 100 节");
            for (var chapter : chapters) {
                check(chapter.isObject(), 400, "章节格式不合法");
                text(chapter, "title", 200, true);
                text(chapter, "body", 50000, false);
                for (String f : List.of("video", "attachment"))
                    safeUrl(text(chapter, f, 500, false));
                String chapterKey = text(chapter, "key", 40, false);
                if (chapterKey.isEmpty())
                    ((ObjectNode) chapter).put("key", UUID.randomUUID().toString());
                else check(chapterKey.matches("[a-zA-Z0-9_-]+"), 400, "章节标识不合法");
            }
            Set<String> keys = new HashSet<>();
            for (var chapter : chapters)
                check(keys.add(chapter.path("key").asText()), 400, "章节标识不能重复");
        }
        if (kind.equals("product")) {
            number(data, "priceFen", 0, 100000000);
            text(data, "description", 2000, true);
        }
        if (kind.equals("organization")) {
            long principal = number(data, "principalId", 1, Long.MAX_VALUE);
            check(
                    access.user(principal).role() == com.zhiqi.platform.user.Role.PRINCIPAL,
                    400,
                    "请选择有效校长账号作为机构负责人");
            text(data, "description", 2000, true);
            text(data, "address", 300, false);
            text(data, "contact", 300, false);
        }
        if (kind.equals("settings")) {
            // Settings are public; credentials are deliberately not part of this model.
            var clean = db.json().createObjectNode();
            clean.put("title", data.path("title").asText());
            for (String f :
                    List.of(
                            "name",
                            "operator",
                            "phone",
                            "email",
                            "address",
                            "icp",
                            "policeRecord",
                            "logo",
                            "motto")) clean.put(f, text(data, f, 300, false));
            safeUrl(clean.path("logo").asText());
            String email = clean.path("email").asText();
            check(
                    email.isEmpty() || email.matches("[^\\s@<>]+@[^\\s@<>]+\\.[^\\s@<>]+"),
                    400,
                    "邮箱格式不合法");
            return clean;
        }
        return data;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> save(long actor, Long id, JsonNode input) {
        access.admin(actor);
        String kind = text(input, "kind", 30, true);
        kind(kind);
        String slug = text(input, "slug", 160, true);
        check(slug.matches("[a-z0-9][a-z0-9/_-]*"), 400, "标识只能包含小写字母、数字、短横线、下划线或斜线");
        ObjectNode data = validate(kind, input.get("data"));
        if (kind.equals("settings")) check(slug.equals("site"), 400, "网站设置标识固定为 site");
        if (kind.equals("section"))
            check(
                    slug.equals(data.path("key").asText()),
                    400,
                    "栏目标识必须与选中的栏目一致（courses/products/competitions/teachers/study-tours）");
        int sort = (int) number(input, "sortOrder", 0, 100000);
        long version = 1;
        locks.acquire("content-slug:" + kind + ":" + slug);
        if (id == null) {
            check(
                    db.count(
                                    "SELECT COUNT(*) FROM site_content WHERE kind=? AND slug=?",
                                    kind,
                                    slug)
                            == 0,
                    409,
                    "内容标识已存在");
            if (kind.equals("settings"))
                check(
                        db.count("SELECT COUNT(*) FROM site_content WHERE kind='settings'") == 0,
                        409,
                        "网站设置已存在，请编辑已有设置");
            if (kind.equals("page"))
                check(
                        db.count(
                                        "SELECT COUNT(*) FROM site_content WHERE kind='page' AND"
                                                + " slug=?",
                                        slug)
                                == 0,
                        409,
                        "页面已存在");
            id =
                    db.insert(
                            "INSERT INTO"
                                + " site_content(kind,slug,title,draft_data,version,sort_order,created_by,updated_by)"
                                + " VALUES(?,?,?,?,?,?,?,?)",
                            kind,
                            slug,
                            data.path("title").asText(),
                            db.encode(data),
                            version,
                            sort,
                            actor,
                            actor);
        } else {
            locks.acquire("content:" + id);
            var row = db.one("SELECT * FROM site_content WHERE id=?", id);
            check(
                    row.get("kind").equals(kind) && row.get("slug").equals(slug),
                    400,
                    "保存后不能修改内容类型和标识");
            check(
                    number(input, "version", 1, Long.MAX_VALUE) == id(row, "version"),
                    409,
                    "内容已被其他人修改，请刷新后重试");
            version = id(row, "version") + 1;
            db.jdbc()
                    .update(
                            "UPDATE site_content SET"
                                + " title=?,draft_data=?,version=?,sort_order=?,updated_by=?,updated_at=CURRENT_TIMESTAMP"
                                + " WHERE id=?",
                            data.path("title").asText(),
                            db.encode(data),
                            version,
                            sort,
                            actor,
                            id);
        }
        db.jdbc()
                .update(
                        "INSERT INTO content_revisions(content_id,version,data_json,actor_id)"
                                + " VALUES(?,?,?,?)",
                        id,
                        version,
                        db.encode(data),
                        actor);
        db.log(actor, "save-draft", kind, id, data.path("title").asText());
        return detail(actor, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> action(
            long actor, long id, String action, long expectedVersion, Long revision) {
        access.admin(actor);
        locks.acquire("content:" + id);
        var row = db.one("SELECT * FROM site_content WHERE id=?", id);
        check(expectedVersion == id(row, "version"), 409, "内容版本已变化，请刷新");
        if (action.equals("publish")) {
            ObjectNode data = validate((String) row.get("kind"), db.parse(row.get("draft_data")));
            if (row.get("kind").equals("page"))
                check(
                        row.get("slug").equals(data.path("path").asText().substring(1)),
                        400,
                        "页面标识必须与页面路径一致");
            validateAssets(data);
            db.jdbc()
                    .update(
                            "UPDATE site_content SET"
                                + " published_data=draft_data,published_version=version,published_sort_order=sort_order,live=TRUE,updated_at=CURRENT_TIMESTAMP"
                                + " WHERE id=?",
                            id);
        } else if (action.equals("unpublish"))
            db.jdbc()
                    .update(
                            "UPDATE site_content SET live=FALSE,updated_at=CURRENT_TIMESTAMP WHERE"
                                    + " id=?",
                            id);
        else if (action.equals("restore")) {
            check(revision != null, 400, "请选择历史版本");
            var old =
                    db.one(
                            "SELECT * FROM content_revisions WHERE content_id=? AND version=?",
                            id,
                            revision);
            var restored = db.json().createObjectNode();
            restored.put("kind", (String) row.get("kind"));
            restored.put("slug", (String) row.get("slug"));
            restored.put("sortOrder", id(row, "sort_order"));
            restored.put("version", expectedVersion);
            restored.set("data", db.parse(old.get("data_json")));
            return save(actor, id, restored);
        } else check(false, 400, "操作不合法");
        db.log(actor, action, (String) row.get("kind"), id, (String) row.get("title"));
        return detail(actor, id);
    }

    private void validateAssets(JsonNode data) {
        if (data.isObject())
            data.fields()
                    .forEachRemaining(
                            e -> {
                                if (Set.of("cover", "image", "logo", "video", "attachment")
                                                .contains(e.getKey())
                                        && e.getValue().isTextual()) {
                                    String url = e.getValue().asText();
                                    if (!url.isEmpty()) {
                                        check(
                                                url.matches("/api/media/[0-9]+"),
                                                400,
                                                "图片和课程文件必须从素材库选择");
                                        var media =
                                                db.one(
                                                        "SELECT * FROM media_assets WHERE id=?",
                                                        Long.parseLong(
                                                                url.substring(
                                                                        url.lastIndexOf('/') + 1)));
                                        boolean courseFile =
                                                Set.of("video", "attachment").contains(e.getKey());
                                        check(
                                                media.get("visibility")
                                                        .equals(courseFile ? "learning" : "public"),
                                                400,
                                                courseFile ? "课程文件请选择学习资源素材" : "封面和图片请选择公开素材");
                                        if (Set.of("cover", "image", "logo").contains(e.getKey()))
                                            check(
                                                    ((String) media.get("mime_type"))
                                                            .startsWith("image/"),
                                                    400,
                                                    "请使用图片素材");
                                        if (e.getKey().equals("video"))
                                            check(
                                                    ((String) media.get("mime_type"))
                                                            .startsWith("video/"),
                                                    400,
                                                    "视频字段请选择视频素材");
                                    }
                                } else validateAssets(e.getValue());
                            });
        else if (data.isArray()) data.forEach(this::validateAssets);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object deleteDraft(long actor, long id, long version) {
        access.admin(actor);
        locks.acquire("content:" + id);
        var row = db.one("SELECT version,published_version,live FROM site_content WHERE id=?", id);
        check(id(row, "version") == version, 409, "内容已更新，请重新加载");
        check(
                id(row, "published_version") == 0 && !Boolean.TRUE.equals(row.get("live")),
                409,
                "已发布过的内容请下架，保留历史记录");
        db.jdbc().update("DELETE FROM content_revisions WHERE content_id=?", id);
        db.jdbc().update("DELETE FROM site_content WHERE id=?", id);
        db.log(actor, "delete-draft", "content", id, "");
        return Map.of("success", true);
    }

    public List<Map<String, Object>> revisions(long actor, long id) {
        access.admin(actor);
        db.one("SELECT id FROM site_content WHERE id=?", id);
        return db.rows(
                "SELECT r.version,r.actor_id,u.name AS actor_name,r.created_at FROM"
                        + " content_revisions r LEFT JOIN users u ON u.id=r.actor_id WHERE"
                        + " r.content_id=? ORDER BY r.version DESC",
                id);
    }

    public List<ObjectNode> published(String kind) {
        kind(kind);
        return db
                .rows(
                        "SELECT id,published_data FROM site_content WHERE kind=? AND live=TRUE"
                                + " ORDER BY published_sort_order,id DESC",
                        kind)
                .stream()
                .map(
                        row -> {
                            ObjectNode data = db.parse(row.get("published_data"));
                            data.put("id", id(row, "id"));
                            if (kind.equals("organization")) data.remove("principalId");
                            if (kind.equals("course")) {
                                var chapters = db.json().createArrayNode();
                                data.path("chapters")
                                        .forEach(c -> chapters.add(c.path("title").asText()));
                                data.set("chapters", chapters);
                                data.put("lessons", chapters.size());
                            }
                            return data;
                        })
                .toList();
    }

    public ObjectNode course(long actor, long id) {
        access.learner(actor);
        var row =
                db.one(
                        "SELECT published_data,published_version FROM site_content WHERE id=? AND"
                                + " kind='course' AND live=TRUE",
                        id);
        ObjectNode data = db.parse(row.get("published_data"));
        data.put("id", id);
        data.put("version", id(row, "published_version"));
        return data;
    }
}
