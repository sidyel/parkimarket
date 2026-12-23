package sn.parkimarket.user.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.user.domain.IdentityDocument;
import sn.parkimarket.user.domain.IdentityStatus;

public interface IdentityDocumentRepository extends JpaRepository<IdentityDocument, UUID> {

    List<IdentityDocument> findByUserIdAndDeletedAtIsNullOrderByCreatedAt(UUID userId);

    List<IdentityDocument> findByUserId(UUID userId);

    long countByUserIdAndDeletedAtIsNullAndPublicIdIsNotNull(UUID userId);

    /** Clients qui ont au moins une pièce à contrôler, la plus ancienne attente d'abord (F-ADM-12). */
    @Query(value = """
                    select d.userId from IdentityDocument d
                    where d.deletedAt is null and d.status = :status
                    group by d.userId order by min(d.createdAt), d.userId
                    """, countQuery = """
                    select count(distinct d.userId) from IdentityDocument d
                    where d.deletedAt is null and d.status = :status
                    """)
    Page<UUID> usersWithStatus(@Param("status") IdentityStatus status, Pageable pageable);
}
