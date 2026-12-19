package sn.parkimarket.listing.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.listing.domain.CancellationPolicy;
import sn.parkimarket.listing.domain.RentalPolicy;
import sn.parkimarket.listing.infrastructure.RentalPolicyRepository;
import sn.parkimarket.parking.application.ParkingAccess;

/** Conditions de location d'un établissement : sans saisie, les valeurs par défaut des réglages (RG-14). */
@Service
@RequiredArgsConstructor
@Transactional
public class RentalPolicyService {

    private final RentalPolicyRepository policies;
    private final ParkingAccess parkings;
    private final SettingService settings;

    public record Terms(
            Long deposit,
            int minDriverAge,
            int minLicenseYears,
            Integer kmIncludedPerDay,
            Long extraKmPrice,
            int preparationMarginMinutes,
            CancellationPolicy cancellationPolicy,
            boolean autoConfirm,
            int directDepositPercent,
            Long fuelPricePerEighth) {}

    @Transactional(readOnly = true)
    public Terms own(UUID ownerId, UUID parkingId) {
        parkings.requireOwner(ownerId, parkingId, false);
        return of(parkingId);
    }

    @Transactional(readOnly = true)
    public Terms of(UUID parkingId) {
        return policies.findById(parkingId)
                .map(policy -> new Terms(
                        policy.getDefaultDeposit(),
                        policy.getMinDriverAge(),
                        policy.getMinLicenseYears(),
                        policy.getKmIncludedPerDay(),
                        policy.getExtraKmPrice(),
                        policy.getPreparationMarginMinutes() != null
                                ? policy.getPreparationMarginMinutes()
                                : settings.getInt("rental.preparation_margin_minutes"),
                        policy.getCancellationPolicy() != null ? policy.getCancellationPolicy() : defaultCancellation(),
                        policy.getAutoConfirm() != null
                                ? policy.getAutoConfirm()
                                : settings.getBoolean("rental.default_auto_confirm"),
                        policy.getDirectDepositPercent() != null ? policy.getDirectDepositPercent() : 0,
                        policy.getFuelPricePerEighth()))
                .orElseGet(() -> new Terms(
                        null,
                        settings.getInt("rental.min_driver_age"),
                        settings.getInt("rental.min_license_years"),
                        null,
                        null,
                        settings.getInt("rental.preparation_margin_minutes"),
                        defaultCancellation(),
                        settings.getBoolean("rental.default_auto_confirm"),
                        0,
                        null));
    }

    private CancellationPolicy defaultCancellation() {
        return CancellationPolicy.valueOf(
                settings.getText("rental.default_cancellation_policy").orElseThrow());
    }

    /** @param driverAge {@code null} pour la valeur par défaut */
    public Terms save(
            UUID ownerId,
            UUID parkingId,
            Long deposit,
            Integer driverAge,
            Integer licenseYears,
            Integer kmPerDay,
            Long kmPrice,
            Integer marginMinutes,
            CancellationPolicy cancellation,
            Boolean autoConfirm,
            Integer directDepositPercent,
            Long fuelPricePerEighth) {
        parkings.requireOwner(ownerId, parkingId, true);
        RentalPolicy policy = policies.findById(parkingId).orElseGet(() -> new RentalPolicy(parkingId));
        policy.change(
                deposit,
                driverAge == null ? settings.getInt("rental.min_driver_age") : driverAge,
                licenseYears == null ? settings.getInt("rental.min_license_years") : licenseYears,
                kmPerDay,
                kmPrice);
        policy.changeBooking(marginMinutes, cancellation, autoConfirm);
        policy.requireDirectDeposit(directDepositPercent);
        policy.changeFuelPrice(fuelPricePerEighth);
        policies.saveAndFlush(policy);
        return of(parkingId);
    }
}
