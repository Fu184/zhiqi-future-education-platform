package com.zhiqi.platform.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.user.PlatformUser;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class TeachingController {
    private final TeachingService teaching;
    private final WorksService works;

    public TeachingController(TeachingService teaching, WorksService works) {
        this.teaching = teaching;
        this.works = works;
    }

    @GetMapping("/api/teaching/students")
    Object students(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int pageSize) {
        return teaching.students(u.id(), search, page, pageSize);
    }

    @GetMapping("/api/teaching/tasks")
    Object tasks(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return teaching.tasks(u.id(), page, pageSize);
    }

    @PostMapping("/api/teaching/tasks")
    Object create(@AuthenticationPrincipal PlatformUser u, @RequestBody JsonNode input) {
        return teaching.createTask(u.id(), input);
    }

    @PutMapping("/api/teaching/tasks/{id}")
    Object update(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return teaching.updateTask(u.id(), id, input);
    }

    @GetMapping("/api/teaching/tasks/{id}/submissions")
    Object submissions(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return teaching.submissions(u.id(), id, page, pageSize);
    }

    @PostMapping("/api/teaching/submissions/{id}/review")
    Object review(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return teaching.review(u.id(), id, input);
    }

    @GetMapping("/api/learning/tasks")
    Object mine(@AuthenticationPrincipal PlatformUser u) {
        return teaching.mine(u.id());
    }

    @PostMapping("/api/learning/tasks/{id}/submit")
    Object submit(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return teaching.submit(u.id(), id, input);
    }

    @GetMapping("/api/learning/records")
    Object records(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "false") boolean favorite) {
        return teaching.records(u.id(), false, page, pageSize, favorite);
    }

    @GetMapping("/api/teaching/records")
    Object managedRecords(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return teaching.records(u.id(), true, page, pageSize);
    }

    @PostMapping("/api/learning/courses/{id}/progress")
    Object progress(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return teaching.progress(u.id(), id, input);
    }

    @GetMapping("/api/learning/courses/{id}/progress")
    Object progressRecord(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return teaching.record(u.id(), id);
    }

    @GetMapping("/api/public/works")
    Object publishedWorks(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return works.list(null, false, false, page, pageSize, "");
    }

    @GetMapping("/api/learning/works")
    Object myWorks(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return works.list(u.id(), false, true, page, pageSize, "");
    }

    @PostMapping("/api/learning/works")
    Object saveWork(@AuthenticationPrincipal PlatformUser u, @RequestBody JsonNode input) {
        return works.save(u.id(), null, input);
    }

    @GetMapping("/api/learning/works/{id}")
    Object workDetail(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return works.detail(u.id(), id);
    }

    @PutMapping("/api/learning/works/{id}")
    Object editWork(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return works.save(u.id(), id, input);
    }

    @DeleteMapping("/api/learning/works/{id}")
    Object deleteWork(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return works.delete(u.id(), id, input);
    }

    @GetMapping("/api/admin/works")
    Object adminWorks(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "") String status) {
        return works.list(u.id(), true, false, page, pageSize, status);
    }

    @PostMapping("/api/admin/works/{id}/review")
    Object reviewWork(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode input) {
        return works.review(u.id(), id, input);
    }
}
