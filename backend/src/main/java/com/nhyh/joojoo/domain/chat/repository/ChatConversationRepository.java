package com.nhyh.joojoo.domain.chat.repository;

import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {

    /**
     * 마지막 메시지 시각으로 updated_at 을 갱신한다(대화 목록 정렬 기준).
     * 자식 메시지 추가만으로는 auditing 이 부모를 갱신하지 않으므로 명시적으로 갱신한다.
     */
    @Modifying
    @Transactional
    @Query("update ChatConversation c set c.updatedAt = :now where c.id = :id")
    void touchUpdatedAt(@Param("id") Long id, @Param("now") Instant now);

    /**
     * 본인 대화 목록을 최근 메시지 순(updatedAt 내림차순)으로 조회한다.
     * limit 이 필요하면 {@code PageRequest.of(0, limit)}, 전체 조회면 {@code Pageable.unpaged()} 를 넘긴다.
     */
    List<ChatConversation> findByUserIdOrderByUpdatedAtDesc(Long userId, Pageable pageable);

    /**
     * 사용자의 모든 대화를 삭제한다(전체 삭제). 반환값은 삭제된 대화 수다.
     * 하위 메시지는 DB FK 의 ON DELETE CASCADE 로 함께 삭제된다.
     */
    @Modifying
    @Query("delete from ChatConversation c where c.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
