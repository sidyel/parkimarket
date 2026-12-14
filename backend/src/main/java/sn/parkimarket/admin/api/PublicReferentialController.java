package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.ReferentialService;

/** Lecture publique des référentiels (11.2). */
@RestController
@RequestMapping("/api/v1/public/referentials")
@RequiredArgsConstructor
@Tag(name = "Referentials")
public class PublicReferentialController {

    private final ReferentialService referentials;

    @GetMapping(value = "/{type}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listReferential", summary = "Éléments d'un référentiel")
    public List<ReferentialItem> list(
            @Parameter(description = ReferentialPaths.VALUES) @PathVariable String type,
            @Parameter(description = "Marque (modèles) ou ville (quartiers)") @RequestParam(required = false)
                    UUID parentId) {
        return referentials.list(ReferentialPaths.type(type), parentId).stream()
                .map(ReferentialItem::of)
                .toList();
    }
}
