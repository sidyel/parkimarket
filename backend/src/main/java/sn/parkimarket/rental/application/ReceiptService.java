package sn.parkimarket.rental.application;

import java.time.Clock;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.pdf.PdfSheet;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.payment.application.PaymentLedger;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.UserService;

/** Reçu PDF d'une réservation, pour le client (F-CLI-24, F-CLI-50) et pour l'établissement (F-PRO-34). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReceiptService {

    public static final String NO_RECEIPT = "RECEIPT_NOT_AVAILABLE";

    private static final Set<ReservationStatus> NOTHING_TO_SHOW = Set.of(ReservationStatus.EN_ATTENTE_PAIEMENT);

    public record Receipt(String filename, byte[] pdf) {}

    private final ReservationRepository reservations;
    private final ReservationService listings;
    private final ParkingAccess access;
    private final ParkingLookup parkings;
    private final PaymentLedger ledger;
    private final UserService users;
    private final MessageSource messages;
    private final Clock clock;

    public Receipt forClient(UUID clientId, UUID reservationId) {
        return render(reservations
                .findById(reservationId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(ReceiptService::notFound));
    }

    public Receipt forEstablishment(UUID userId, UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId).orElseThrow(ReceiptService::notFound);
        access.require(userId, reservation.getParkingId(), false);
        return render(reservation);
    }

    private Receipt render(Reservation r) {
        if (NOTHING_TO_SHOW.contains(r.getStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NO_RECEIPT, "Le reçu sera disponible une fois la réservation payée.");
        }
        PdfSheet sheet = PdfSheet.portrait(text("title") + " " + r.getReference());
        sheet.row(text("issued"), PdfSheet.day(clock.instant()))
                .row(text("establishment"), parkings.nameOf(r.getParkingId()).orElse(""))
                .row(
                        text("client"),
                        users.displayNames(java.util.List.of(r.getClientId())).getOrDefault(r.getClientId(), ""))
                .row(text("vehicle"), listings.titleOf(r.getListingId()))
                .row(text("start"), PdfSheet.dateTime(r.getStartAt()))
                .row(text("end"), PdfSheet.dateTime(r.getEndAt()))
                .row(text("status"), text("status." + r.getStatus().name()));

        sheet.heading(text("price")).row(text("rental"), PdfSheet.fcfa(r.getBaseAmount()));
        if (r.getChauffeurAmount() > 0) {
            sheet.row(text("chauffeur"), PdfSheet.fcfa(r.getChauffeurAmount()));
        }
        r.getOptions().forEach(option -> sheet.row(option.name(), PdfSheet.fcfa(option.amount())));
        if (r.getDiscountAmount() > 0) {
            sheet.row(text("discount"), "- " + PdfSheet.fcfa(r.getDiscountAmount()));
        }
        if (r.getServiceFee() > 0) {
            sheet.row(text("serviceFee"), PdfSheet.fcfa(r.getServiceFee()));
        }
        sheet.row(text("total"), PdfSheet.fcfa(r.getTotalAmount()));
        if (r.getDepositAmount() > 0) {
            sheet.row(text("deposit"), PdfSheet.fcfa(r.getDepositAmount()));
        }

        sheet.heading(text("payments"));
        boolean any = false;
        for (PaymentLedger.Entry entry : ledger.ofTransaction(r.getId())) {
            if (entry.settledMoney()) {
                sheet.row(
                        PdfSheet.day(entry.date()) + "  " + text("channel." + entry.channel()) + "  "
                                + entry.reference(),
                        PdfSheet.fcfa(entry.amount()));
                if (entry.refunded() > 0) {
                    sheet.row(text("refunded"), "- " + PdfSheet.fcfa(entry.refunded()));
                }
                any = true;
            } else if ("EN_ATTENTE_ESPECES".equals(entry.status())) {
                sheet.row(text("due"), PdfSheet.fcfa(entry.amount()));
                any = true;
            }
        }
        if (!any) {
            sheet.text(text("noPayment"));
        }
        return new Receipt("recu-" + r.getReference() + ".pdf", sheet.finish());
    }

    private String text(String key) {
        return messages.getMessage("pdf.receipt." + key, null, Locale.FRENCH);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
