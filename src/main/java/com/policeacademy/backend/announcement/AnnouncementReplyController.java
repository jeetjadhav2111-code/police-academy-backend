package com.policeacademy.backend.announcement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
public class AnnouncementReplyController {

    public record ReplyRequest(@NotBlank @Size(max = 500) String content) {
    }

    private final JdbcTemplate jdbc;
    private final AnnouncementReplyRepository replies;

    public AnnouncementReplyController(JdbcTemplate jdbc, AnnouncementReplyRepository replies) {
        this.jdbc = jdbc;
        this.replies = replies;
    }

    @GetMapping("/api/announcements/{id}/replies")
    public List<AnnouncementReply> list(@PathVariable long id, Authentication auth) {
        requireVisibleAnnouncement(id, auth);
        return replies.findAllByAnnouncementIdOrderByCreatedAtAscIdAsc(id);
    }

    @PostMapping("/api/announcements/{id}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    public AnnouncementReply create(@PathVariable long id,
                                    @Valid @RequestBody ReplyRequest request,
                                    Authentication auth) {
        requireVisibleAnnouncement(id, auth);
        long userId = userId(auth);
        return replies.save(new AnnouncementReply(id, userId, userName(userId),
                roleFor(auth), request.content().trim()));
    }

    @DeleteMapping("/api/announcements/{id}/replies/{replyId}")
    public ResponseEntity<Void> delete(@PathVariable long id,
                                       @PathVariable long replyId,
                                       Authentication auth) {
        if (!has(auth, "ROLE_ADMIN") && !has(auth, "ROLE_TEACHER")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins or teachers can delete replies");
        }
        AnnouncementReply reply = replies.findById(replyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reply not found"));
        if (!reply.getAnnouncementId().equals(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reply not found");
        }
        replies.delete(reply);
        return ResponseEntity.noContent().build();
    }

    private void requireVisibleAnnouncement(long announcementId, Authentication auth) {
        long me = userId(auth);
        Integer visible = jdbc.queryForObject(
                "SELECT count(*) FROM announcements a "
                        + "WHERE a.id = ? AND a.status = 'PUBLISHED' AND (? OR a.audience = 'ALL' "
                        + "OR a.created_by = ? "
                        + "OR EXISTS (SELECT 1 FROM enrollments e JOIN students s ON s.id = e.student_id "
                        + "WHERE s.user_id = ? AND e.status = 'ACTIVE' "
                        + "AND (a.audience = e.category OR a.batch_id = e.batch_id)) "
                        + "OR EXISTS (SELECT 1 FROM batch_teachers bt JOIN batches b ON b.id = bt.batch_id "
                        + "WHERE bt.user_id = ? AND (a.audience = b.category OR a.batch_id = b.id)))",
                Integer.class, announcementId, has(auth, "ROLE_ADMIN"), me, me, me);
        if (visible == null || visible == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Announcement not found");
        }
    }

    private long userId(Authentication auth) {
        return jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
    }

    private String userName(long userId) {
        return jdbc.queryForObject(
                "SELECT COALESCE(NULLIF(s.full_name, ''), u.email) FROM users u "
                        + "LEFT JOIN students s ON s.user_id = u.id WHERE u.id = ?",
                String.class, userId);
    }

    private String roleFor(Authentication auth) {
        if (has(auth, "ROLE_ADMIN")) return "ADMIN";
        if (has(auth, "ROLE_TEACHER")) return "TEACHER";
        if (has(auth, "ROLE_STUDENT")) return "STUDENT";
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account has no supported role");
    }

    private boolean has(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }
}