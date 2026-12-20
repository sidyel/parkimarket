package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.application.PayoutService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.DisputeDecision;
import sn.parkimarket.rental.domain.DisputeSide;
import sn.parkimarket.rental.domain.DisputeStatus;
import sn.parkimarket.rental.domain.RentalDispute;
import sn.parkimarket.rental.domain.RentalDisputeFile;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.domain.ReturnFee;
import sn.parkimarket.rental.infrastructure.RentalDisputeFileRepository;
import sn.parkimarket.rental.infrastructure.RentalDisputeRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.rental.infrastructure.ReturnFeeRepository;

/**
 * F-CLI-54, F-ADM-40 : litige sur une location.
 *
 * <ul>
 *   <li>Le client ou l'établissement l'ouvre pendant la location ou dans le délai réglable après le retour (réglage
 *       {@code dispute.rental_window_hours}) ; motif et description sont obligatoires, les pièces non.
 *   <li>Il bloque les reversements pas encore réglés ; la libération des fonds attend la décision.
 *   <li>La décision de l'administrateur (motif obligatoire) rembourse, rejette ou note une retenue sur la caution ;
 *       si l'établissement a déjà été payé, le trop-perçu devient une dette déduite au règlement suivant.
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RentalDisputeService {

    public static final String TYPE = "RENTAL_DISPUTE";
    public static final String NOT_ALLOWED = "DISPUTE_NOT_ALLOWED";
    public static final String WINDOW_CLOSED = "DISPUTE_WINDOW_CLOSED";
    public static final String ALREADY_OPEN = "DISPUTE_ALREADY_OPEN";
    public static final String INVALID_DECISION = "DISPUTE_INVALID_DECISION";
    public static final String TOO_MANY_FILES = "DISPUTE_TOO_MANY_FILES";

    /** Ce que la personne saisit : un motif, une description, des pièces facultatives. */
    public record Statement(String reason, String description, List<byte[]> photos) {}

    /** Un litige et ses pièces privées, par auteur. */
    public record View(RentalDispute dispute, List<String> clientFiles, List<String> parkingFiles) {}

    private final ReservationRepository reservations;
    private final RentalDisputeRepository disputes;
    private final RentalDisputeFileRepository files;
    private final ReturnFeeRepository returnFees;
    private final ParkingAccess parkings;
    private final PayoutService payouts;
    private final CommissionService commissions;
    private final PaymentService payments;
    private final FundsReleaseService funds;
    private final AdminAlertService alerts;
    private final ReservationNotices notices;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final SettingService settings;
    private final Clock clock;

    // ----- ouverture -----

    public View openAsClient(UUID clientId, UUID reservationId, Statement statement) {
        Reservation reservation = lock(reservationId);
        if (!reservation.getClientId().equals(clientId)) {
            throw notFound();
        }
        return open(reservation, clientId, DisputeSide.CLIENT, statement);
    }

    public View openAsStaff(UUID userId, UUID reservationId, Statement statement) {
        Reservation reservation = lock(reservationId);
        parkings.require(userId, reservation.getParkingId(), true);
        return open(reservation, userId, DisputeSide.PARKING, statement);
    }

    private View open(Reservation reservation, UUID userId, DisputeSide side, Statement statement) {
        String reason = clean(statement.reason());
        String description = clean(statement.description());
        if (reason.isEmpty() || description.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Indiquez le motif et décrivez le problème.");
        }
        if (disputes.findByReservationIdAndStatus(reservation.getId(), DisputeStatus.OUVERT)
                .isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_OPEN, "Un litige est déjà ouvert sur cette location.");
        }
        var now = clock.instant();
        if (reservation.getStatus() == ReservationStatus.TERMINEE) {
            Duration window = Duration.ofHours(settings.getInt("dispute.rental_window_hours"));
            if (reservation.getReturnedAt() == null
                    || now.isAfter(reservation.getReturnedAt().plus(window))) {
                throw new ApiException(
                        HttpStatus.CONFLICT, WINDOW_CLOSED, "Le délai pour ouvrir un litige est dépassé.");
            }
        } else if (reservation.getStatus() != ReservationStatus.EN_COURS) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_ALLOWED, "Un litige s'ouvre pendant la location ou après le retour.");
        }
        reservation.openDispute();
        RentalDispute dispute = disputes.saveAndFlush(
                new RentalDispute(reservation.getId(), userId, side, truncate(reason, 120), description));
        List<String> stored = store(reservation.getId(), dispute.getId(), statement.photos(), side, 0);
        payouts.block(transactions(reservation));
        alerts.open(
                TYPE,
                "RESERVATION",
                reservation.getId(),
                reservation.getParkingId(),
                "Litige sur la location " + reservation.getReference() + " : " + truncate(reason, 120));
        notices.disputeOpened(reservation, side == DisputeSide.CLIENT);
        return side == DisputeSide.CLIENT ? new View(dispute, stored, List.of()) : new View(dispute, List.of(), stored);
    }

    /** L'autre partie donne sa version, avec des pièces si elle veut. */
    public View respondAsClient(UUID clientId, UUID reservationId, Statement statement) {
        Reservation reservation = lock(reservationId);
        if (!reservation.getClientId().equals(clientId)) {
            throw notFound();
        }
        return respond(reservation, DisputeSide.CLIENT, statement);
    }

    public View respondAsStaff(UUID userId, UUID reservationId, Statement statement) {
        Reservation reservation = lock(reservationId);
        parkings.require(userId, reservation.getParkingId(), true);
        return respond(reservation, DisputeSide.PARKING, statement);
    }

    private View respond(Reservation reservation, DisputeSide side, Statement statement) {
        RentalDispute dispute = disputes.findByReservationIdAndStatus(reservation.getId(), DisputeStatus.OUVERT)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, NOT_ALLOWED, "Aucun litige ouvert."));
        String text = clean(statement.description());
        if (dispute.getOpenedBySide() == side || text.isEmpty() || dispute.getResponse() != null) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_ALLOWED, "Seule l'autre partie répond, une fois, avec un texte.");
        }
        dispute.respond(text, clock.instant());
        List<String> stored = store(reservation.getId(), dispute.getId(), statement.photos(), side, 100);
        return side == DisputeSide.CLIENT ? new View(dispute, stored, List.of()) : new View(dispute, List.of(), stored);
    }

    // ----- lecture -----

    @Transactional(readOnly = true)
    public List<View> forClient(UUID clientId, UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId).orElseThrow(RentalDisputeService::notFound);
        if (!reservation.getClientId().equals(clientId)) {
            throw notFound();
        }
        return views(reservationId);
    }

    @Transactional(readOnly = true)
    public List<View> forStaff(UUID userId, UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId).orElseThrow(RentalDisputeService::notFound);
        parkings.require(userId, reservation.getParkingId(), false);
        return views(reservationId);
    }

    /** F-ADM-40 : l'administrateur lit les deux versions. */
    @Transactional(readOnly = true)
    public List<View> forAdmin(UUID reservationId) {
        reservations.findById(reservationId).orElseThrow(RentalDisputeService::notFound);
        return views(reservationId);
    }

    /** Délai restant pour ouvrir un litige, pour l'affichage (nul si fermé). */
    @Transactional(readOnly = true)
    public java.time.Instant openUntil(Reservation reservation) {
        if (reservation.getStatus() == ReservationStatus.EN_COURS) {
            return null;
        }
        if (reservation.getStatus() != ReservationStatus.TERMINEE || reservation.getReturnedAt() == null) {
            return null;
        }
        var until = reservation.getReturnedAt().plus(Duration.ofHours(settings.getInt("dispute.rental_window_hours")));
        return clock.instant().isAfter(until) ? null : until;
    }

    private List<View> views(UUID reservationId) {
        List<RentalDispute> list = disputes.findByReservationIdOrderByCreatedAt(reservationId);
        List<RentalDisputeFile> all = files.findByDisputeIdInOrderByPosition(
                list.stream().map(RentalDispute::getId).toList());
        return list.stream()
                .map(dispute -> new View(
                        dispute, ids(all, dispute, DisputeSide.CLIENT), ids(all, dispute, DisputeSide.PARKING)))
                .toList();
    }

    private static List<String> ids(List<RentalDisputeFile> all, RentalDispute dispute, DisputeSide side) {
        return all.stream()
                .filter(file -> file.getDisputeId().equals(dispute.getId()) && file.getAuthor() == side)
                .map(RentalDisputeFile::getFileId)
                .toList();
    }

    // ----- décision de l'administrateur -----

    /** Appelé par le traitement de l'alerte : le motif est obligatoire, le montant l'est pour un remboursement partiel. */
    public void decide(UUID reservationId, String choice, Long amount, String note) {
        Reservation reservation = lock(reservationId);
        RentalDispute dispute = disputes.findByReservationIdAndStatus(reservationId, DisputeStatus.OUVERT)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, NOT_ALLOWED, "Aucun litige ouvert."));
        DisputeDecision decision = DisputeDecision.valueOf(choice);
        var money = payments.onlineMoney(TransactionType.LOCATION, reservationId);
        long refundable = Math.max(0, money.paid() - money.refunded());
        long wanted = switch (decision) {
            case REMBOURSEMENT_TOTAL -> refundable;
            case REMBOURSEMENT_PARTIEL -> required(amount, refundable);
            case RETENUE_CAUTION -> required(amount, reservation.getDepositAmount());
            case REJET -> 0;
        };
        long refunded = 0;
        if (wanted > 0
                && (decision == DisputeDecision.REMBOURSEMENT_TOTAL
                        || decision == DisputeDecision.REMBOURSEMENT_PARTIEL)) {
            refunded =
                    payments.refundAmount(TransactionType.LOCATION, reservationId, wanted, RefundReason.RENTAL_DISPUTE);
        }
        long debt = 0;
        long credit = 0;
        if (refunded > 0) {
            // RG-21 : la commission suit ce que l'établissement garde ; la différence est son crédit.
            credit = funds.recalculateRetained(reservation);
            // L'établissement a peut-être déjà reçu plus que sa part : on retire ce qui est encore bloqué,
            // le reste devient une dette déduite au règlement suivant.
            long overpaid = funds.overpaid(reservation);
            long deducted = payouts.deductBlocked(List.of(reservationId), overpaid);
            debt = overpaid - deducted;
        }
        payouts.unblock(transactions(reservation));
        reservation.closeDispute();
        funds.release(reservation, 100);
        if (debt > 0) {
            commissions.recordDebt(
                    reservation.getParkingId(), parkings.ownerOf(reservation.getParkingId()), reservationId, debt);
        }
        dispute.decide(
                decision,
                decision == DisputeDecision.REMBOURSEMENT_TOTAL ? Long.valueOf(refunded) : amount,
                note,
                debt,
                credit,
                clock.instant());
        notices.disputeDecided(reservation, decision.name());
    }

    private static long required(Long amount, long max) {
        if (amount == null || amount <= 0 || amount > max) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, INVALID_DECISION, "Indiquez un montant valide pour cette décision.");
        }
        return amount;
    }

    // ----- outils -----

    /** La location et les frais de retour : les transactions dont les reversements sont suspendus. */
    private List<UUID> transactions(Reservation reservation) {
        List<UUID> ids = new ArrayList<>();
        ids.add(reservation.getId());
        returnFees
                .findByReservationId(reservation.getId())
                .map(ReturnFee::getId)
                .ifPresent(ids::add);
        return ids;
    }

    private List<String> store(UUID reservationId, UUID disputeId, List<byte[]> contents, DisputeSide side, int first) {
        if (contents.size() > settings.getInt("dispute.max_files")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TOO_MANY_FILES, "Trop de pièces jointes.");
        }
        List<String> stored = new ArrayList<>();
        int position = first;
        for (byte[] content : contents) {
            var photo = sanitizer.process(
                    content,
                    new ImageSanitizer.Limits(
                            settings.getInt("files.photo.max_bytes"),
                            settings.getInt("files.photo.max_pixels"),
                            settings.getInt("files.vehicle.max_side")));
            FileType type = FileType.valueOf(photo.type().name());
            String id = storage.upload(Folders.disputes(reservationId), photo.content(), type, Visibility.PRIVATE);
            Uploads.afterRollback(() -> storage.delete(id, type, Visibility.PRIVATE));
            files.save(new RentalDisputeFile(disputeId, id, side, position++));
            stored.add(id);
        }
        return stored;
    }

    private Reservation lock(UUID reservationId) {
        return reservations.lockById(reservationId).orElseThrow(RentalDisputeService::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }

    private static String clean(String text) {
        return text == null ? "" : text.strip();
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
