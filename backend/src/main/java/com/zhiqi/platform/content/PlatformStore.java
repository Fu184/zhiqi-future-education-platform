package com.zhiqi.platform.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhiqi.platform.common.ApiException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.util.*;

/** Shared SQL/JSON primitives; authorization belongs to the domain services. */
@Repository
public class PlatformStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public PlatformStore(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }

    public ObjectMapper json() {
        return json;
    }

    public long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(
                connection -> {
                    var statement = connection.prepareStatement(sql, new String[] {"id"});
                    for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
                    return statement;
                },
                keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    public List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.query(
                sql,
                (rs, index) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                        Object value = rs.getObject(i);
                        if (value instanceof java.sql.Timestamp t)
                            value = t.toLocalDateTime().toString();
                        if (value instanceof java.sql.Clob clob)
                            value = clob.getSubString(1, (int) clob.length());
                        item.put(
                                rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT), value);
                    }
                    return item;
                },
                args);
    }

    public Map<String, Object> one(String sql, Object... args) {
        var rows = rows(sql, args);
        if (rows.isEmpty()) throw new ApiException(404, "记录不存在");
        return rows.get(0);
    }

    public long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    public ObjectNode parse(Object value) {
        try {
            return (ObjectNode) json.readTree(String.valueOf(value));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid stored content", e);
        }
    }

    public String encode(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(400, "内容无法保存");
        }
    }

    public void log(long actor, String action, String kind, long target, String detail) {
        if (detail.length() > 500) detail = detail.substring(0, 500);
        jdbc.update(
                "INSERT INTO platform_events(actor_id,action,target_kind,target_id,detail)"
                        + " VALUES(?,?,?,?,?)",
                actor,
                action,
                kind,
                target,
                detail);
    }

    public static String text(JsonNode input, String field, int max, boolean required) {
        var node = input.get(field);
        ApiException.check(node == null || node.isTextual(), 400, field + " 必须为文本");
        String value = node == null ? "" : node.asText().trim();
        ApiException.check(
                value.length() <= max && (!required || !value.isEmpty()),
                400,
                field + " 不能为空且不能超过 " + max + " 字符");
        return value;
    }

    public static long number(JsonNode input, String field, long min, long max) {
        var node = input.get(field);
        ApiException.check(
                node != null && node.isIntegralNumber() && node.canConvertToLong(),
                400,
                field + " 必须为整数");
        long value = node.asLong();
        ApiException.check(value >= min && value <= max, 400, field + " 超出允许范围");
        return value;
    }

    public static long id(Map<String, Object> row, String field) {
        return ((Number) row.get(field)).longValue();
    }

    public static void page(int page, int size) {
        ApiException.check(page >= 1 && page <= 100000 && size >= 1 && size <= 100, 400, "分页参数不合法");
    }
}
