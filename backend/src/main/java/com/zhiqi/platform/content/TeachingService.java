package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.common.OperationLocks;
import com.zhiqi.platform.user.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.time.*;
import java.util.*;

@Service
public class TeachingService {
    private final PlatformStore db;
    private final PlatformAccess access;
    private final ContentService content;
    private final MediaService media;
    private final OperationLocks locks;

    public TeachingService(
            PlatformStore db,
            PlatformAccess access,
            ContentService content,
            MediaService media,
            OperationLocks locks) {
        this.db = db;
        this.access = access;
        this.content = content;
        this.media = media;
        this.locks = locks;
    }

    private String scope(PlatformUser actor, String alias) {
        if (actor.role() == Role.ADMIN) return "1=1";
        if (actor.role() == Role.PRINCIPAL)
            return "("
                    + alias
                    + ".owner_id="
                    + actor.id()
                    + " OR "
                    + alias
                    + ".owner_id IN (SELECT id FROM users WHERE parent_id="
                    + actor.id()
                    + " AND role='teacher'))";
        return alias + ".owner_id=" + actor.id();
    }

    public Map<String, Object> students(long actor, String search, int page, int size) {
        var u = access.manager(actor);
        PlatformStore.page(page, size);
        check(search.length() <= 100, 400, "搜索内容过长");
        String where =
                " WHERE u.role='learner' AND u.active=TRUE AND (p.id IS NULL OR p.active=TRUE) AND"
                        + " (g.id IS NULL OR g.active=TRUE) AND (LOCATE(?,u.name)>0 OR"
                        + " LOCATE(?,u.phone)>0)";
        if (u.role() == Role.TEACHER) where += " AND u.parent_id=" + actor;
        if (u.role() == Role.PRINCIPAL) where += " AND p.parent_id=" + actor;
        String from =
                " FROM users u LEFT JOIN users p ON p.id=u.parent_id LEFT JOIN users g ON"
                        + " g.id=p.parent_id";
        return Map.of(
                "items",
                db.rows(
                        "SELECT u.id,u.name,u.phone,p.name AS teacher_name"
                                + from
                                + where
                                + " ORDER BY u.id DESC LIMIT ? OFFSET ?",
                        search,
                        search,
                        size,
                        (page - 1) * size),
                "total",
                db.count("SELECT COUNT(*)" + from + where, search, search));
    }

    public Map<String, Object> tasks(long actor, int page, int size) {
        var u = access.manager(actor);
        PlatformStore.page(page, size);
        String where = " WHERE " + scope(u, "t");
        return Map.of(
                "items",
                db.rows(
                        "SELECT t.*,u.name AS owner_name,(SELECT COUNT(*) FROM task_submissions s"
                            + " WHERE s.task_id=t.id) AS assigned_count,(SELECT COUNT(*) FROM"
                            + " task_submissions s WHERE s.task_id=t.id AND s.status='submitted')"
                            + " AS pending_count,(SELECT COUNT(*) FROM task_submissions s WHERE"
                            + " s.task_id=t.id AND s.status='reviewed') AS reviewed_count FROM"
                            + " teaching_tasks t JOIN users u ON u.id=t.owner_id"
                                + where
                                + " ORDER BY t.id DESC LIMIT ? OFFSET ?",
                        size,
                        (page - 1) * size),
                "total",
                db.count("SELECT COUNT(*) FROM teaching_tasks t" + where));
    }

    private Map<String, Object> managedTask(long actor, long task) {
        var user = access.manager(actor);
        var row = db.one("SELECT * FROM teaching_tasks WHERE id=?", task);
        check(
                id(row, "owner_id") == actor || access.manages(user, id(row, "owner_id")),
                403,
                "无权管理该任务");
        return row;
    }

    private String due(JsonNode input) {
        String value = text(input, "due", 10, false);
        if (!value.isEmpty())
            try {
                LocalDate.parse(value);
            } catch (Exception e) {
                throw new com.zhiqi.platform.common.ApiException(400, "截止日期格式不合法");
            }
        return value;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createTask(long actor, JsonNode input) {
        var user = access.manager(actor);
        var assigned = input.get("studentIds");
        check(
                assigned != null
                        && assigned.isArray()
                        && !assigned.isEmpty()
                        && assigned.size() <= 500,
                400,
                "请选择 1 至 500 名学生");
        Set<Long> ids = new LinkedHashSet<>();
        for (var id : assigned) {
            check(id.isIntegralNumber() && id.canConvertToLong(), 400, "学生编号不合法");
            access.student(user, id.asLong());
            ids.add(id.asLong());
        }
        Long course =
                input.hasNonNull("courseId") ? number(input, "courseId", 1, Long.MAX_VALUE) : null;
        if (course != null) content.course(actor, course);
        long id =
                db.insert(
                        "INSERT INTO teaching_tasks(owner_id,course_id,title,description,due_at)"
                                + " VALUES(?,?,?,?,?)",
                        actor,
                        course,
                        text(input, "title", 200, true),
                        text(input, "description", 8000, true),
                        due(input));
        for (Long student : ids)
            db.jdbc()
                    .update(
                            "INSERT INTO task_submissions(task_id,student_id) VALUES(?,?)",
                            id,
                            student);
        db.log(actor, "create-task", "task", id, text(input, "title", 200, true));
        return db.one("SELECT * FROM teaching_tasks WHERE id=?", id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object updateTask(long actor, long id, JsonNode input) {
        locks.acquire("task:" + id);
        managedTask(actor, id);
        check(input.path("active").isBoolean(), 400, "active 必须为布尔值");
        db.jdbc()
                .update(
                        "UPDATE teaching_tasks SET title=?,description=?,due_at=?,active=? WHERE"
                                + " id=?",
                        text(input, "title", 200, true),
                        text(input, "description", 8000, true),
                        due(input),
                        input.path("active").asBoolean(),
                        id);
        db.log(actor, "update-task", "task", id, text(input, "title", 200, true));
        return db.one("SELECT * FROM teaching_tasks WHERE id=?", id);
    }

    public Object submissions(long actor, long task, int page, int size) {
        managedTask(actor, task);
        PlatformStore.page(page, size);
        return Map.of(
                "items",
                db.rows(
                        "SELECT s.*,u.name AS student_name,u.phone AS student_phone FROM"
                                + " task_submissions s JOIN users u ON u.id=s.student_id WHERE"
                                + " s.task_id=? ORDER BY s.id LIMIT ? OFFSET ?",
                        task,
                        size,
                        (page - 1) * size),
                "total",
                db.count("SELECT COUNT(*) FROM task_submissions WHERE task_id=?", task));
    }

    public List<Map<String, Object>> mine(long actor) {
        access.learner(actor);
        return db.rows(
                "SELECT t.id,t.title,t.description,t.due_at,t.active,t.course_id,c.title AS"
                    + " course,u.name AS teacher,s.id AS"
                    + " submission_id,s.status,s.answer,s.attachment_id,s.score,s.feedback,s.submitted_at"
                    + " FROM task_submissions s JOIN teaching_tasks t ON t.id=s.task_id JOIN users"
                    + " u ON u.id=t.owner_id LEFT JOIN site_content c ON c.id=t.course_id WHERE"
                    + " s.student_id=? ORDER BY t.id DESC",
                actor);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object submit(long actor, long task, JsonNode input) {
        access.learner(actor);
        locks.acquire("task:" + task);
        var target = db.one("SELECT * FROM teaching_tasks WHERE id=?", task);
        var row =
                db.one(
                        "SELECT * FROM task_submissions WHERE task_id=? AND student_id=?",
                        task,
                        actor);
        check(Boolean.TRUE.equals(target.get("active")), 409, "任务已关闭");
        String deadline = (String) target.get("due_at");
        check(
                deadline.isEmpty()
                        || !LocalDate.now(ZoneId.of("Asia/Shanghai"))
                                .isAfter(LocalDate.parse(deadline)),
                409,
                "任务已过截止日期，请联系老师延长");
        check(!row.get("status").equals("reviewed"), 409, "作业已批阅；老师退回后才能重新提交");
        String answer = text(input, "answer", 10000, false);
        Long attachment =
                input.hasNonNull("attachmentId")
                        ? number(input, "attachmentId", 1, Long.MAX_VALUE)
                        : null;
        check(!answer.isEmpty() || attachment != null, 400, "请填写作业内容或上传附件");
        if (attachment != null) media.checkPrivateOwner(actor, attachment);
        db.jdbc()
                .update(
                        "UPDATE task_submissions SET"
                            + " answer=?,attachment_id=?,status='submitted',score=NULL,feedback=NULL,version=version+1,submitted_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP"
                            + " WHERE id=?",
                        answer,
                        attachment,
                        id(row, "id"));
        db.log(actor, "submit", "task", task, "");
        return Map.of("success", true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object review(long actor, long submission, JsonNode input) {
        var row = db.one("SELECT * FROM task_submissions WHERE id=?", submission);
        long task = id(row, "task_id");
        locks.acquire("task:" + task);
        managedTask(actor, task);
        row = db.one("SELECT * FROM task_submissions WHERE id=?", submission);
        check(
                number(input, "version", 1, Long.MAX_VALUE) == id(row, "version"),
                409,
                "作业已更新，请重新查看提交内容后批阅");
        String action = text(input, "action", 20, true);
        check(Set.of("review", "return").contains(action), 400, "批阅操作不合法");
        check(Set.of("submitted", "reviewed").contains(row.get("status")), 409, "学生尚未提交作业");
        Integer score = action.equals("review") ? (int) number(input, "score", 0, 100) : null;
        String feedback = text(input, "feedback", 2000, action.equals("return"));
        db.jdbc()
                .update(
                        "UPDATE task_submissions SET"
                            + " status=?,score=?,feedback=?,reviewed_by=?,version=version+1,reviewed_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP"
                            + " WHERE id=?",
                        action.equals("review") ? "reviewed" : "returned",
                        score,
                        feedback,
                        actor,
                        submission);
        db.log(actor, action, "submission", submission, feedback);
        return Map.of("success", true);
    }

    public Object records(long actor, boolean management, int page, int size) {
        return records(actor, management, page, size, false);
    }

    public Object records(long actor, boolean management, int page, int size, boolean favorite) {
        var u = management ? access.manager(actor) : access.learner(actor);
        PlatformStore.page(page, size);
        String where = " WHERE r.user_id=" + actor;
        if (management) {
            where = " WHERE 1=1";
            if (u.role() == Role.TEACHER) where += " AND u.parent_id=" + actor;
            if (u.role() == Role.PRINCIPAL)
                where +=
                        " AND u.parent_id IN (SELECT id FROM users WHERE parent_id="
                                + actor
                                + " AND role='teacher')";
        }
        if (favorite) where += " AND r.favorite=TRUE";
        String from =
                " FROM learning_records r JOIN users u ON u.id=r.user_id JOIN site_content c ON"
                        + " c.id=r.course_id";
        var items =
                db.rows(
                        "SELECT r.*,u.name AS student_name,c.published_data,c.live AS course_live"
                                + from
                                + where
                                + " ORDER BY r.updated_at DESC LIMIT ? OFFSET ?",
                        size,
                        (page - 1) * size);
        items.forEach(
                r -> {
                    var published = db.parse(r.remove("published_data"));
                    r.put("course_title", published.path("title").asText());
                    r.put("completed", completedIndices(r.remove("completed_json"), published));
                    r.put("chapter_count", published.path("chapters").size());
                });
        return Map.of("items", items, "total", db.count("SELECT COUNT(*)" + from + where));
    }

    private List<Integer> completedIndices(Object raw, JsonNode course) {
        try {
            Set<String> keys = new HashSet<>();
            db.json().readTree(String.valueOf(raw)).forEach(n -> keys.add(n.asText()));
            var indices = new ArrayList<Integer>();
            for (int i = 0; i < course.path("chapters").size(); i++)
                if (keys.contains(course.path("chapters").get(i).path("key").asText()))
                    indices.add(i);
            return indices;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Object record(long actor, long course) {
        var data = content.course(actor, course);
        var rows =
                db.rows(
                        "SELECT completed_json,favorite FROM learning_records WHERE user_id=? AND"
                                + " course_id=?",
                        actor,
                        course);
        if (rows.isEmpty()) return Map.of("completed", List.of(), "favorite", false);
        var row = rows.get(0);
        return Map.of(
                "completed",
                completedIndices(row.get("completed_json"), data),
                "favorite",
                row.get("favorite"));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object progress(long actor, long course, JsonNode input) {
        var data = content.course(actor, course);
        locks.acquire("progress:" + actor + ":" + course);
        var existing =
                db.rows(
                        "SELECT * FROM learning_records WHERE user_id=? AND course_id=?",
                        actor,
                        course);
        if (existing.isEmpty())
            db.jdbc()
                    .update(
                            "INSERT INTO learning_records(user_id,course_id,completed_json)"
                                    + " VALUES(?,?,'[]')",
                            actor,
                            course);
        var completed = db.json().createArrayNode();
        if (input.has("completed")) {
            check(
                    input.path("version").isIntegralNumber()
                            && input.path("version").asLong() == data.path("version").asLong(),
                    409,
                    "课程已更新，请刷新课程后记录进度");
            var raw = input.get("completed");
            check(raw.isArray() && raw.size() <= 100, 400, "学习记录格式不合法");
            Set<Integer> indices = new TreeSet<>();
            for (var i : raw) {
                check(
                        i.isInt() && i.asInt() >= 0 && i.asInt() < data.path("chapters").size(),
                        400,
                        "章节编号不合法");
                indices.add(i.asInt());
            }
            indices.forEach(i -> completed.add(data.path("chapters").get(i).path("key").asText()));
            db.jdbc()
                    .update(
                            "UPDATE learning_records SET"
                                + " completed_json=?,updated_at=CURRENT_TIMESTAMP WHERE user_id=?"
                                + " AND course_id=?",
                            db.encode(completed),
                            actor,
                            course);
        }
        if (input.has("favorite")) {
            check(input.path("favorite").isBoolean(), 400, "favorite 必须为布尔值");
            db.jdbc()
                    .update(
                            "UPDATE learning_records SET favorite=?,updated_at=CURRENT_TIMESTAMP"
                                    + " WHERE user_id=? AND course_id=?",
                            input.path("favorite").asBoolean(),
                            actor,
                            course);
        }
        return Map.of("success", true);
    }
}
