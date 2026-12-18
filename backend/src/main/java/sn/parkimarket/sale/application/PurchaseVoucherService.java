package sn.parkimarket.sale.application;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.pdf.PdfSheet;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.payment.application.PaymentLedger;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;
import sn.parkimarket.user.application.UserService;

/** F-CLI-34, F-CLI-35 : bon de vente PDF d'un achat conclu, pour le client et pour l'établissement. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PurchaseVoucherService {

    public static final String NO_VOUCHER = "VOUCHER_NOT_AVAILABLE";

    public record Voucher(String filename, byte[] pdf) {}

    private final PurchaseHoldRepository holds;
    private final PublicListingService listings;
    private final ParkingAccess access;
    private final ParkingLookup parkings;
    private final PaymentLedger ledger;
    private final UserService users;
    private final MessageSource messages;
    private final Clock clock;

    /** Référence lisible d'un achat, tirée de son identifiant. */
    public static String reference(UUID id) {
        return "ACH-" + id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    public Voucher forClient(UUID clientId, UUID id) {
        return render(holds.findById(id)
                .filter(hold -> hold.getClientId().equals(clientId))
                .orElseThrow(SaleErrors::notFound));
    }

    public Voucher forEstablishment(UUID userId, UUID parkingId, UUID id) {
        access.require(userId, parkingId, false);
        return render(holds.findById(id)
                .filter(hold -> hold.getParkingId().equals(parkingId))
                .orElseThrow(SaleErrors::notFound));
    }

    private Voucher render(PurchaseHold hold) {
        if (hold.getStatus() != PurchaseStatus.CONCLUE) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NO_VOUCHER, "Le bon de vente est disponible une fois la vente conclue.");
        }
        String ref = reference(hold.getId());
        PdfSheet sheet = PdfSheet.portrait(text("title") + " " + ref);
        sheet.row(text("issued"), PdfSheet.day(clock.instant()))
                .row(text("establishment"), parkings.nameOf(hold.getParkingId()).orElse(""))
                .row(
                        text("client"),
                        users.displayNames(List.of(hold.getClientId())).getOrDefault(hold.getClientId(), ""))
                .row(
                        text("vehicle"),
                        listings.titles(List.of(hold.getListingId())).get(hold.getListingId()))
                .row(text("concludedOn"), PdfSheet.day(hold.getConcludedAt()));
        sheet.heading(text("price"))
                .row(text("listedPrice"), PdfSheet.fcfa(hold.getListedPrice()))
                .row(text("finalPrice"), PdfSheet.fcfa(hold.getFinalPrice()))
                .row(text("deposit"), PdfSheet.fcfa(hold.getDepositAmount()));
        if (hold.getBalanceAmount() != null && hold.getBalanceAmount() > 0) {
            sheet.row(text("balance"), PdfSheet.fcfa(hold.getBalanceAmount()))
                    .row(text("balanceMode"), text("mode." + hold.getBalanceMode()));
        }
        sheet.heading(text("payments"));
        boolean any = false;
        for (PaymentLedger.Entry entry : ledger.ofTransaction(hold.getId())) {
            if (entry.settledMoney()) {
                sheet.row(
                        PdfSheet.day(entry.date()) + "  " + text("channel." + entry.channel()) + "  "
                                + entry.reference(),
                        PdfSheet.fcfa(entry.amount()));
                if (entry.refunded() > 0) {
                    sheet.row(text("refunded"), "- " + PdfSheet.fcfa(entry.refunded()));
                }
                any = true;
            }
        }
        if (!any) {
            sheet.text(text("noPayment"));
        }
        sheet.text(text("legal"));
        return new Voucher("bon-de-vente-" + ref + ".pdf", sheet.finish());
    }

    private String text(String key) {
        return messages.getMessage("pdf.voucher." + key, null, Locale.FRENCH);
    }
}
