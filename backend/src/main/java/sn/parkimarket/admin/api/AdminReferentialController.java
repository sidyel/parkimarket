package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.ReferentialService;

/** Gestion des référentiels par l'administrateur (F-ADM-23). */
@RestController
@RequestMapping("/api/v1/admin/referentials")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminReferentials")
public class AdminReferentialController {

    private final ReferentialService referentials;

    @PostMapping(value = "/{type}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createReferential", summary = "Ajoute un élément")
    public ReferentialItem create(
            @Parameter(description = ReferentialPaths.VALUES) @PathVariable String type,
            @Valid @RequestBody ReferentialRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return ReferentialItem.of(
                referentials.create(ReferentialPaths.type(type), request.toData(), http.getRemoteAddr()));
    }

    @PutMapping(value = "/{type}/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateReferential", summary = "Modifie un élément ; son adresse ne change pas")
    public ReferentialItem update(
            @PathVariable String type,
            @PathVariable UUID id,
            @Valid @RequestBody ReferentialRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return ReferentialItem.of(
                referentials.update(ReferentialPaths.type(type), id, request.toData(), http.getRemoteAddr()));
    }

    @DeleteMapping("/{type}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteReferential", summary = "Supprime logiquement un élément inutilisé (RG-05)")
    public void delete(
            @PathVariable String type, @PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        referentials.delete(ReferentialPaths.type(type), id, http.getRemoteAddr());
    }
}
