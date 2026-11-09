package com.zhiqi.platform.user;

import com.zhiqi.platform.common.ApiException;

import java.util.Arrays;

public enum Role {
    ORDINARY("ordinary", "普通用户"),
    LEARNER("learner", "可学习用户"),
    PRINCIPAL("principal", "校长"),
    TEACHER("teacher", "老师"),
    ADMIN("admin", "最大管理员"),
    GOVERNMENT("government", "政府账号");

    private final String code;
    private final String label;

    Role(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public boolean canLearn() {
        return this != ORDINARY && this != GOVERNMENT;
    }

    public boolean canManage() {
        return this == ADMIN || this == PRINCIPAL || this == TEACHER;
    }

    public boolean isStudent() {
        return this == ORDINARY || this == LEARNER;
    }

    public String home() {
        return switch (this) {
            case ADMIN -> "/admin";
            case PRINCIPAL, TEACHER -> "/admin/teaching";
            case GOVERNMENT -> "/government";
            case LEARNER -> "/learning";
            default -> "/account";
        };
    }

    public String scopeLabel() {
        return switch (this) {
            case ADMIN -> "全平台内容、账号、机构及运营数据";
            case PRINCIPAL -> "本校老师及其学生，可分配学校名额";
            case TEACHER -> "本人名下学生、教学任务及学习记录";
            case LEARNER -> "本人的课程、作业、作品和订单";
            case ORDINARY -> "本人的账户与购买订单，公开课程介绍";
            case GOVERNMENT -> "全平台汇总统计，不含用户明细";
        };
    }

    public java.util.List<String> capabilities() {
        return switch (this) {
            case ADMIN ->
                    java.util.List.of(
                            "account",
                            "learn",
                            "create",
                            "orders",
                            "users",
                            "teaching",
                            "content",
                            "moderation",
                            "operations",
                            "statistics");
            case PRINCIPAL, TEACHER ->
                    java.util.List.of("account", "learn", "create", "users", "teaching");
            case LEARNER -> java.util.List.of("account", "learn", "create", "orders");
            case ORDINARY -> java.util.List.of("account", "orders");
            case GOVERNMENT -> java.util.List.of("account", "statistics");
        };
    }

    public static Role parse(String code) {
        return Arrays.stream(values())
                .filter(role -> role.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new ApiException(400, "无效的角色"));
    }
}
