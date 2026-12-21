package com.policeacademy.backend.announcement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnnouncementReplyRepository extends JpaRepository<AnnouncementReply, Long> {
    List<AnnouncementReply> findAllByAnnouncementIdOrderByCreatedAtAscIdAsc(long announcementId);
}