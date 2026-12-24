package sn.parkimarket.vehicle.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.vehicle.application.VehicleImportService;
import sn.parkimarket.vehicle.application.VehicleImportService.Result;
import sn.parkimarket.vehicle.application.VehicleImportService.RowResult;
import sn.parkimarket.vehicle.application.VehicleImportService.Status;

/**
 * F-PRO-16 : import de véhicules par fichier CSV, avec un modèle téléchargeable. Volontairement sans
 * {@code @RequiresFeature} : l'import n'a pas de drapeau (décision du 23/12/2026).
 */
@RestController
@RequestMapping("/api/v1/owner/parkings/{pid}/vehicles/import")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerVehicles")
public class OwnerVehicleImportController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final VehicleImportService imports;

    @Schema(name = "VehicleImportRow")
    public record Row(
            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Numéro de ligne du fichier (1 = en-tête)")
            int line,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Status status,

            @Schema(description = "Code de l'erreur ; absent pour une ligne valide")
            String reason,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String brand,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String model,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String plate,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Modèle trouvé dans le référentiel")
            boolean knownModel) {

        static Row of(RowResult row) {
            return new Row(
                    row.line(), row.status(), row.reason(), row.brand(), row.model(), row.plate(), row.knownModel());
        }
    }

    @Schema(name = "VehicleImportResult")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Vrai : aucun véhicule n'a été créé")
            boolean preview,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int valid,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int imported,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Row> rows,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Modèles absents du référentiel : envoyés à l'administrateur")
            List<String> unknownModels) {

        static Response of(Result result) {
            return new Response(
                    result.preview(),
                    result.total(),
                    result.valid(),
                    result.imported(),
                    result.rows().stream().map(Row::of).toList(),
                    result.unknownModels());
        }
    }

    @GetMapping(value = "/template")
    @Operation(operationId = "downloadVehicleImportTemplate", summary = "Fichier modèle à remplir (CSV)")
    public ResponseEntity<byte[]> template(@PathVariable UUID pid) {
        return download("modele-import-vehicules.csv", imports.template(user(), pid));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "importVehicles",
            summary = "Contrôle un fichier CSV (aperçu) ou importe ses lignes valides")
    public Response run(
            @PathVariable UUID pid,
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "preview", defaultValue = "true") boolean preview)
            throws IOException {
        return Response.of(imports.run(user(), pid, file.getBytes(), preview));
    }

    @PostMapping(value = "/errors", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(operationId = "downloadVehicleImportErrors", summary = "Fichier des lignes refusées, à corriger")
    public ResponseEntity<byte[]> errors(@PathVariable UUID pid, @RequestParam("file") MultipartFile file)
            throws IOException {
        return download("lignes-refusees.csv", imports.errorFile(user(), pid, file.getBytes()));
    }

    private static ResponseEntity<byte[]> download(String name, byte[] content) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name).build().toString())
                .body(content);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
