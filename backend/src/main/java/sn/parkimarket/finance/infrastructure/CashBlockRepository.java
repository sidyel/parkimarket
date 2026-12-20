package sn.parkimarket.finance.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.finance.domain.CashBlock;

public interface CashBlockRepository extends JpaRepository<CashBlock, UUID> {

    Optional<CashBlock> findByParkingId(UUID parkingId);
}
