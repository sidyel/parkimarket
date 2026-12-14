package sn.parkimarket.admin.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;
import sn.parkimarket.admin.domain.Referential;

@NoRepositoryBean
public interface ReferentialRepository<T extends Referential> extends JpaRepository<T, UUID> {

    List<T> findByDeletedAtIsNull();

    Optional<T> findByIdAndDeletedAtIsNull(UUID id);
}
