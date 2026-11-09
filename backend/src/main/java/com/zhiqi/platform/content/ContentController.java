package com.zhiqi.platform.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhiqi.platform.user.PlatformUser;

import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@RestController
public class ContentController {
    private final ContentService content;
    private final MediaService media;

    public ContentController(ContentService content, MediaService media) {
        this.content = content;
        this.media = media;
    }

    @GetMapping("/api/public/content")
    Object published(@RequestParam String kind) {
        return content.published(kind);
    }

    @GetMapping("/api/admin/content")
    Object list(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam String kind,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return content.list(u.id(), kind, search, page, pageSize);
    }

    @GetMapping("/api/admin/content/{id}")
    Object detail(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return content.detail(u.id(), id);
    }

    @PostMapping("/api/admin/content")
    Object create(@AuthenticationPrincipal PlatformUser u, @RequestBody JsonNode data) {
        return content.save(u.id(), null, data);
    }

    @PostMapping("/api/admin/content/import")
    Object importDrafts(@AuthenticationPrincipal PlatformUser u) {
        return content.importDrafts(u.id());
    }

    @PutMapping("/api/admin/content/{id}")
    Object save(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode data) {
        return content.save(u.id(), id, data);
    }

    @PostMapping("/api/admin/content/{id}/{action}")
    Object action(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @PathVariable String action,
            @RequestBody JsonNode data) {
        return content.action(
                u.id(),
                id,
                action,
                PlatformStore.number(data, "version", 1, Long.MAX_VALUE),
                data.has("revision")
                        ? PlatformStore.number(data, "revision", 1, Long.MAX_VALUE)
                        : null);
    }

    @DeleteMapping("/api/admin/content/{id}")
    Object deleteDraft(
            @AuthenticationPrincipal PlatformUser u,
            @PathVariable long id,
            @RequestBody JsonNode data) {
        return content.deleteDraft(
                u.id(), id, PlatformStore.number(data, "version", 1, Long.MAX_VALUE));
    }

    @GetMapping("/api/admin/content/{id}/revisions")
    Object revisions(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return content.revisions(u.id(), id);
    }

    @PostMapping("/api/media")
    Object upload(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam MultipartFile file,
            @RequestParam(defaultValue = "private") String visibility)
            throws IOException {
        return media.upload(u.id(), file, visibility);
    }

    @GetMapping("/api/media/{id}")
    ResponseEntity<Resource> download(
            @AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return media.download(u, id);
    }

    @GetMapping("/api/admin/media")
    Object media(
            @AuthenticationPrincipal PlatformUser u,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "") String search) {
        return media.list(u.id(), page, pageSize, search);
    }

    @GetMapping("/api/admin/media/{id}/usage")
    Object usage(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return media.usage(u.id(), id);
    }

    @DeleteMapping("/api/admin/media/{id}")
    Object delete(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        media.delete(u.id(), id);
        return Map.of("success", true);
    }

    @GetMapping("/api/learning/courses/{id}")
    Object course(@AuthenticationPrincipal PlatformUser u, @PathVariable long id) {
        return content.course(u.id(), id);
    }
}
