package sn.parkimarket.admin.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.admin.domain.Setting;

public interface SettingRepository extends JpaRepository<Setting, UUID> {

    List<Setting> findByKeyIn(Collection<String> keys);

    /** Lignes verrouillées jusqu'à la fin de la transaction, dans un ordre fixe. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Setting s where s.key in :keys order by s.key")
    List<Setting> lockByKeyIn(@Param("keys") Collection<String> keys);
}
