package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.payment.application.AdminTransactionService;
import sn.parkimarket.payment.application.AdminTransactionService.Filter;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentMode;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.PaymentStatus;
import sn.parkimarket.payment.domain.TransactionType;

/** F-ADM-30 : toutes les transactions, avec filtres et export. */
@RestController
@RequestMapping("/api/v1/admin/transactions")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminTransactions")
public class AdminTransactionController {

    private final AdminTransactionService transactions;

    @Schema(name = "AdminTransaction")
    public record Item(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            TransactionType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentPurpose purpose,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentMode mode,

            PaymentChannel channel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Montant demandé, en FCFA")
            long amount,

            @Schema(description = "Paiement direct : montant réellement reçu")
            Long receivedAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long refundedAmount,

            String parkingName,
            String clientName) {

        static Item of(AdminTransactionService.Item item) {
            var payment = item.payment();
            return new Item(
                    payment.id(),
                    payment.reference(),
                    payment.createdAt(),
                    payment.type(),
                    payment.purpose(),
                    payment.mode(),
                    payment.channel(),
                    payment.status(),
                    payment.amount(),
                    payment.receivedAmount(),
                    payment.refundedAmount(),
                    item.parkingName(),
                    item.clientName());
        }
    }

    @Schema(name = "AdminTransactionPage")
    public record Page(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Item> items,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int page,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int pageSize) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listTransactions",
            summary = "Paiements, du plus récent au plus ancien ; filtres : établissement, période, type, mode, statut")
    public Page list(
            @RequestParam(required = false) UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) PaymentMode mode,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        var found = transactions.search(new Filter(parkingId, from, to, type, mode, status), page, size);
        return new Page(found.items().stream().map(Item::of).toList(), found.total(), found.page(), found.pageSize());
    }

    // POST : l'export écrit une ligne au journal d'audit.
    @PostMapping(value = "/export", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "exportTransactions",
            summary = "Toutes les lignes du filtre, pour le fichier CSV ; l'export est journalisé")
    public List<Item> export(
            @RequestParam(required = false) UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) PaymentMode mode,
            @RequestParam(required = false) PaymentStatus status,
            @Parameter(hidden = true) HttpServletRequest http) {
        return transactions.export(new Filter(parkingId, from, to, type, mode, status), http.getRemoteAddr()).stream()
                .map(Item::of)
                .toList();
    }
}
