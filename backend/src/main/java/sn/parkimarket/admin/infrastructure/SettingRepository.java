package sn.parkimarket.admin.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.admin.domain.Setting;

public interface SettingRepository extends JpaRepository<Setting, UUID> {

    List<Setting> findByKeyIn(Collection<String> keys);
}
