package sn.parkimarket.listing.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.listing.application.ListingNotices.Decision;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.vehicle.application.VehicleViews;
import sn.parkimarket.vehicle.domain.VehiclePhoto;

/** F-ADM-20 : modération des annonces et de leurs modifications. */
@Service
@RequiredArgsConstructor
@Transactional
public class ListingReviewService {

    private final ListingRepository listings;
    private final ListingViews views;
    private final VehicleViews vehicles;
    private final ListingNotices notices;
    private final AuditService audit;
    private final Clock clock;

    /** @param version version lue par l'administrateur */
    public record Act(UUID id, long version, UUID admin, String ip) {}

    @Transactional(readOnly = true)
    public View get(UUID id) {
        return views.of(find(id));
    }

    @Transactional(readOnly = true)
    public Page<View> pending(int size) {
        return listings.findByStatus(ListingStatus.EN_MODERATION, PageRequest.of(0, size, Sort.by("submittedAt", "id")))
                .map(views::of);
    }

    @Transactional(readOnly = true)
    public Page<View> changes(int size) {
        return listings.withPendingChange(PageRequest.of(0, size, Sort.by("updatedAt", "id")))
                .map(views::of);
    }

    public View approve(Act act) {
        return decide(act, "LISTING_APPROVED", Decision.APPROVED, null, listing -> {
            listing.approve(act.admin(), now());
            listing.publishPhotos(currentPhotos(listing));
        });
    }

    public View reject(Act act, String reason) {
        return decide(
                act,
                "LISTING_REJECTED",
                Decision.REJECTED,
                reason,
                listing -> listing.reject(reason, act.admin(), now()));
    }

    public View requestCorrection(Act act, String reason) {
        return decide(
                act,
                "LISTING_CORRECTION",
                Decision.CORRECTION,
                reason,
                listing -> listing.requestCorrection(reason, act.admin(), now()));
    }

    /** Les photos étant communes aux deux annonces d'un véhicule, la décision les couvre toutes les deux. */
    public View approveChange(Act act) {
        return decide(act, "LISTING_CHANGE_APPROVED", Decision.CHANGE_APPROVED, null, listing -> {
            if (!listing.hasPendingChange()) {
                throw new IllegalStateException("Aucune modification en attente");
            }
            if (listing.isPendingText()) {
                listing.approveText(views.generatedTitle(listing.getVehicleId(), listing.getParkingId()));
            }
            if (listing.isPendingPhotos()) {
                List<UUID> photos = currentPhotos(listing);
                withSamePhotosPending(listing).forEach(other -> other.publishPhotos(photos));
            }
        });
    }

    public View rejectChange(Act act, String reason) {
        return decide(act, "LISTING_CHANGE_REJECTED", Decision.CHANGE_REJECTED, reason, listing -> {
            List<Listing> siblings = listing.isPendingPhotos() ? withSamePhotosPending(listing) : List.of();
            listing.rejectChange(reason);
            siblings.stream()
                    .filter(other -> !other.getId().equals(listing.getId()))
                    .forEach(other -> other.proposePhotos(false));
        });
    }

    public View suspend(Act act, String reason) {
        return decide(
                act,
                "LISTING_SUSPENDED",
                Decision.SUSPENDED,
                reason,
                listing -> listing.suspendByAdmin(reason, act.admin(), now()));
    }

    public View reactivate(Act act) {
        return decide(
                act,
                "LISTING_REACTIVATED",
                Decision.REACTIVATED,
                null,
                listing -> listing.reactivate(act.admin(), now()));
    }

    private View decide(Act act, String action, Decision decision, String reason, Consumer<Listing> change) {
        Listing listing = find(act.id());
        if (listing.getVersion() != act.version()) {
            throw new OptimisticLockingFailureException("Annonce modifiée entre-temps");
        }
        String clean = reason == null ? null : reason.strip();
        ListingErrors.transition(() -> change.accept(listing));
        listings.saveAndFlush(listing);
        audit.record(action, "LISTING", listing.getId(), null, null, act.ip());
        notices.tell(listing, decision, clean);
        return views.of(listing);
    }

    private List<Listing> withSamePhotosPending(Listing listing) {
        return listings.findByVehicleIdAndStatusNot(listing.getVehicleId(), ListingStatus.ARCHIVEE).stream()
                .filter(Listing::isPendingPhotos)
                .toList();
    }

    private List<UUID> currentPhotos(Listing listing) {
        return vehicles.byId(listing.getVehicleId()).photos().stream()
                .map(VehiclePhoto::getId)
                .toList();
    }

    private Listing find(UUID id) {
        return listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
    }

    private Instant now() {
        return clock.instant();
    }
}
