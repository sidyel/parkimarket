package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.pdf.PdfSheet;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.payment.application.PaymentLedger;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * Relevé des transactions d'un établissement (F-PRO-61) : une ligne par encaissement, avec le brut hors frais de
 * service, la commission au taux figé sur la réservation et le net. Réservé au propriétaire.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatementService {

    public record Line(
            Instant date, String reservation, String payment, String channel, long gross, long commission, long net) {}

    public record Statement(LocalDate from, LocalDate to, List<Line> lines, long gross, long commission, long net) {}

    private final ParkingAccess access;
    private final ParkingLookup parkings;
    private final PaymentLedger ledger;
    private final ReservationRepository reservations;
    private final MessageSource messages;
    private final Clock clock;

    /**
     * @param from premier jour inclus, à Dakar ; le premier du mois en cours par défaut
     * @param to dernier jour inclus ; aujourd'hui par défaut
     */
    public Statement of(UUID userId, UUID parkingId, LocalDate from, LocalDate to) {
        access.requireOwner(userId, parkingId, false);
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE);
        LocalDate last = to != null ? to : today;
        LocalDate first = from != null ? from : last.withDayOfMonth(1);
        if (last.isBefore(first)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "La fin de la période précède son début.");
        }
        Instant start = BusinessTime.toInstant(first.atStartOfDay());
        Instant end = BusinessTime.toInstant(last.plusDays(1).atStartOfDay());

        List<PaymentLedger.Entry> entries = ledger.ofParking(parkingId).stream()
                .filter(PaymentLedger.Entry::settledMoney)
                .toList();
        Map<UUID, Reservation> byId =
                reservations
                        .findAllById(entries.stream()
                                .map(PaymentLedger.Entry::transactionId)
                                .distinct()
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(Reservation::getId, Function.identity()));

        // La commission porte sur le cumul de la location : chaque ligne en prend sa part, sans perte d'arrondi.
        Map<UUID, Long> cumulated = new HashMap<>();
        List<Line> lines = new ArrayList<>();
        long gross = 0;
        long commission = 0;
        for (PaymentLedger.Entry entry : entries) {
            Reservation reservation = byId.get(entry.transactionId());
            if (reservation == null) {
                continue;
            }
            long base = base(entry, reservation);
            long before = cumulated.getOrDefault(entry.transactionId(), 0L);
            cumulated.put(entry.transactionId(), before + base);
            int rate = reservation.getCommissionRateBp();
            long share = CommissionCalculator.commission(before + base, rate, null)
                    - CommissionCalculator.commission(before, rate, null);
            if (entry.date().isBefore(start) || !entry.date().isBefore(end) || base == 0) {
                continue;
            }
            lines.add(new Line(
                    entry.date(),
                    reservation.getReference(),
                    entry.reference(),
                    entry.channel(),
                    base,
                    share,
                    base - share));
            gross += base;
            commission += share;
        }
        return new Statement(first, last, lines, gross, commission, gross - commission);
    }

    public byte[] pdf(UUID userId, UUID parkingId, LocalDate from, LocalDate to) {
        Statement statement = of(userId, parkingId, from, to);
        PdfSheet sheet = PdfSheet.landscape(text("title"));
        sheet.row(text("establishment"), parkings.nameOf(parkingId).orElse(""))
                .row(text("period"), statement.from() + "  -  " + statement.to());
        if (statement.lines().isEmpty()) {
            sheet.text(text("empty"));
        } else {
            sheet.heading(text("lines"))
                    .table(
                            new float[] {2, 3, 3, 2, 2, 2, 2},
                            List.of(
                                    text("date"),
                                    text("reservation"),
                                    text("payment"),
                                    text("channel"),
                                    text("gross"),
                                    text("commission"),
                                    text("net")),
                            statement.lines().stream()
                                    .map(line -> List.of(
                                            PdfSheet.day(line.date()),
                                            line.reservation(),
                                            line.payment(),
                                            messages.getMessage(
                                                    "pdf.receipt.channel." + line.channel(), null, Locale.FRENCH),
                                            PdfSheet.fcfa(line.gross()),
                                            PdfSheet.fcfa(line.commission()),
                                            PdfSheet.fcfa(line.net())))
                                    .toList());
        }
        sheet.heading(text("totals"))
                .row(text("gross"), PdfSheet.fcfa(statement.gross()))
                .row(text("commission"), PdfSheet.fcfa(statement.commission()))
                .row(text("net"), PdfSheet.fcfa(statement.net()));
        return sheet.finish();
    }

    /** Hors frais de service ; après un remboursement partiel, la part de frais suit la part gardée (8.7). */
    private static long base(PaymentLedger.Entry entry, Reservation reservation) {
        if (!"EN_LIGNE".equals(entry.mode())) {
            return entry.amount();
        }
        long kept = entry.amount() - entry.refunded();
        return kept * (entry.amount() - reservation.getServiceFee()) / entry.amount();
    }

    private String text(String key) {
        return messages.getMessage("pdf.statement." + key, null, Locale.FRENCH);
    }
}
