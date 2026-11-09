package com.zhiqi.platform.content;

import static com.zhiqi.platform.common.ApiException.check;
import static com.zhiqi.platform.content.PlatformStore.*;

import com.zhiqi.platform.user.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Service
public class MediaService {
    private final PlatformStore db;
    private final PlatformAccess access;
    private final Path root;
    private static final Map<String, String> TYPES =
            Map.ofEntries(
                    Map.entry("png", "image/png"),
                    Map.entry("jpg", "image/jpeg"),
                    Map.entry("jpeg", "image/jpeg"),
                    Map.entry("webp", "image/webp"),
                    Map.entry("gif", "image/gif"),
                    Map.entry("mp4", "video/mp4"),
                    Map.entry("webm", "video/webm"),
                    Map.entry("pdf", "application/pdf"),
                    Map.entry("txt", "text/plain"),
                    Map.entry("zip", "application/zip"),
                    Map.entry(
                            "docx",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
                    Map.entry(
                            "pptx",
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation"));

    public MediaService(
            PlatformStore db,
            PlatformAccess access,
            @Value("${MEDIA_DIRECTORY:./data/media}") String directory) {
        this.db = db;
        this.access = access;
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    @Transactional(rollbackFor = IOException.class)
    public Map<String, Object> upload(long actor, MultipartFile file, String visibility)
            throws IOException {
        var user = access.learner(actor);
        check(Set.of("public", "learning", "private").contains(visibility), 400, "素材可见范围不合法");
        if (!visibility.equals("private")) access.admin(actor);
        check(!file.isEmpty() && file.getSize() <= 30L * 1024 * 1024, 400, "文件必须在 30MB 以内");
        String original =
                Optional.ofNullable(file.getOriginalFilename())
                        .orElse("file")
                        .replaceAll("[\\p{Cntrl}\\\\/]", "_");
        check(original.length() <= 200, 400, "文件名过长");
        String ext = original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        check(TYPES.containsKey(ext), 400, "支持图片、MP4/WebM、PDF、TXT、ZIP、DOCX、PPTX");
        String mime = TYPES.get(ext);
        try (var in = file.getInputStream()) {
            byte[] bytes = in.readNBytes(16);
            String head = new String(bytes, StandardCharsets.ISO_8859_1);
            boolean valid =
                    switch (ext) {
                        case "png" -> head.startsWith("\u0089PNG\r\n\u001a\n");
                        case "jpg", "jpeg" ->
                                bytes.length > 2
                                        && (bytes[0] & 255) == 255
                                        && (bytes[1] & 255) == 216
                                        && (bytes[2] & 255) == 255;
                        case "webp" ->
                                bytes.length >= 12
                                        && head.startsWith("RIFF")
                                        && head.substring(8).startsWith("WEBP");
                        case "gif" -> head.startsWith("GIF87a") || head.startsWith("GIF89a");
                        case "mp4" -> bytes.length >= 8 && head.substring(4).startsWith("ftyp");
                        case "webm" ->
                                bytes.length >= 4
                                        && (bytes[0] & 255) == 0x1a
                                        && (bytes[1] & 255) == 0x45
                                        && (bytes[2] & 255) == 0xdf
                                        && (bytes[3] & 255) == 0xa3;
                        case "pdf" -> head.startsWith("%PDF-");
                        case "zip", "docx", "pptx" -> head.startsWith("PK\u0003\u0004");
                        case "txt" -> !head.contains("\u0000");
                        default -> false;
                    };
            check(valid, 400, "文件内容与扩展名不符");
        }
        Files.createDirectories(root);
        String key = UUID.randomUUID() + "." + ext;
        Path target = root.resolve(key);
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED)
                            try {
                                Files.deleteIfExists(target);
                            } catch (IOException ignored) {
                            }
                    }
                });
        file.transferTo(target);
        long id =
                db.insert(
                        "INSERT INTO"
                            + " media_assets(storage_key,original_name,mime_type,byte_size,visibility,owner_id)"
                            + " VALUES(?,?,?,?,?,?)",
                        key,
                        original,
                        mime,
                        file.getSize(),
                        visibility,
                        user.id());
        db.log(actor, "upload", "media", id, original);
        var item =
                db.one(
                        "SELECT id,original_name,mime_type,byte_size,visibility,owner_id,created_at"
                                + " FROM media_assets WHERE id=?",
                        id);
        item.put("url", "/api/media/" + id);
        return item;
    }

    public Map<String, Object> list(long actor, int page, int size, String search) {
        access.admin(actor);
        PlatformStore.page(page, size);
        check(search.length() <= 100, 400, "搜索过长");
        var items =
                db.rows(
                        "SELECT id,original_name,mime_type,byte_size,visibility,owner_id,created_at"
                            + " FROM media_assets WHERE LOCATE(?,original_name)>0 ORDER BY id DESC"
                            + " LIMIT ? OFFSET ?",
                        search,
                        size,
                        (page - 1) * size);
        items.forEach(i -> i.put("url", "/api/media/" + i.get("id")));
        return Map.of(
                "items",
                items,
                "total",
                db.count(
                        "SELECT COUNT(*) FROM media_assets WHERE LOCATE(?,original_name)>0",
                        search));
    }

    public Map<String, Object> usage(long actor, long id) {
        access.admin(actor);
        String url = "/api/media/" + id + "\"";
        return Map.of(
                "contents",
                db.rows(
                        "SELECT id,title,kind FROM site_content WHERE LOCATE(?,draft_data)>0 OR"
                                + " LOCATE(?,published_data)>0",
                        url,
                        url),
                "submissions",
                db.count("SELECT COUNT(*) FROM task_submissions WHERE attachment_id=?", id));
    }

    public void checkPrivateOwner(long actor, long id) {
        var row = db.one("SELECT owner_id,visibility FROM media_assets WHERE id=?", id);
        check(
                id(row, "owner_id") == actor && row.get("visibility").equals("private"),
                403,
                "只能提交自己上传的私有附件");
    }

    public ResponseEntity<Resource> download(PlatformUser actor, long id) {
        var row = db.one("SELECT * FROM media_assets WHERE id=?", id);
        String visibility = (String) row.get("visibility");
        if (!visibility.equals("public")) {
            check(actor != null, 401, "请先登录");
            var current = access.user(actor.id());
            boolean owner = id(row, "owner_id") == current.id();
            boolean admin = current.role() == Role.ADMIN;
            if (visibility.equals("learning")) {
                access.learner(current.id());
                String url = "/api/media/" + id + "\"";
                check(
                        owner
                                || admin
                                || db.count(
                                                "SELECT COUNT(*) FROM site_content WHERE"
                                                        + " kind='course' AND live=TRUE AND"
                                                        + " LOCATE(?,published_data)>0",
                                                url)
                                        > 0,
                        403,
                        "该学习素材尚未发布");
            } else {
                boolean reviewer = false;
                if (current.role().canManage()) {
                    reviewer =
                            db
                                    .rows(
                                            "SELECT s.student_id,t.owner_id FROM task_submissions s"
                                                + " JOIN teaching_tasks t ON t.id=s.task_id WHERE"
                                                + " s.attachment_id=?",
                                            id)
                                    .stream()
                                    .anyMatch(
                                            s ->
                                                    id(s, "owner_id") == current.id()
                                                            || access.manages(
                                                                    current, id(s, "owner_id")));
                }
                check(owner || admin || reviewer, 403, "无权下载私有素材");
            }
        }
        Path file = root.resolve((String) row.get("storage_key")).normalize();
        check(file.startsWith(root) && Files.isRegularFile(file), 404, "文件不存在，请联系管理员恢复存储");
        String mime = (String) row.get("mime_type");
        // Documents always download; active content is never rendered in the site's origin.
        var disposition =
                (mime.startsWith("image/") || mime.startsWith("video/"))
                        ? ContentDisposition.inline()
                        : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mime))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition
                                .filename((String) row.get("original_name"), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(new FileSystemResource(file));
    }

    @Transactional
    public void delete(long actor, long id) {
        access.admin(actor);
        var row = db.one("SELECT * FROM media_assets WHERE id=? FOR UPDATE", id);
        String url = "/api/media/" + id + "\"";
        check(
                db.count("SELECT COUNT(*) FROM content_revisions WHERE LOCATE(?,data_json)>0", url)
                                == 0
                        && db.count(
                                        "SELECT COUNT(*) FROM task_submissions WHERE"
                                                + " attachment_id=?",
                                        id)
                                == 0,
                409,
                "素材正在被内容、历史版本或作业引用，不能删除");
        db.jdbc().update("DELETE FROM media_assets WHERE id=?", id);
        db.log(actor, "delete", "media", id, (String) row.get("original_name"));
        Path file = root.resolve((String) row.get("storage_key"));
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            Files.deleteIfExists(file);
                        } catch (IOException ignored) {
                        }
                    }
                });
    }
}
