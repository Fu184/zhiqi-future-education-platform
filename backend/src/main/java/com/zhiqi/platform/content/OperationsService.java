package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.common.OperationLocks;
import com.zhiqi.platform.user.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.util.*;

@Service
public class OperationsService {
    private final PlatformStore db;
    private final PlatformAccess access;
    private final UserService users;
    private final OperationLocks locks;

    public OperationsService(
            PlatformStore db, PlatformAccess access, UserService users, OperationLocks locks) {
        this.db = db;
        this.access = access;
        this.users = users;
        this.locks = locks;
    }

    public Object dashboard(long actor) {
        access.admin(actor);
        Map<String, Object> result = new LinkedHashMap<>(users.statistics(actor));
        result.put(
                "publishedContents", db.count("SELECT COUNT(*) FROM site_content WHERE live=TRUE"));
        result.put(
                "draftContents",
                db.count(
                        "SELECT COUNT(*) FROM site_content WHERE version>published_version OR"
                                + " live=FALSE"));
        result.put(
                "pendingWorks",
                db.count("SELECT COUNT(*) FROM student_works WHERE status='pending'"));
        result.put(
                "pendingOrders",
                db.count("SELECT COUNT(*) FROM platform_orders WHERE status='submitted'"));
        result.put(
                "confirmedAmountFen",
                db.count(
                        "SELECT COALESCE(SUM(amount_fen),0) FROM platform_orders WHERE"
                                + " status='confirmed'"));
        result.put(
                "courses",
                db.count("SELECT COUNT(*) FROM site_content WHERE kind='course' AND live=TRUE"));
        result.put("schools", db.count("SELECT COUNT(*) FROM users WHERE role='principal'"));
        result.put(
                "submissions",
                db.count("SELECT COUNT(*) FROM task_submissions WHERE status='submitted'"));
        result.put(
                "recentEvents",
                db.rows(
                        "SELECT e.*,u.name AS actor_name FROM platform_events e LEFT JOIN users u"
                                + " ON u.id=e.actor_id ORDER BY e.id DESC LIMIT 8"));
        result.put(
                "dailyOrders",
                db.rows(
                        "SELECT CAST(created_at AS DATE) AS stat_date,COUNT(*) AS total,SUM(CASE"
                            + " WHEN status='confirmed' THEN amount_fen ELSE 0 END) AS amount_fen"
                            + " FROM platform_orders GROUP BY CAST(created_at AS DATE) ORDER BY"
                            + " stat_date DESC LIMIT 14"));
        return result;
    }

    public Object events(long actor, int page, int size, String search) {
        access.admin(actor);
        PlatformStore.page(page, size);
        check(search.length() <= 100, 400, "搜索过长");
        String union =
                "(SELECT e.id,e.actor_id,e.action,e.target_kind,e.target_id,e.detail,e.created_at"
                    + " FROM platform_events e UNION ALL SELECT a.id,a.actor_id,a.action,'user' AS"
                    + " target_kind,a.target_id,'' AS detail,a.created_at FROM audit_logs a) e LEFT"
                    + " JOIN users u ON u.id=e.actor_id";
        String where = " WHERE LOCATE(?,e.action)>0 OR LOCATE(?,e.detail)>0 OR LOCATE(?,u.name)>0";
        return Map.of(
                "items",
                db.rows(
                        "SELECT e.*,u.name AS actor_name FROM "
                                + union
                                + where
                                + " ORDER BY e.created_at DESC,e.id DESC LIMIT ? OFFSET ?",
                        search,
                        search,
                        search,
                        size,
                        (page - 1) * size),
                "total",
                db.count("SELECT COUNT(*) FROM " + union + where, search, search, search));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object createOrder(long actor, JsonNode input) {
        var u = access.user(actor);
        check(u.role().isStudent(), 403, "机构购买请联系管理员配置名额");
        long product = number(input, "productId", 1, Long.MAX_VALUE);
        locks.acquire("orders-user:" + actor);
        var row =
                db.one(
                        "SELECT published_data FROM site_content WHERE id=? AND kind='product' AND"
                                + " live=TRUE",
                        product);
        var data = db.parse(row.get("published_data"));
        check(
                db.count(
                                "SELECT COUNT(*) FROM platform_orders WHERE user_id=? AND"
                                        + " product_id=? AND status IN ('pending','submitted')",
                                actor,
                                product)
                        == 0,
                409,
                "该商品已有待处理订单，请在我的订单中查看");
        long id =
                db.insert(
                        "INSERT INTO platform_orders(user_id,product_id,product_title,amount_fen)"
                                + " VALUES(?,?,?,?)",
                        actor,
                        product,
                        data.path("title").asText(),
                        data.path("priceFen").asLong());
        db.log(actor, "create-order", "order", id, data.path("title").asText());
        return db.one("SELECT * FROM platform_orders WHERE id=?", id);
    }

    public Object orders(long actor, boolean admin, int page, int size, String status) {
        if (admin) access.admin(actor);
        else {
            var user = access.user(actor);
            check(user.role() != Role.GOVERNMENT, 403, "无订单权限");
        }
        PlatformStore.page(page, size);
        check(
                status.isEmpty()
                        || Set.of(
                                        "pending",
                                        "submitted",
                                        "confirmed",
                                        "cancelled",
                                        "rejected",
                                        "refunded")
                                .contains(status),
                400,
                "订单状态不合法");
        String where = admin ? " WHERE 1=1" : " WHERE o.user_id=" + actor;
        var args = new ArrayList<Object>();
        if (!status.isEmpty()) {
            where += " AND o.status=?";
            args.add(status);
        }
        String from = " FROM platform_orders o JOIN users u ON u.id=o.user_id";
        long count = db.count("SELECT COUNT(*)" + from + where, args.toArray());
        args.add(size);
        args.add((page - 1) * size);
        return Map.of(
                "items",
                db.rows(
                        "SELECT o.*,u.name AS user_name,u.phone AS user_phone"
                                + from
                                + where
                                + " ORDER BY o.id DESC LIMIT ? OFFSET ?",
                        args.toArray()),
                "total",
                count);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Object orderAction(long actor, long id, String action, JsonNode input) {
        locks.acquire("order:" + id);
        var user = access.user(actor);
        var row = db.one("SELECT * FROM platform_orders WHERE id=?", id);
        String status = (String) row.get("status");
        if (action.equals("submit") || action.equals("cancel")) {
            check(id(row, "user_id") == actor, 403, "只能操作自己的订单");
            check(Set.of("pending", "submitted").contains(status), 409, "订单状态不支持此操作");
            if (action.equals("submit"))
                db.jdbc()
                        .update(
                                "UPDATE platform_orders SET"
                                    + " status='submitted',reference_no=?,updated_at=CURRENT_TIMESTAMP"
                                    + " WHERE id=?",
                                text(input, "reference", 100, true),
                                id);
            else
                db.jdbc()
                        .update(
                                "UPDATE platform_orders SET"
                                    + " status='cancelled',updated_at=CURRENT_TIMESTAMP WHERE id=?",
                                id);
        } else {
            access.admin(actor);
            if (action.equals("confirm")) {
                check(status.equals("submitted"), 409, "请先由购买者提交凭证");
                String reference = text(input, "reference", 100, true);
                check(reference.length() >= 3, 400, "请输入真实购买凭证编号");
                users.confirmPurchase(actor, id(row, "user_id"), reference);
                db.jdbc()
                        .update(
                                "UPDATE platform_orders SET"
                                    + " status='confirmed',reference_no=?,note=?,confirmed_by=?,updated_at=CURRENT_TIMESTAMP"
                                    + " WHERE id=?",
                                reference,
                                text(input, "note", 2000, false),
                                actor,
                                id);
            } else if (action.equals("reject")) {
                check(status.equals("submitted"), 409, "只能驳回待核实订单");
                db.jdbc()
                        .update(
                                "UPDATE platform_orders SET"
                                    + " status='rejected',note=?,confirmed_by=?,updated_at=CURRENT_TIMESTAMP"
                                    + " WHERE id=?",
                                text(input, "note", 2000, true),
                                actor,
                                id);
            } else if (action.equals("refund")) {
                check(status.equals("confirmed"), 409, "只能记录已确认订单的退款");
                // Manual refund record: no payment provider is configured and roles may have
                // multiple sources.
                db.jdbc()
                        .update(
                                "UPDATE platform_orders SET"
                                    + " status='refunded',note=?,confirmed_by=?,updated_at=CURRENT_TIMESTAMP"
                                    + " WHERE id=?",
                                text(input, "note", 2000, true),
                                actor,
                                id);
            } else check(false, 400, "订单操作不合法");
        }
        db.log(user.id(), action + "-order", "order", id, "");
        return db.one("SELECT * FROM platform_orders WHERE id=?", id);
    }
}
