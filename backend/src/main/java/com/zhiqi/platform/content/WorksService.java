package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhiqi.platform.common.OperationLocks;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.util.*;

@Service
public class WorksService {
    private final PlatformStore db;
    private final PlatformAccess access;
    private final OperationLocks locks;

    public WorksService(PlatformStore db, PlatformAccess access, OperationLocks locks) {
        this.db = db;
        this.access = access;
        this.locks = locks;
    }

    private ObjectNode view(Map<String, Object> row, boolean source) {
        ObjectNode data = db.parse(row.get("data_json"));
        if (!source) {
            data.remove("source");
            data.remove("blocks");
        }
        data.put("id", id(row, "id"));
        data.put("authorId", id(row, "owner_id"));
        data.put("author", (String) row.get("author"));
        data.put("status", (String) row.get("status"));
        if (source) {
            data.put("reviewNote", (String) row.get("review_note"));
            data.put("version", id(row, "version"));
        }
        data.put("recommended", Boolean.TRUE.equals(row.get("recommended")));
        return data;
    }

    public Object list(Long actor, boolean admin, boolean mine, int page, int size, String status) {
        PlatformStore.page(page, size);
        String where = " WHERE w.status='published'";
        if (admin) {
            access.admin(actor);
            where = status.isEmpty() ? " WHERE 1=1" : " WHERE w.status=?";
        } else if (mine) {
            access.learner(actor);
            where = " WHERE w.owner_id=" + actor;
        }
        check(
                status.isEmpty()
                        || Set.of("pending", "published", "rejected", "offline").contains(status),
                400,
                "作品状态不合法");
        var args = new ArrayList<Object>();
        if (admin && !status.isEmpty()) args.add(status);
        long total = db.count("SELECT COUNT(*) FROM student_works w" + where, args.toArray());
        args.add(size);
        args.add((page - 1) * size);
        var rows =
                db.rows(
                        "SELECT w.*,u.name AS author FROM student_works w JOIN users u ON"
                                + " u.id=w.owner_id"
                                + where
                                + " ORDER BY w.recommended DESC,w.id DESC LIMIT ? OFFSET ?",
                        args.toArray());
        return Map.of(
                "items", rows.stream().map(r -> view(r, admin || mine)).toList(), "total", total);
    }

    public Object detail(long actor, long id) {
        access.learner(actor);
        var row =
                db.one(
                        "SELECT w.*,u.name AS author FROM student_works w JOIN users u ON"
                                + " u.id=w.owner_id WHERE w.id=?",
                        id);
        check(id(row, "owner_id") == actor, 403, "只能查看自己的作品源文件");
        return view(row, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object save(long actor, Long id, JsonNode input) {
        access.learner(actor);
        String title = text(input, "title", 200, true), type = text(input, "type", 30, true);
        check(Set.of("Scratch", "Python", "CAD", "SOLIDWORKS").contains(type), 400, "作品类型不合法");
        ObjectNode data = db.json().createObjectNode();
        data.put("title", title);
        data.put("type", type);
        data.put("description", text(input, "description", 2000, false));
        data.put("source", text(input, "source", 100000, false));
        if (type.equals("CAD") && !data.path("source").asText().isBlank()) {
            try {
                var model = db.json().readTree(data.path("source").asText());
                check(model.isArray() && model.size() <= 100, 400, "三维模型最多包含 100 个零件");
                for (var shape : model) {
                    check(
                            shape.isObject()
                                    && Set.of("box", "sphere", "cylinder")
                                            .contains(shape.path("type").asText()),
                            400,
                            "三维零件类型不合法");
                    check(
                            shape.path("color").asText().matches("#[a-fA-F0-9]{6}"),
                            400,
                            "三维颜色格式不合法");
                    for (String key :
                            List.of("x", "y", "z", "width", "height", "depth", "rotation")) {
                        var value = shape.path(key);
                        check(
                                value.isNumber()
                                        && Double.isFinite(value.asDouble())
                                        && Math.abs(value.asDouble()) <= 1000,
                                400,
                                "三维参数须为 -1000 至 1000 的数字");
                        if (Set.of("width", "height", "depth").contains(key))
                            check(value.asDouble() >= .1, 400, "零件尺寸至少为 0.1");
                    }
                }
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new com.zhiqi.platform.common.ApiException(400, "三维模型 JSON 格式不合法");
            }
        }
        data.put("color", type.equals("Python") ? "blue" : "purple");
        data.put("icon", type.equals("Python") ? "Code2" : "Sparkles");
        if (input.has("blocks")) {
            check(
                    input.path("blocks").isArray() && input.path("blocks").size() <= 500,
                    400,
                    "积木过多");
            for (var block : input.path("blocks"))
                check(block.isTextual() && block.asText().length() <= 300, 400, "积木格式不合法");
            data.set("blocks", input.path("blocks"));
        }
        if (id == null)
            id =
                    db.insert(
                            "INSERT INTO student_works(owner_id,title,data_json) VALUES(?,?,?)",
                            actor,
                            title,
                            db.encode(data));
        else {
            locks.acquire("work:" + id);
            var row = db.one("SELECT * FROM student_works WHERE id=?", id);
            check(id(row, "owner_id") == actor, 403, "只能修改自己的作品");
            check(
                    number(input, "version", 1, Long.MAX_VALUE) == id(row, "version"),
                    409,
                    "作品已更新，请重新加载后编辑");
            db.jdbc()
                    .update(
                            "UPDATE student_works SET"
                                + " title=?,data_json=?,status='pending',review_note='',recommended=FALSE,version=version+1,updated_at=CURRENT_TIMESTAMP"
                                + " WHERE id=?",
                            title,
                            db.encode(data),
                            id);
        }
        db.log(actor, "submit-work", "work", id, title);
        return view(
                db.one(
                        "SELECT w.*,u.name AS author FROM student_works w JOIN users u ON"
                                + " u.id=w.owner_id WHERE w.id=?",
                        id),
                true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object delete(long actor, long id, JsonNode input) {
        access.learner(actor);
        locks.acquire("work:" + id);
        var row = db.one("SELECT owner_id,version FROM student_works WHERE id=?", id);
        check(id(row, "owner_id") == actor, 403, "只能删除自己的作品");
        check(
                number(input, "version", 1, Long.MAX_VALUE) == id(row, "version"),
                409,
                "作品已更新，请重新加载");
        db.jdbc().update("DELETE FROM student_works WHERE id=?", id);
        db.log(actor, "delete-work", "work", id, "");
        return Map.of("success", true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object review(long actor, long id, JsonNode input) {
        access.admin(actor);
        locks.acquire("work:" + id);
        var row = db.one("SELECT id,version FROM student_works WHERE id=?", id);
        check(
                number(input, "version", 1, Long.MAX_VALUE) == id(row, "version"),
                409,
                "作品已更新，请重新查看内容再审核");
        String status = text(input, "status", 20, true);
        check(Set.of("published", "rejected", "offline").contains(status), 400, "审核结果不合法");
        String note = text(input, "note", 2000, !status.equals("published"));
        check(input.path("recommended").isBoolean(), 400, "recommended 必须为布尔值");
        db.jdbc()
                .update(
                        "UPDATE student_works SET"
                            + " status=?,review_note=?,recommended=?,reviewed_by=?,version=version+1,updated_at=CURRENT_TIMESTAMP"
                            + " WHERE id=?",
                        status,
                        note,
                        status.equals("published") && input.path("recommended").asBoolean(),
                        actor,
                        id);
        db.log(actor, "review-" + status, "work", id, note);
        return Map.of("success", true);
    }
}
