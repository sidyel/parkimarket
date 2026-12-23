package sn.parkimarket.content.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.content.domain.ContentPageRevision;

public interface ContentPageRevisionRepository extends JpaRepository<ContentPageRevision, UUID> {}
