package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import sn.parkimarket.finance.application.SettlementSheetService;

@Schema(name = "SettlementSheet")
public record SettlementSheetResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SettlementResponse settlement,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Ce que le règlement a soldé")
        List<Line> lines,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Document> documents) {

    @Schema(name = "SettlementLine")
    public record Line(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "REVERSEMENT ou COMMISSION")
            String kind,

            @Schema(description = "Numéro de la réservation")
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount) {}

    @Schema(name = "SettlementDocument")
    public record Document(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String contentType,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {}

    static SettlementSheetResponse of(SettlementSheetService.Sheet sheet) {
        return new SettlementSheetResponse(
                SettlementResponse.of(sheet.settlement(), sheet.reversed()),
                sheet.lines().stream()
                        .map(line -> new Line(line.kind(), line.reference(), line.amount()))
                        .toList(),
                sheet.documents().stream()
                        .map(document -> new Document(document.id(), document.contentType(), document.createdAt()))
                        .toList());
    }

    static ResponseEntity<byte[]> file(SettlementSheetService.File file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.type().getContentType()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("justificatif." + file.type().getExtension())
                                .build()
                                .toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }
}
