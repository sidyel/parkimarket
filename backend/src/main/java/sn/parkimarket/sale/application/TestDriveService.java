package sn.parkimarket.sale.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.messaging.application.ContactUnlockSource;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.sale.domain.SaleException;
import sn.parkimarket.sale.domain.TestDrive;
import sn.parkimarket.sale.domain.TestDriveStatus;
import sn.parkimarket.sale.infrastructure.TestDriveRepository;

/**
 * F-CLI-31, F-PRO-40 : demande d'essai, confirmation ou autre date. Un essai confirmé ouvre l'échange des
 * coordonnées entre ce client et cet établissement (option C).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TestDriveService implements ContactUnlockSource {

    public static final String DUPLICATE = "TEST_DRIVE_ALREADY_OPEN";

    private final TestDriveRepository drives;
    private final PublicListingService listings;
    private final ParkingAccess parkings;
    private final SaleNotices notices;
    private final Clock clock;

    public record View(
            UUID id,
            UUID listingId,
            String listingTitle,
            String clientName,
            Instant proposedAt,
            Instant counterAt,
            Instant confirmedAt,
            TestDriveStatus status) {}

    // ----- client -----

    public View request(UUID clientId, UUID listingId, Instant at) {
        var sale = listings.saleOf(listingId);
        if (parkings.staffOf(sale.parkingId()).contains(clientId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SALE_OWN_ESTABLISHMENT", "C'est votre propre annonce.");
        }
        if (drives.existsByClientIdAndListingIdAndStatusIn(
                clientId, listingId, List.of(TestDriveStatus.DEMANDEE, TestDriveStatus.AUTRE_DATE))) {
            throw new ApiException(HttpStatus.CONFLICT, DUPLICATE, "Vous avez déjà une demande d'essai en cours.");
        }
        TestDrive drive =
                drives.saveAndFlush(guard(() -> new TestDrive(clientId, listingId, sale.parkingId(), at, now())));
        notices.toStaff(
                sale.parkingId(),
                "TEST_DRIVE_REQUESTED",
                "sale.testdrive.requested",
                notices.name(clientId),
                sale.title());
        return view(drive, sale.title(), null);
    }

    @Transactional(readOnly = true)
    public List<View> mine(UUID clientId) {
        return views(drives.findTop100ByClientIdOrderByCreatedAtDesc(clientId), false);
    }

    public View acceptOtherDate(UUID clientId, UUID id) {
        TestDrive drive = ofClient(clientId, id);
        guard(() -> {
            drive.acceptCounter();
            return drive;
        });
        notices.toStaff(
                drive.getParkingId(),
                "TEST_DRIVE_ANSWERED",
                "sale.testdrive.answered",
                notices.name(clientId),
                title(drive));
        return view(drive, title(drive), null);
    }

    public View refuseOtherDateOrCancel(UUID clientId, UUID id) {
        TestDrive drive = ofClient(clientId, id);
        guard(
                drive.getStatus() == TestDriveStatus.AUTRE_DATE
                        ? () -> {
                            drive.refuse();
                            return drive;
                        }
                        : () -> {
                            drive.cancel();
                            return drive;
                        });
        return view(drive, title(drive), null);
    }

    // ----- établissement -----

    @Transactional(readOnly = true)
    public List<View> forParking(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return views(drives.findTop100ByParkingIdOrderByCreatedAtDesc(parkingId), true);
    }

    public View confirm(UUID userId, UUID parkingId, UUID id) {
        TestDrive drive = ofParking(userId, parkingId, id);
        guard(() -> {
            drive.confirm(now());
            return drive;
        });
        notices.toClient(
                drive.getClientId(), "TEST_DRIVE_CONFIRMED", "sale.testdrive.confirmed", "/mes-achats", title(drive));
        return view(drive, title(drive), null);
    }

    public View refuse(UUID userId, UUID parkingId, UUID id) {
        TestDrive drive = ofParking(userId, parkingId, id);
        guard(() -> {
            drive.refuse();
            return drive;
        });
        notices.toClient(
                drive.getClientId(), "TEST_DRIVE_REFUSED", "sale.testdrive.refused", "/mes-achats", title(drive));
        return view(drive, title(drive), null);
    }

    public View propose(UUID userId, UUID parkingId, UUID id, Instant other) {
        TestDrive drive = ofParking(userId, parkingId, id);
        guard(() -> {
            drive.propose(other, now());
            return drive;
        });
        notices.toClient(
                drive.getClientId(), "TEST_DRIVE_OTHER_DATE", "sale.testdrive.other", "/mes-achats", title(drive));
        return view(drive, title(drive), null);
    }

    /** Option C : un essai confirmé ouvre les coordonnées. */
    @Override
    @Transactional(readOnly = true)
    public boolean unlocked(UUID clientId, UUID parkingId) {
        return drives.existsByClientIdAndParkingIdAndStatus(clientId, parkingId, TestDriveStatus.CONFIRMEE);
    }

    // ----- interne -----

    private List<View> views(List<TestDrive> found, boolean withClient) {
        Map<UUID, String> names = withClient
                ? notices.names(
                        found.stream().map(TestDrive::getClientId).distinct().toList())
                : Map.of();
        Map<UUID, String> listingTitles = listings.titles(
                found.stream().map(TestDrive::getListingId).distinct().toList());
        return found.stream()
                .map(drive -> view(drive, listingTitles.get(drive.getListingId()), names.get(drive.getClientId())))
                .toList();
    }

    private View view(TestDrive drive, String title, String client) {
        return new View(
                drive.getId(),
                drive.getListingId(),
                title,
                client,
                drive.getProposedAt(),
                drive.getCounterAt(),
                drive.getConfirmedAt(),
                drive.getStatus());
    }

    private String title(TestDrive drive) {
        return listings.titles(List.of(drive.getListingId())).get(drive.getListingId());
    }

    private TestDrive ofClient(UUID clientId, UUID id) {
        return drives.findById(id)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(SaleErrors::notFound);
    }

    private TestDrive ofParking(UUID userId, UUID parkingId, UUID id) {
        parkings.require(userId, parkingId, true);
        return drives.findById(id)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(SaleErrors::notFound);
    }

    private Instant now() {
        return clock.instant();
    }

    private static <T> T guard(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
    }
}
