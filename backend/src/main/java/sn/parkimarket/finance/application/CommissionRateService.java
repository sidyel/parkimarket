package sn.parkimarket.finance.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.money.Money;
import sn.parkimarket.finance.domain.CommissionRate;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.finance.infrastructure.CommissionRateRepository;
import sn.parkimarket.parking.application.ParkingLookup;

/**
 * Taux de commission (F-ADM-31, section 8.2). Aucun taux n'est écrit dans le code : tout vient de
 * `commission_rates`. Le taux d'une transaction se lit à sa création et se copie sur elle ; un changement
 * de taux ne touche donc aucune transaction existante.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommissionRateService {

    public static final String RATE_OVERLAP = "RATE_OVERLAP";
    public static final String RATE_NOT_REMOVABLE = "RATE_NOT_REMOVABLE";

    public enum Status {
        ACTIVE,
        SCHEDULED,
        ENDED
    }

    /** Taux à copier sur la transaction. */
    public record Applied(UUID id, CommissionType type, int rateBp, Long cap) {}

    public record Entry(
            UUID id,
            CommissionType type,
            UUID parkingId,
            String parkingName,
            int rateBp,
            Long cap,
            Instant validFrom,
            Instant validTo,
            Status status) {}

    private final CommissionRateRepository rates;
    private final ParkingLookup parkings;
    private final AuditService audit;
    private final Clock clock;

    /** Taux en vigueur maintenant : celui de l'établissement s'il en a un, sinon le taux par défaut. */
    public Applied resolve(CommissionType type, UUID parkingId) {
        return rateAt(type, parkingId, clock.instant());
    }

    public Applied rateAt(CommissionType type, UUID parkingId, Instant at) {
        CommissionRate rate = (parkingId == null
                        ? Optional.<CommissionRate>empty()
                        : rates.activeFor(type, parkingId, at))
                .or(() -> rates.activeDefault(type, at))
                .orElseThrow(() -> new IllegalStateException("Aucun taux de commission " + type + " à cette date"));
        return new Applied(rate.getId(), rate.getTransactionType(), rate.getRateBp(), rate.getCap());
    }

    /**
     * @param history avec les taux terminés
     */
    public List<Entry> list(CommissionType type, UUID parkingId, boolean history) {
        Instant now = clock.instant();
        List<CommissionRate> all = rates.findAllByOrderByTransactionTypeAscValidFromDesc();
        Map<UUID, String> names = parkings.namesOf(all.stream()
                .map(CommissionRate::getParkingId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return all.stream()
                .filter(rate -> type == null || rate.getTransactionType() == type)
                .filter(rate -> parkingId == null || parkingId.equals(rate.getParkingId()))
                .map(rate -> entry(rate, names.get(rate.getParkingId()), now))
                .filter(entry -> history || entry.status() != Status.ENDED)
                .toList();
    }

    /**
     * Crée un taux : il s'applique tout de suite, ou à la date d'effet donnée (dans le futur). Il ferme le taux
     * en vigueur et remplace tout taux déjà programmé pour le même type et le même établissement.
     */
    @Transactional
    public Entry create(CommissionType type, UUID parkingId, int rateBp, Long cap, Instant effectiveFrom, String ip) {
        Instant now = clock.instant();
        Instant from = effectiveFrom == null ? now : effectiveFrom;
        if (from.isBefore(now)) {
            throw invalid("La date d'effet ne peut pas être dans le passé.");
        }
        validate(type, rateBp, cap);
        String parkingName = null;
        if (parkingId != null) {
            parkingName = parkings.nameOf(parkingId)
                    .orElseThrow(() ->
                            new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Établissement introuvable."));
        }

        try {
            for (CommissionRate scheduled : chain(type, parkingId)) {
                if (!scheduled.getValidFrom().isBefore(now)) {
                    audit.record(
                            "COMMISSION_RATE_REMOVED",
                            "COMMISSION_RATE",
                            scheduled.getId(),
                            snapshot(scheduled),
                            null,
                            ip);
                    rates.delete(scheduled);
                }
            }
            rates.flush();

            CommissionRate current = chain(type, parkingId).stream()
                    .filter(rate -> rate.appliesAt(now))
                    .findFirst()
                    .orElse(null);
            if (current != null) {
                current.endAt(from);
                rates.flush();
            }

            CommissionRate created = rates.saveAndFlush(new CommissionRate(type, parkingId, rateBp, cap, from));
            audit.record(
                    "COMMISSION_RATE_CREATED",
                    "COMMISSION_RATE",
                    created.getId(),
                    current == null ? null : snapshot(current),
                    snapshot(created),
                    ip);
            return entry(created, parkingName, now);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, RATE_OVERLAP, "Ce taux chevauche un autre taux.", ex);
        }
    }

    /**
     * Retire un taux programmé (le taux précédent reprend), ou met fin au taux propre à un établissement
     * (le taux par défaut s'applique de nouveau). Le taux par défaut et l'historique restent.
     */
    @Transactional
    public void remove(UUID id, String ip) {
        Instant now = clock.instant();
        CommissionRate rate = rates.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Taux introuvable."));
        Map<String, Object> before = snapshot(rate);
        if (!rate.getValidFrom().isBefore(now)) {
            List<CommissionRate> chain = chain(rate.getTransactionType(), rate.getParkingId());
            CommissionRate previous = chain.stream()
                    .filter(other -> other != rate
                            && other.getValidTo() != null
                            && other.getValidTo().equals(rate.getValidFrom()))
                    .findFirst()
                    .orElse(null);
            Instant end = rate.getValidTo();
            rates.delete(rate);
            rates.flush();
            if (previous != null) {
                previous.endAt(end);
            }
        } else if (rate.appliesAt(now) && rate.getParkingId() != null) {
            rate.endAt(now);
        } else {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    RATE_NOT_REMOVABLE,
                    "Ce taux ne peut pas être supprimé : créez un nouveau taux pour le remplacer.");
        }
        audit.record("COMMISSION_RATE_REMOVED", "COMMISSION_RATE", id, before, null, ip);
    }

    private List<CommissionRate> chain(CommissionType type, UUID parkingId) {
        return new ArrayList<>(parkingId == null ? rates.defaultChain(type) : rates.chainFor(type, parkingId));
    }

    private static void validate(CommissionType type, int rateBp, Long cap) {
        if (rateBp < 0 || rateBp > Money.FULL_RATE) {
            throw invalid("Le taux doit être compris entre 0 % et 100 %.");
        }
        if (cap != null && cap <= 0) {
            throw invalid("Le plafond doit être positif.");
        }
        if (cap != null && type != CommissionType.VENTE) {
            throw invalid("Seule la commission de vente a un plafond.");
        }
    }

    private static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, detail);
    }

    private static Entry entry(CommissionRate rate, String parkingName, Instant now) {
        Status status = rate.getValidFrom().isAfter(now)
                ? Status.SCHEDULED
                : rate.appliesAt(now) ? Status.ACTIVE : Status.ENDED;
        return new Entry(
                rate.getId(),
                rate.getTransactionType(),
                rate.getParkingId(),
                parkingName,
                rate.getRateBp(),
                rate.getCap(),
                rate.getValidFrom(),
                rate.getValidTo(),
                status);
    }

    private static Map<String, Object> snapshot(CommissionRate rate) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("type", rate.getTransactionType().name());
        values.put(
                "parkingId",
                rate.getParkingId() == null ? null : rate.getParkingId().toString());
        values.put("rateBp", rate.getRateBp());
        values.put("cap", rate.getCap());
        values.put("validFrom", rate.getValidFrom().toString());
        values.put(
                "validTo", rate.getValidTo() == null ? null : rate.getValidTo().toString());
        return values;
    }
}
