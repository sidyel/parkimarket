package sn.parkimarket.messaging.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.messaging.domain.Conversation;
import sn.parkimarket.messaging.domain.Side;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByParkingIdAndClientId(UUID parkingId, UUID clientId);

    List<Conversation> findByClientIdAndLastMessageAtIsNotNullOrderByLastMessageAtDesc(UUID clientId);

    List<Conversation> findByParkingIdAndLastMessageAtIsNotNullOrderByLastMessageAtDesc(UUID parkingId);

    /** 13.2 : conversations où un message de {@code from} attend d'être lu depuis avant {@code before}, sans SMS encore. */
    @Query("select c from Conversation c where "
            + "((:from = sn.parkimarket.messaging.domain.Side.STAFF and c.clientSmsSentAt is null) or "
            + "(:from = sn.parkimarket.messaging.domain.Side.CLIENT and c.staffSmsSentAt is null)) "
            + "and exists (select 1 from Message m where m.conversationId = c.id and m.senderSide = :from "
            + "and m.readAt is null and m.createdAt <= :before)")
    List<Conversation> awaitingSms(@Param("from") Side from, @Param("before") Instant before);
}
