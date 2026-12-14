package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.parking.application.EstablishmentService;

/** F-ADM-11 : pièces d'un dossier. L'écran de validation vient à l'étape 2.4. */
@RestController
@RequestMapping("/api/v1/admin/establishments")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminEstablishments")
public class AdminEstablishmentDocumentController {

    private final EstablishmentService establishments;

    @GetMapping("/{id}/documents/{documentId}/content")
    @Operation(operationId = "downloadDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> document(
            @PathVariable UUID id, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return Documents.respond(establishments.documentForAdmin(id, documentId, http.getRemoteAddr()));
    }
}
