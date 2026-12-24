package sn.parkimarket.vehicle.application;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.Referential;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleStatus;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/**
 * F-PRO-16 : import de véhicules par fichier CSV. Aperçu avant l'import ; les lignes valides sont importées, les autres
 * listées avec leur erreur (jamais « tout ou rien »). Seuls la marque, le modèle et l'immatriculation (ou le numéro de
 * châssis pour un véhicule non immatriculé) sont obligatoires, comme à la saisie (RG-03). Un modèle absent du
 * référentiel s'importe en saisie libre : il apparaît chez l'administrateur parmi les modèles à traiter (F-ADM-02).
 */
@Service
@RequiredArgsConstructor
public class VehicleImportService {

    public static final String TOO_MANY_ROWS = "IMPORT_TOO_MANY_ROWS";
    public static final String EMPTY_FILE = "IMPORT_EMPTY_FILE";
    public static final String MISSING_COLUMNS = "IMPORT_MISSING_COLUMNS";

    /** Colonnes du fichier modèle, dans l'ordre ; les noms sont comparés sans accent ni majuscule. */
    public static final List<String> TEMPLATE_HEADER = List.of(
            "Marque",
            "Modèle",
            "Immatriculation",
            "Année",
            "Couleur",
            "Carburant",
            "Boîte",
            "Places",
            "Portes",
            "Kilométrage",
            "Climatisation",
            "Version",
            "Châssis");

    private static final Map<String, List<String>> ALIASES = Map.ofEntries(
            Map.entry("brand", List.of("marque", "brand")),
            Map.entry("model", List.of("modele", "model")),
            Map.entry("plate", List.of("immatriculation", "plaque", "plate")),
            Map.entry("year", List.of("annee", "year")),
            Map.entry("color", List.of("couleur", "color")),
            Map.entry("fuel", List.of("carburant", "fuel")),
            Map.entry("gearbox", List.of("boite", "boite-de-vitesses", "gearbox")),
            Map.entry("seats", List.of("places", "seats")),
            Map.entry("doors", List.of("portes", "doors")),
            Map.entry("mileage", List.of("kilometrage", "mileage")),
            Map.entry("ac", List.of("climatisation", "clim")),
            Map.entry("trim", List.of("version", "finition")),
            Map.entry("vin", List.of("chassis", "vin", "numero-de-chassis")));

    public enum Status {
        /** Prête à importer, ou importée. */
        OK,
        ERREUR,
        /** Immatriculation ou châssis déjà enregistré, ou répété dans le fichier. */
        DOUBLON
    }

    /** Une ligne du fichier avec son résultat. {@code reason} est un code stable (affiché par l'écran). */
    public record RowResult(
            int line, Status status, String reason, String brand, String model, String plate, boolean knownModel) {}

    /**
     * @param preview vrai : rien n'a été créé
     * @param imported véhicules créés (0 en aperçu)
     * @param unknownModels « marque modèle » absents du référentiel, envoyés à l'administrateur
     */
    public record Result(
            boolean preview, int total, int valid, int imported, List<RowResult> rows, List<String> unknownModels) {}

    private final VehicleService vehicles;
    private final VehicleRepository repository;
    private final ReferentialService referentials;
    private final ParkingAccess parkings;
    private final SettingService settings;

    /** Le fichier modèle téléchargeable : en-têtes et une ligne d'exemple, séparateur « ; », UTF-8 avec BOM. */
    public byte[] template(UUID ownerId, UUID parkingId) {
        parkings.require(ownerId, parkingId, false);
        String sample = "Toyota;Corolla;DK-1234-AB;2020;Blanc;ESSENCE;AUTOMATIQUE;5;4;45000;oui;;";
        String text = "\uFEFF" + String.join(";", TEMPLATE_HEADER) + "\r\n" + sample + "\r\n";
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Lit le fichier, contrôle chaque ligne, et crée les lignes valides sauf en aperçu. */
    public Result run(UUID ownerId, UUID parkingId, byte[] content, boolean preview) {
        parkings.require(ownerId, parkingId, true);
        List<Checked> checked = check(content);
        List<String> unknown = new ArrayList<>(new LinkedHashSet<>(checked.stream()
                .filter(row -> row.details != null && !row.result.knownModel())
                .map(row -> row.result.brand() + " " + row.result.model())
                .toList()));
        List<RowResult> results = new ArrayList<>();
        int imported = 0;
        int valid = 0;
        for (Checked row : checked) {
            RowResult result = row.result;
            if (row.details != null) {
                valid++;
                if (!preview) {
                    try {
                        vehicles.create(ownerId, parkingId, row.details);
                        imported++;
                    } catch (ApiException ex) {
                        // Pris entre l'aperçu et l'import (ou deux lignes concurrentes) : la ligne est listée en
                        // erreur.
                        result = new RowResult(
                                result.line(),
                                Status.DOUBLON,
                                ex.getCode(),
                                result.brand(),
                                result.model(),
                                result.plate(),
                                result.knownModel());
                    }
                }
            }
            results.add(result);
        }
        return new Result(preview, checked.size(), valid, imported, results, unknown);
    }

    /**
     * Le fichier des lignes refusées, avec leur numéro et la raison, prêt à corriger puis à renvoyer. Les cellules qui
     * commencent par {@code =}, {@code +}, {@code -}, {@code @} sont protégées contre l'exécution par Excel.
     */
    public byte[] errorFile(UUID ownerId, UUID parkingId, byte[] content) {
        parkings.require(ownerId, parkingId, true);
        CsvTable table = CsvTable.parse(content);
        Map<Integer, CsvTable.Row> byLine = new HashMap<>();
        table.rows().forEach(row -> byLine.put(row.line(), row));
        StringBuilder out = new StringBuilder("\uFEFF");
        List<String> header = new ArrayList<>(table.header());
        header.add("Ligne");
        header.add("Erreur");
        out.append(join(header)).append("\r\n");
        for (RowResult row : run(ownerId, parkingId, content, true).rows()) {
            if (row.status() == Status.OK) {
                continue;
            }
            List<String> cells = new ArrayList<>(byLine.get(row.line()).cells());
            while (cells.size() < table.header().size()) {
                cells.add("");
            }
            cells.add(String.valueOf(row.line()));
            cells.add(message(row.reason()));
            out.append(join(cells)).append("\r\n");
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private record Checked(RowResult result, Vehicle.Details details) {}

    private List<Checked> check(byte[] content) {
        CsvTable table = CsvTable.parse(content);
        if (table.header().isEmpty() || table.rows().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, EMPTY_FILE, "Le fichier ne contient aucun véhicule.");
        }
        if (table.rows().size() > settings.getInt("vehicles.import_max_rows")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    TOO_MANY_ROWS,
                    "Le fichier dépasse " + settings.getInt("vehicles.import_max_rows") + " lignes.");
        }
        Map<String, Integer> columns = columns(table.header());
        if (!columns.containsKey("brand") || !columns.containsKey("model")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    MISSING_COLUMNS,
                    "Le fichier doit avoir au moins les colonnes Marque et Modèle.");
        }
        Catalog catalog = catalog();
        Set<String> seenPlates = new HashSet<>();
        Set<String> seenVins = new HashSet<>();
        List<Checked> checked = new ArrayList<>();
        for (CsvTable.Row row : table.rows()) {
            checked.add(checkRow(row, columns, catalog, seenPlates, seenVins));
        }
        return checked;
    }

    private Checked checkRow(
            CsvTable.Row row,
            Map<String, Integer> columns,
            Catalog catalog,
            Set<String> seenPlates,
            Set<String> seenVins) {
        Function<String, String> cell = key -> {
            Integer index = columns.get(key);
            return index == null || index >= row.cells().size()
                    ? ""
                    : row.cells().get(index).strip();
        };
        String brand = cell.apply("brand");
        String model = cell.apply("model");
        String plateText = cell.apply("plate");
        String vinText = cell.apply("vin");
        UUID modelId = catalog.model(brand, model);
        boolean known = modelId != null;
        Function<String, Checked> failure = reason ->
                new Checked(new RowResult(row.line(), Status.ERREUR, reason, brand, model, plateText, known), null);
        if (brand.isEmpty()) {
            return failure.apply("MISSING_BRAND");
        }
        if (model.isEmpty()) {
            return failure.apply("MISSING_MODEL");
        }
        String plate = Vehicle.normalize(plateText);
        String vin = Vehicle.normalize(vinText);
        boolean unregistered = plate == null;
        if (unregistered && vin == null) {
            return failure.apply("PLATE_OR_VIN_REQUIRED");
        }
        Integer year = integer(cell.apply("year"));
        Integer seats = integer(cell.apply("seats"));
        Integer doors = integer(cell.apply("doors"));
        Integer mileage = integer(cell.apply("mileage"));
        if (invalid(cell.apply("year"), year, 1950, 2100)
                || invalid(cell.apply("seats"), seats, 1, 100)
                || invalid(cell.apply("doors"), doors, 1, 10)
                || invalid(cell.apply("mileage"), mileage, 0, 5_000_000)) {
            return failure.apply("INVALID_NUMBER");
        }
        Fuel fuel = fuel(cell.apply("fuel"));
        if (!cell.apply("fuel").isEmpty() && fuel == null) {
            return failure.apply("INVALID_FUEL");
        }
        Gearbox gearbox = gearbox(cell.apply("gearbox"));
        if (!cell.apply("gearbox").isEmpty() && gearbox == null) {
            return failure.apply("INVALID_GEARBOX");
        }
        // RG-03 : une immatriculation ou un châssis n'existe qu'une fois (dans le fichier comme dans la base).
        String duplicate = null;
        if (plate != null && (!seenPlates.add(plate) || repository.plateTaken(plate, null, VehicleStatus.VENDU))) {
            duplicate = "PLATE_TAKEN";
        } else if (vin != null && (!seenVins.add(vin) || repository.vinTaken(vin, null, VehicleStatus.VENDU))) {
            duplicate = "VIN_TAKEN";
        }
        if (duplicate != null) {
            return new Checked(
                    new RowResult(row.line(), Status.DOUBLON, duplicate, brand, model, plateText, known), null);
        }
        Boolean airConditioning = yesNo(cell.apply("ac"));
        Vehicle.Details details = new Vehicle.Details(
                modelId,
                brand,
                model,
                null,
                emptyToNull(cell.apply("trim")),
                year,
                plate == null ? null : plateText,
                unregistered,
                vin == null ? null : vinText,
                emptyToNull(cell.apply("color")),
                fuel,
                gearbox,
                seats,
                doors,
                mileage,
                airConditioning,
                Set.of());
        return new Checked(new RowResult(row.line(), Status.OK, null, brand, model, plateText, known), details);
    }

    /** Les marques et modèles du référentiel, retrouvés sans tenir compte des accents ni des majuscules. */
    private Catalog catalog() {
        Map<String, UUID> brands = new HashMap<>();
        for (Referential brand : referentials.list(ReferentialType.BRANDS, null)) {
            brands.put(Slugs.of(brand.getName()), brand.getId());
        }
        Map<String, UUID> models = new HashMap<>();
        for (Referential model : referentials.list(ReferentialType.MODELS, null)) {
            models.put(model.getParentId() + "|" + Slugs.of(model.getName()), model.getId());
        }
        return new Catalog(brands, models);
    }

    private record Catalog(Map<String, UUID> brands, Map<String, UUID> models) {

        UUID model(String brand, String model) {
            UUID brandId = brands.get(Slugs.of(brand));
            return brandId == null ? null : models.get(brandId + "|" + Slugs.of(model));
        }
    }

    private static Map<String, Integer> columns(List<String> header) {
        Map<String, Integer> found = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String name = Slugs.of(header.get(i));
            for (Map.Entry<String, List<String>> alias : ALIASES.entrySet()) {
                if (alias.getValue().contains(name)) {
                    found.putIfAbsent(alias.getKey(), i);
                }
            }
        }
        return found;
    }

    private static Integer integer(String value) {
        if (value.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(value.replaceAll("[\\s\\u00a0\\u202f.]", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** Une valeur écrite mais illisible ou hors limites ; une cellule vide est permise (facultatif). */
    private static boolean invalid(String text, Integer value, int min, int max) {
        return !text.isEmpty() && (value == null || value < min || value > max);
    }

    private static Fuel fuel(String value) {
        return switch (Slugs.of(value)) {
            case "essence" -> Fuel.ESSENCE;
            case "diesel", "gasoil" -> Fuel.DIESEL;
            case "hybride" -> Fuel.HYBRIDE;
            case "electrique" -> Fuel.ELECTRIQUE;
            default -> null;
        };
    }

    private static Gearbox gearbox(String value) {
        return switch (Slugs.of(value)) {
            case "manuelle", "manuel" -> Gearbox.MANUELLE;
            case "automatique", "auto" -> Gearbox.AUTOMATIQUE;
            default -> null;
        };
    }

    private static Boolean yesNo(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "oui", "yes", "1", "true" -> Boolean.TRUE;
            case "non", "no", "0", "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }

    private static String join(List<String> cells) {
        return String.join(
                ";", cells.stream().map(cell -> CsvTable.safe(cell, ';')).toList());
    }

    static String message(String reason) {
        return switch (reason) {
            case "MISSING_BRAND" -> "Marque manquante";
            case "MISSING_MODEL" -> "Modèle manquant";
            case "PLATE_OR_VIN_REQUIRED" -> "Immatriculation manquante (ou châssis pour un véhicule non immatriculé)";
            case "INVALID_NUMBER" -> "Nombre invalide (année, places, portes ou kilométrage)";
            case "INVALID_FUEL" -> "Carburant inconnu (essence, diesel, hybride, électrique)";
            case "INVALID_GEARBOX" -> "Boîte inconnue (manuelle, automatique)";
            case "PLATE_TAKEN" -> "Immatriculation déjà enregistrée ou répétée dans le fichier";
            case "VIN_TAKEN" -> "Numéro de châssis déjà enregistré ou répété dans le fichier";
            default -> "Ligne refusée";
        };
    }
}
