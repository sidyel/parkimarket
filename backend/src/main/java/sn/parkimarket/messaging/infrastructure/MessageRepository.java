package sn.parkimarket.messaging.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.messaging.domain.Message;
import sn.parkimarket.messaging.domain.Side;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByConversationIdOrderByCreatedAt(UUID conversationId);

    List<Message> findTop1ByConversationIdOrderByCreatedAtDesc(UUID conversationId);

    long countByConversationIdAndSenderSideAndReadAtIsNull(UUID conversationId, Side senderSide);

    long countBySenderIdAndCreatedAtAfter(UUID senderId, Instant after);

    @Modifying
    @Query("update Message m set m.readAt = :now where m.conversationId = :conversation "
            + "and m.senderSide = :from and m.readAt is null")
    int readFrom(@Param("conversation") UUID conversation, @Param("from") Side from, @Param("now") Instant now);
}
