package sn.parkimarket.spot.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/**
 * F-CLI-43, F-PRO-36, F-PRO-53 : QR code d'une réservation de place, entrée et sortie du véhicule (par scan ou par
 * immatriculation), dépassement facturé à l'heure entamée au tarif horaire de la place, payé sur place ; la commission
 * en est due par l'établissement (comme tout paiement direct, 8.4).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotAccessService {

    public static final String QR_PREFIX = "PKP-";
    public static final String OUTSIDE_PERIOD = "OUTSIDE_PERIOD";
    public static final String NOT_ENTERABLE = "NOT_ENTERABLE";
    public static final String NOT_INSIDE = "NOT_INSIDE";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration HOUR = Duration.ofHours(1);

    /** Ce que le personnel voit après un scan ou une saisie de plaque, et ce qu'il peut faire. */
    public record Found(SpotBooking booking, ParkingSpot spot, String action) {}

    private final SpotBookingRepository bookings;
    private final ParkingSpotRepository spots;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final SpotNotices notices;
    private final SpotCashFollowUp followUp;
    private final Clock clock;

    /** Le contenu du QR code du client : un préfixe et un jeton opaque de 192 bits, jamais l'identifiant. */
    public String qrContent(UUID clientId, UUID bookingId) {
        SpotBooking booking = bookings.lockById(bookingId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (booking.getQrToken() == null) {
            booking.qrToken(Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(24)));
        }
        return QR_PREFIX + booking.getQrToken();
    }

    /** F-PRO-36 : un code inconnu ou d'un autre établissement donne la même réponse, « introuvable ». */
    @Transactional(readOnly = true)
    public Found scan(UUID staffId, UUID parkingId, String code) {
        parkings.require(staffId, parkingId, false);
        String token = code == null ? "" : code.strip();
        if (token.startsWith(QR_PREFIX)) {
            token = token.substring(QR_PREFIX.length());
        }
        SpotBooking booking = token.isEmpty()
                ? null
                : bookings.findByQrToken(token)
                        .filter(found -> found.getParkingId().equals(parkingId))
                        .orElse(null);
        if (booking == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        return found(booking);
    }

    /** F-PRO-53 : saisie de l'immatriculation à l'entrée ou à la sortie. */
    @Transactional(readOnly = true)
    public List<Found> byPlate(UUID staffId, UUID parkingId, String plate) {
        parkings.require(staffId, parkingId, false);
        if (plate == null || plate.isBlank()) {
            return List.of();
        }
        return bookings.openByPlate(parkingId, plate.trim()).stream()
                .map(this::found)
                .toList();
    }

    /** F-PRO-53 : le véhicule entre, pendant la période réservée. */
    public SpotBooking enter(UUID staffId, UUID bookingId) {
        SpotBooking booking = lock(staffId, bookingId);
        Instant now = clock.instant();
        if (booking.getStatus() != SpotBookingStatus.CONFIRMEE) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_ENTERABLE, "Cette réservation n'attend pas d'entrée.");
        }
        if (now.isBefore(booking.getStartAt()) || !now.isBefore(booking.getEndAt())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, OUTSIDE_PERIOD, "Le véhicule n'est pas dans la période réservée.");
        }
        booking.enter(now);
        return booking;
    }

    /**
     * F-PRO-53 : le véhicule sort. Au-delà de la fin réservée, chaque heure entamée est facturée au tarif horaire de la
     * place ; le montant est encaissé sur place et la commission en est due par l'établissement.
     */
    public SpotBooking exit(UUID staffId, UUID bookingId) {
        SpotBooking booking = lock(staffId, bookingId);
        if (booking.getStatus() != SpotBookingStatus.EN_COURS) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_INSIDE, "Ce véhicule n'est pas dans le parking.");
        }
        Instant now = clock.instant();
        int hours = overstayHours(booking.getEndAt(), now);
        ParkingSpot spot = spots.findById(booking.getSpotId()).orElseThrow();
        long amount = hours * hourlyPrice(spot);
        booking.exit(now, hours, amount);
        followUp.completed(booking);
        if (amount > 0) {
            collectOverstay(staffId, booking, amount, now);
            notices.overstay(booking, spot, hours, amount);
        }
        return booking;
    }

    /** Heures entamées au-delà de la fin : 61 minutes de retard font 2 heures. */
    static int overstayHours(Instant end, Instant exit) {
        if (!exit.isAfter(end)) {
            return 0;
        }
        long seconds = Duration.between(end, exit).getSeconds();
        return (int) ((seconds + HOUR.getSeconds() - 1) / HOUR.getSeconds());
    }

    /** Tarif horaire de la place ; à défaut, le prix du jour réparti sur 24 h, puis celui du mois sur 720 h (arrondi au-dessus). */
    static long hourlyPrice(ParkingSpot spot) {
        if (spot.getPricePerHour() != null) {
            return spot.getPricePerHour();
        }
        if (spot.getPricePerDay() != null) {
            return (spot.getPricePerDay() + 23) / 24;
        }
        return (spot.getPricePerMonth() + 719) / 720;
    }

    private void collectOverstay(UUID staffId, SpotBooking booking, long amount, Instant now) {
        payments.requestCash(
                TransactionType.FRAIS,
                booking.getId(),
                booking.getClientId(),
                booking.getParkingId(),
                PaymentPurpose.FRAIS_SUPPLEMENTAIRES,
                amount);
        var payment = payments.collectCash(
                TransactionType.FRAIS, booking.getId(), amount, PaymentChannel.ESPECES, staffId, now);
        commissions.recordDue(
                booking.getParkingId(),
                parkings.ownerOf(booking.getParkingId()),
                TransactionType.PLACE.name(),
                booking.getId(),
                payment.getId(),
                amount,
                booking.getCommissionRateBp(),
                CommissionCalculator.commission(amount, booking.getCommissionRateBp(), null));
    }

    private Found found(SpotBooking booking) {
        String action = booking.getStatus() == SpotBookingStatus.CONFIRMEE
                ? "ENTRY"
                : booking.getStatus() == SpotBookingStatus.EN_COURS ? "EXIT" : "NONE";
        return new Found(booking, spots.findById(booking.getSpotId()).orElseThrow(), action);
    }

    private SpotBooking lock(UUID staffId, UUID bookingId) {
        SpotBooking booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(staffId, booking.getParkingId(), true);
        return booking;
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
