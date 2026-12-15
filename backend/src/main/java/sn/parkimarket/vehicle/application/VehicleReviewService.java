package sn.parkimarket.vehicle.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.ReferentialData;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.vehicle.application.VehicleViews.View;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocument;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/** Contrôle des documents et des modèles saisis librement (F-ADM-02). */
@Service
@RequiredArgsConstructor
@Transactional
public class VehicleReviewService {

    private final VehicleRepository vehicles;
    private final VehicleViews views;
    private final VehicleService vehicleService;
    private final ReferentialService referentials;
    private final AuditService audit;
    private final VehicleNotices notices;
    private final VehicleListings listings;

    @Transactional(readOnly = true)
    public View get(UUID id) {
        return views.of(views.find(id));
    }

    @Transactional(readOnly = true)
    public Page<View> missingModels(int size) {
        return vehicles.findByModelIdIsNullAndDeletedAtIsNull(PageRequest.of(0, size, Sort.by("createdAt", "id")))
                .map(views::of);
    }

    @Transactional(readOnly = true)
    public Page<View> pendingDocuments(int size) {
        return vehicles.withPendingDocuments(PageRequest.of(0, size, Sort.by("createdAt", "id")))
                .map(views::of);
    }

    public View approveDocument(UUID id, UUID documentId, String ip) {
        return decide(id, documentId, null, ip);
    }

    public View rejectDocument(UUID id, UUID documentId, String reason, String ip) {
        return decide(id, documentId, reason.strip(), ip);
    }

    public VehicleService.DocumentFile document(UUID id, UUID documentId, String ip) {
        views.find(id);
        return vehicleService.read(id, documentId, ip);
    }

    /** Faute de frappe ou variante : rattachement à un modèle existant. */
    public View attachModel(UUID id, UUID modelId, String ip) {
        var model = referentials
                .modelInfo(modelId)
                .filter(ReferentialService.ModelInfo::active)
                .orElseThrow(() -> invalid("modelId"));
        Vehicle vehicle = views.find(id);
        attach(vehicle, modelId, model.categoryId(), model.seats(), ip);
        return views.of(vehicle);
    }

    /**
     * Le modèle entre au référentiel ; les autres véhicules saisis avec la même marque et le même nom sont
     * rattachés aussi.
     */
    public View createModel(UUID id, String brandName, String modelName, UUID categoryId, Short seats, String ip) {
        Vehicle vehicle = views.find(id);
        if (vehicle.getModelId() != null) {
            throw attached();
        }
        UUID brandId = referentials.brandNamed(brandName, ip);
        UUID modelId = referentials
                .create(ReferentialType.MODELS, new ReferentialData(modelName, brandId, categoryId, null, seats), ip)
                .getId();
        List<Vehicle> alike = vehicles.findByModelIdIsNullAndDeletedAtIsNull(Pageable.unpaged()).stream()
                .filter(other -> other.getBrandName().equalsIgnoreCase(vehicle.getBrandName())
                        && other.getModelName().equalsIgnoreCase(vehicle.getModelName()))
                .toList();
        alike.forEach(other -> attach(other, modelId, categoryId, seats, ip));
        return views.of(vehicle);
    }

    private void attach(Vehicle vehicle, UUID modelId, UUID categoryId, Short seats, String ip) {
        try {
            vehicle.attachModel(modelId, categoryId, seats);
        } catch (IllegalStateException ex) {
            throw attached();
        }
        vehicles.saveAndFlush(vehicle);
        listings.vehicleChanged(vehicle);
        audit.record("VEHICLE_MODEL_ATTACHED", "VEHICLE", vehicle.getId(), null, null, ip);
    }

    private View decide(UUID id, UUID documentId, String reason, String ip) {
        Vehicle vehicle = views.find(id);
        VehicleDocument document = vehicleService.document(id, documentId);
        try {
            if (reason == null) {
                document.approve();
            } else {
                document.reject(reason);
            }
        } catch (IllegalStateException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, VehicleService.INVALID_TRANSITION, "Ce document est déjà contrôlé.");
        }
        audit.record(
                reason == null ? "VEHICLE_DOCUMENT_APPROVED" : "VEHICLE_DOCUMENT_REJECTED",
                "VEHICLE_DOCUMENT",
                documentId,
                null,
                null,
                ip);
        if (reason != null) {
            notices.documentRejected(vehicle, document);
        }
        return views.of(vehicle);
    }

    private static ApiException attached() {
        return new ApiException(
                HttpStatus.CONFLICT, VehicleService.INVALID_TRANSITION, "Ce véhicule a déjà un modèle.");
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Valeur invalide : " + field + ".");
    }
}
