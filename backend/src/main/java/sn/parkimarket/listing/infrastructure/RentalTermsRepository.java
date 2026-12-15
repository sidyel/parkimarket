package sn.parkimarket.listing.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.listing.domain.RentalTerms;

public interface RentalTermsRepository extends JpaRepository<RentalTerms, UUID> {}
