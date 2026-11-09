package com.zhiqi.platform.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.user.PlatformUser;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class OperationsController {
    private final OperationsService operations;
    private final AiService ai;

    public OperationsController(OperationsService operations, AiService ai) {
        this.operations = operations;
        this.ai = ai;
    }

    @GetMapping("/api/admin/dashboard")
    Object dashboard(@AuthenticationPrincipal PlatformUser u) {
        return operations.dashboard(u.id());
    }

    @GetMapping("/api/admin/events")
    Object events(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "") String search) {
        return operations.events(u.id(), page, pageSize, search);
    }

    @PostMapping("/api/orders")
    Object createOrder(@AuthenticationPrincipal PlatformUser u, @RequestBody JsonNode input) {
        return operations.createOrder(u.id(), input);
    }

    @GetMapping("/api/orders")
    Object orders(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return operations.orders(u.id(), false, page, pageSize, "");
    }

    @GetMapping("/api/admin/orders")
    Object adminOrders(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "") String status) {
        return operations.orders(u.id(), true, page, pageSize, status);
    }

    @PostMapping("/api/orders/{id}/{action}")
    Object orderAction(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @PathVariable String action,
            @RequestBody JsonNode input) {
        return operations.orderAction(u.id(), id, action, input);
    }

    @GetMapping("/api/public/ai-status")
    Object aiStatus() {
        return ai.status(false, 0);
    }

    @GetMapping("/api/admin/ai")
    Object adminAi(@AuthenticationPrincipal PlatformUser u) {
        return ai.status(true, u.id());
    }

    @PostMapping("/api/learning/assistant")
    Object ask(@AuthenticationPrincipal PlatformUser u, @RequestBody JsonNode input) {
        return ai.ask(u.id(), input);
    }
}
