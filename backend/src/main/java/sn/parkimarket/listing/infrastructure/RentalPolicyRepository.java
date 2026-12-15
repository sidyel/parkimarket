package sn.parkimarket.listing.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.listing.domain.RentalPolicy;

public interface RentalPolicyRepository extends JpaRepository<RentalPolicy, UUID> {}
