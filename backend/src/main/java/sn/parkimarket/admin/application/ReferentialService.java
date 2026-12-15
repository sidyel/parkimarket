package sn.parkimarket.admin.application;

import java.time.Clock;
import java.util.Comparator;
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
import sn.parkimarket.admin.domain.Brand;
import sn.parkimarket.admin.domain.Category;
import sn.parkimarket.admin.domain.City;
import sn.parkimarket.admin.domain.District;
import sn.parkimarket.admin.domain.Equipment;
import sn.parkimarket.admin.domain.Referential;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.admin.domain.VehicleModel;
import sn.parkimarket.admin.infrastructure.BrandRepository;
import sn.parkimarket.admin.infrastructure.CategoryRepository;
import sn.parkimarket.admin.infrastructure.CityRepository;
import sn.parkimarket.admin.infrastructure.DistrictRepository;
import sn.parkimarket.admin.infrastructure.EquipmentRepository;
import sn.parkimarket.admin.infrastructure.ReferentialRepository;
import sn.parkimarket.admin.infrastructure.VehicleModelRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.text.Slugs;

/** Marques, modèles, catégories, villes, quartiers et équipements (F-ADM-23). */
@Service
@RequiredArgsConstructor
@Transactional
public class ReferentialService {

    public static final String DUPLICATE = "REFERENTIAL_DUPLICATE";
    public static final String IN_USE = "REFERENTIAL_IN_USE";

    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final VehicleModelRepository models;
    private final CityRepository cities;
    private final DistrictRepository districts;
    private final EquipmentRepository equipments;
    private final AuditService audit;
    private final Clock clock;

    /** Éléments non supprimés : les catégories dans leur ordre, le reste par nom. */
    @Transactional(readOnly = true)
    public List<Referential> list(ReferentialType type, UUID parentId) {
        Comparator<Referential> order = type == ReferentialType.CATEGORIES
                ? Comparator.comparingInt(item -> ((Category) item).getPosition())
                : Comparator.comparing(item -> Slugs.of(item.getName()));
        return repository(type).findByDeletedAtIsNull().stream()
                .filter(item -> parentId == null || parentId.equals(item.getParentId()))
                .map(Referential.class::cast)
                .sorted(order)
                .toList();
    }

    /** Ville, même retirée du référentiel : des établissements la portent encore. */
    @Transactional(readOnly = true)
    public Referential city(UUID id) {
        return cities.findById(id).orElseThrow();
    }

    /** Modèle avec sa marque, même retiré du référentiel : des véhicules le portent encore. */
    @Transactional(readOnly = true)
    public Optional<ModelInfo> modelInfo(UUID id) {
        return models.findById(id)
                .map(model -> new ModelInfo(
                        brands.findById(model.getBrandId()).orElseThrow().getName(),
                        model.getName(),
                        model.getCategoryId(),
                        model.getSeats(),
                        model.getDeletedAt() == null));
    }

    /** La marque de ce nom, créée si elle n'existe pas encore. */
    public UUID brandNamed(String name, String ip) {
        String wanted = clean(name);
        return brands.findByDeletedAtIsNull().stream()
                .filter(brand -> brand.getName().equalsIgnoreCase(wanted))
                .map(Referential::getId)
                .findFirst()
                .orElseGet(() -> create(ReferentialType.BRANDS, new ReferentialData(wanted, null, null, null, null), ip)
                        .getId());
    }

    public Referential create(ReferentialType type, ReferentialData data, String ip) {
        String name = clean(data.name());
        UUID parentId = switch (type) {
            case MODELS -> existing(brands, data.parentId(), "parentId").getId();
            case DISTRICTS -> existing(cities, data.parentId(), "parentId").getId();
            default -> null;
        };
        requireUnique(type, null, parentId, name);
        Referential created = switch (type) {
            case BRANDS -> new Brand(name);
            case EQUIPMENTS -> new Equipment(name);
            case CATEGORIES -> new Category(name, newSlug(type, null, name), nextPosition());
            case CITIES -> new City(name, newSlug(type, null, name), region(data));
            case DISTRICTS -> new District(parentId, name, newSlug(type, parentId, name));
            case MODELS -> {
                VehicleModel model = new VehicleModel(parentId, category(data), name);
                model.setUsualSeats(data.seats());
                yield model;
            }
        };
        Referential saved = save(type, created);
        record("REFERENTIAL_CREATED", type, saved.getId(), null, snapshot(saved), ip);
        return saved;
    }

    public Referential update(ReferentialType type, UUID id, ReferentialData data, String ip) {
        Referential item = find(type, id);
        Map<String, Object> before = snapshot(item);
        String name = clean(data.name());
        requireUnique(type, id, item.getParentId(), name);
        item.rename(name);
        if (item instanceof City city) {
            city.moveTo(region(data));
        }
        if (item instanceof VehicleModel model) {
            model.classify(category(data));
            model.setUsualSeats(data.seats());
        }
        Referential saved = save(type, item);
        record("REFERENTIAL_UPDATED", type, id, before, snapshot(saved), ip);
        return saved;
    }

    public void delete(ReferentialType type, UUID id, String ip) {
        Referential item = find(type, id);
        boolean used = switch (type) {
            case BRANDS -> models.existsByBrandIdAndDeletedAtIsNull(id);
            case CATEGORIES -> models.existsByCategoryIdAndDeletedAtIsNull(id);
            case CITIES -> districts.existsByCityIdAndDeletedAtIsNull(id);
            default -> false;
        };
        if (used) {
            throw new ApiException(HttpStatus.CONFLICT, IN_USE, "Cet élément est encore utilisé par d'autres.");
        }
        Map<String, Object> before = snapshot(item);
        item.delete(clock.instant());
        record("REFERENTIAL_DELETED", type, id, before, null, ip);
    }

    private ReferentialRepository<? extends Referential> repository(ReferentialType type) {
        return switch (type) {
            case CATEGORIES -> categories;
            case BRANDS -> brands;
            case MODELS -> models;
            case CITIES -> cities;
            case DISTRICTS -> districts;
            case EQUIPMENTS -> equipments;
        };
    }

    private Referential save(ReferentialType type, Referential item) {
        try {
            return switch (item) {
                case Category category -> categories.saveAndFlush(category);
                case Brand brand -> brands.saveAndFlush(brand);
                case VehicleModel model -> models.saveAndFlush(model);
                case City city -> cities.saveAndFlush(city);
                case District district -> districts.saveAndFlush(district);
                case Equipment equipment -> equipments.saveAndFlush(equipment);
                default -> throw new IllegalStateException("Référentiel inconnu : " + type);
            };
        } catch (DataIntegrityViolationException ex) {
            // Deux créations simultanées : l'index unique tranche.
            throw duplicate();
        }
    }

    private Referential find(ReferentialType type, UUID id) {
        return repository(type)
                .findByIdAndDeletedAtIsNull(id)
                .map(Referential.class::cast)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Élément introuvable."));
    }

    private static <T extends Referential> T existing(ReferentialRepository<T> repository, UUID id, String field) {
        if (id == null) {
            throw invalid(field);
        }
        return repository.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> invalid(field));
    }

    private UUID category(ReferentialData data) {
        return existing(categories, data.categoryId(), "categoryId").getId();
    }

    private static String region(ReferentialData data) {
        String region = data.region() == null ? "" : data.region().strip();
        if (region.isEmpty() || region.length() > 80) {
            throw invalid("region");
        }
        return region;
    }

    private static String clean(String name) {
        String cleaned = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (Slugs.of(cleaned).isEmpty() || cleaned.length() > 80) {
            throw invalid("name");
        }
        return cleaned;
    }

    private void requireUnique(ReferentialType type, UUID id, UUID parentId, String name) {
        boolean taken = repository(type).findByDeletedAtIsNull().stream()
                .anyMatch(other -> !other.getId().equals(id)
                        && Objects.equals(other.getParentId(), parentId)
                        && other.getName().equalsIgnoreCase(name));
        if (taken) {
            throw duplicate();
        }
    }

    private String newSlug(ReferentialType type, UUID parentId, String name) {
        String slug = Slugs.of(name);
        boolean taken = repository(type).findByDeletedAtIsNull().stream()
                .anyMatch(other -> Objects.equals(other.getParentId(), parentId) && slug.equals(other.getSlug()));
        if (taken) {
            throw duplicate();
        }
        return slug;
    }

    private int nextPosition() {
        return categories.findByDeletedAtIsNull().stream()
                        .mapToInt(Category::getPosition)
                        .max()
                        .orElse(0)
                + 1;
    }

    private void record(
            String action,
            ReferentialType type,
            UUID id,
            Map<String, Object> before,
            Map<String, Object> after,
            String ip) {
        audit.record(action, type.name(), id, before, after, ip);
    }

    private static Map<String, Object> snapshot(Referential item) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("name", item.getName());
        if (item.getParentId() != null) {
            values.put("parentId", item.getParentId().toString());
        }
        if (item.getCategoryId() != null) {
            values.put("categoryId", item.getCategoryId().toString());
        }
        if (item.getSeats() != null) {
            values.put("seats", item.getSeats());
        }
        if (item.getRegion() != null) {
            values.put("region", item.getRegion());
        }
        return values;
    }

    private static ApiException duplicate() {
        return new ApiException(HttpStatus.CONFLICT, DUPLICATE, "Un élément de ce nom existe déjà.");
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Valeur invalide : " + field + ".");
    }

    /** @param active faux pour un modèle retiré du référentiel */
    public record ModelInfo(String brandName, String name, UUID categoryId, Short seats, boolean active) {}
}
