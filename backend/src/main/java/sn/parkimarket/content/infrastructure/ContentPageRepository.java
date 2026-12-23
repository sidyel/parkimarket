package sn.parkimarket.content.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.content.domain.ContentKind;
import sn.parkimarket.content.domain.ContentPage;

public interface ContentPageRepository extends JpaRepository<ContentPage, UUID> {

    Optional<ContentPage> findBySlugAndPublishedTrue(String slug);

    boolean existsBySlug(String slug);

    List<ContentPage> findByPublishedTrueOrderByTitle();

    List<ContentPage> findAllByOrderByKindAscTitleAsc();

    List<ContentPage> findByKindAndPublishedTrueOrderByPublishedAtDesc(ContentKind kind);
}
