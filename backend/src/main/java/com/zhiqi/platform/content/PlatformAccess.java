package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;

import com.zhiqi.platform.user.*;

import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class PlatformAccess {
    private final UserService accounts;
    private final UserRepository users;

    public PlatformAccess(UserService accounts, UserRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    public PlatformUser user(long id) {
        return accounts.current(id);
    }

    public PlatformUser admin(long id) {
        var u = user(id);
        check(u.role() == Role.ADMIN, 403, "仅管理员可执行此操作");
        return u;
    }

    public PlatformUser manager(long id) {
        var u = user(id);
        check(u.role().canManage(), 403, "无教学管理权限");
        return u;
    }

    public PlatformUser learner(long id) {
        var u = user(id);
        check(u.role().canLearn(), 403, "请先开通学习权限");
        return u;
    }

    public boolean manages(PlatformUser actor, long targetId) {
        if (actor.role() == Role.ADMIN) return true;
        if (!actor.role().canManage()) return false;
        var target = users.find(targetId);
        if (target == null) return false;
        Long parent = target.parentId();
        Set<Long> seen = new HashSet<>();
        while (parent != null && seen.add(parent)) {
            if (parent == actor.id()) return true;
            var u = users.find(parent);
            parent = u == null ? null : u.parentId();
        }
        return false;
    }

    public void student(PlatformUser actor, long id) {
        var u = users.find(id);
        check(
                u != null && accounts.enabled(u) && u.role() == Role.LEARNER && manages(actor, id),
                403,
                "只能分配给管理范围内已开通学习的学生");
    }
}
