package sn.parkimarket.vehicle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-PRO-16 : import de véhicules par fichier CSV (aperçu, lignes valides importées, erreurs listées). */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class VehicleImportIT {

    private static final String OWNER = "+221771111211";
    private static final String OTHER = "+221772222322";
    private static final String PASSWORD = "Dakar2026";
    private static final String HEADER = "Marque;Modèle;Immatriculation;Année;Couleur;Carburant;Boîte;Places;Châssis\n";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String owner;
    private String other;
    private String parking;

    @BeforeEach
    void establishments() throws Exception {
        clear();
        account(OWNER);
        account(OTHER);
        owner = signIn(OWNER);
        other = signIn(OTHER);
        parking = establishment(OWNER, "Parc Fann");
    }

    @AfterEach
    void clear() {
        for (String table : new String[] {"notifications", "vehicles", "parkings", "audit_logs", "users"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
        jdbc.sql("UPDATE settings SET value = '500' WHERE key = 'vehicles.import_max_rows'")
                .update();
    }

    private ResultActions send(String token, String path, byte[] file, boolean preview) throws Exception {
        return mvc.perform(multipart("/api/v1/owner/parkings/" + parking + "/vehicles/import" + path)
                .file(new MockMultipartFile("file", "vehicules.csv", "text/csv", file))
                .param("preview", String.valueOf(preview))
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private long vehicles() {
        return jdbc.sql("SELECT count(*) FROM vehicles").query(Long.class).single();
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void fPro16_thePreviewCreatesNothingAndListsEveryLine() throws Exception {
        String file = HEADER
                + "Toyota;Hiace;DK-1111-AB;2020;Blanc;DIESEL;MANUELLE;15;\n"
                + "Toyota;Corolla;DK-2222-AB;2019;Gris;ESSENCE;AUTOMATIQUE;5;\n"
                + ";Yaris;DK-3333-AB;;;;;;\n";

        send(owner, "", utf8(file), true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value(true))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.valid").value(2))
                .andExpect(jsonPath("$.imported").value(0))
                .andExpect(jsonPath("$.rows[0].status").value("OK"))
                .andExpect(jsonPath("$.rows[0].knownModel").value(true))
                .andExpect(jsonPath("$.rows[2].status").value("ERREUR"))
                .andExpect(jsonPath("$.rows[2].reason").value("MISSING_BRAND"))
                .andExpect(jsonPath("$.rows[2].line").value(4));
        assertThat(vehicles()).isZero();
    }

    @Test
    void fPro16_validLinesAreImportedAndTheOthersListedWithTheirError() throws Exception {
        String file = HEADER
                + "Toyota;Hiace;DK-1111-AB;2020;Blanc;DIESEL;MANUELLE;;\n"
                + "Toyota;Corolla;;2019;;;;;\n"
                + "Toyota;Corolla;DK-2222-AB;1800;;;;;\n"
                + "Toyota;Corolla;DK-4444-AB;2019;;KEROSENE;;;\n"
                + "Lada;Niva;DK-5555-AB;2015;Vert;ESSENCE;MANUELLE;5;\n";

        send(owner, "", utf8(file), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.rows[1].reason").value("PLATE_OR_VIN_REQUIRED"))
                .andExpect(jsonPath("$.rows[2].reason").value("INVALID_NUMBER"))
                .andExpect(jsonPath("$.rows[3].reason").value("INVALID_FUEL"))
                .andExpect(jsonPath("$.unknownModels[0]").value("Lada Niva"));

        assertThat(vehicles()).isEqualTo(2);
        // Le modèle du référentiel prérempli la catégorie ; l'inconnu reste en saisie libre pour l'administrateur.
        assertThat(jdbc.sql("SELECT count(*) FROM vehicles WHERE model_id IS NOT NULL AND category_id IS NOT NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT brand_name || ' ' || model_name FROM vehicles WHERE model_id IS NULL")
                        .query(String.class)
                        .single())
                .isEqualTo("Lada Niva");
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/vehicles").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void fPro16_anUnregisteredVehicleNeedsItsChassisNumberOnly() throws Exception {
        String file = HEADER + "Toyota;Hiace;;2024;;;;;JTFSS22P000123456\n" + "Toyota;Hiace;;2024;;;;;\n";

        send(owner, "", utf8(file), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.rows[1].reason").value("PLATE_OR_VIN_REQUIRED"));
        assertThat(jdbc.sql("SELECT unregistered FROM vehicles")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void rg03_duplicatePlatesAreFlaggedInTheFileAndAgainstTheExistingVehicles() throws Exception {
        send(owner, "", utf8(HEADER + "Toyota;Hiace;DK-1111-AB;;;;;;\n"), false)
                .andExpect(jsonPath("$.imported").value(1));
        String file = HEADER
                + "Toyota;Hiace;dk 1111 ab;;;;;;\n"
                + "Toyota;Corolla;DK-2222-AB;;;;;;\n"
                + "Toyota;Corolla;DK2222AB;;;;;;\n";

        send(owner, "", utf8(file), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.rows[0].status").value("DOUBLON"))
                .andExpect(jsonPath("$.rows[0].reason").value("PLATE_TAKEN"))
                .andExpect(jsonPath("$.rows[1].status").value("OK"))
                .andExpect(jsonPath("$.rows[2].status").value("DOUBLON"));
        assertThat(vehicles()).isEqualTo(2);
    }

    @Test
    void fPro16_acceptsCommasAndWindows1252FilesFromExcel() throws Exception {
        String file = "Marque,Modèle,Immatriculation,Carburant\r\n"
                + "Toyota,Hiace,DK-1111-AB,Électrique\r\n"
                + "\"Citroën\",\"C4, Picasso\",DK-2222-AB,essence\r\n";

        send(owner, "", file.getBytes(Charset.forName("windows-1252")), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2));
        assertThat(jdbc.sql("SELECT brand_name || '/' || model_name FROM vehicles WHERE model_id IS NULL")
                        .query(String.class)
                        .single())
                .isEqualTo("Citroën/C4, Picasso");
    }

    @Test
    void fPro16_aFileOverTheLimitIsRefusedWhole() throws Exception {
        jdbc.sql("UPDATE settings SET value = '2' WHERE key = 'vehicles.import_max_rows'")
                .update();
        String file = HEADER
                + "Toyota;Hiace;DK-1111-AB;;;;;;\n"
                + "Toyota;Hiace;DK-2222-AB;;;;;;\n"
                + "Toyota;Hiace;DK-3333-AB;;;;;;\n";

        send(owner, "", utf8(file), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMPORT_TOO_MANY_ROWS"));
        assertThat(vehicles()).isZero();
    }

    @Test
    void fPro16_aFileWithoutTheBrandAndModelColumnsOrWithoutLinesIsRefused() throws Exception {
        send(owner, "", utf8("Plaque;Couleur\nDK-1111-AB;Blanc\n"), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMPORT_MISSING_COLUMNS"));
        send(owner, "", utf8(HEADER), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMPORT_EMPTY_FILE"));
    }

    @Test
    void sec06_theErrorFileCannotRunAFormulaInExcel() throws Exception {
        String file = HEADER
                + "=HYPERLINK(\"http://x\");Hiace;;;;;;;\n"
                + "+CMD|' /C calc'!A0;;DK-2222-AB;;;;;;\n"
                + "Toyota;Hiace;DK-3333-AB;;;;;;\n";

        String errors = send(owner, "/errors", utf8(file), true)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        // Seules les lignes refusées reviennent, avec leur numéro et la raison.
        assertThat(errors).contains("Ligne;Erreur").doesNotContain("DK-3333-AB");
        for (String line : errors.split("\r\n")) {
            for (String cell : line.split(";")) {
                assertThat(cell).doesNotStartWith("=").doesNotStartWith("+").doesNotStartWith("@");
            }
        }
        assertThat(errors).contains("'=HYPERLINK").contains("'+CMD");
    }

    @Test
    void fPro16_theTemplateIsDownloadable() throws Exception {
        String template = mvc.perform(get("/api/v1/owner/parkings/" + parking + "/vehicles/import/template")
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(template).contains("Marque;Modèle;Immatriculation");
        // Le fichier modèle, rempli tel quel, s'importe sans erreur.
        send(owner, "", template.getBytes(StandardCharsets.UTF_8), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1));
    }

    @Test
    void sec03_onlyTheEstablishmentOfTheFileCanImport() throws Exception {
        send(other, "", utf8(HEADER + "Toyota;Hiace;DK-1111-AB;;;;;;\n"), false).andExpect(status().is4xxClientError());
        mvc.perform(multipart("/api/v1/owner/parkings/" + parking + "/vehicles/import")
                        .file(new MockMultipartFile("file", "v.csv", "text/csv", utf8(HEADER))))
                .andExpect(status().isUnauthorized());
        assertThat(vehicles()).isZero();
    }

    private String establishment(String phone, String name) {
        return jdbc.sql("""
                        INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
                        SELECT u.id, 'PARKING', :name, :name, '+221338000000', c.id, 'VALIDE'
                        FROM users u, cities c WHERE u.phone = :phone AND c.name = 'Dakar'
                        RETURNING CAST(id AS text)
                        """)
                .param("name", name)
                .param("phone", phone)
                .query(String.class)
                .single();
    }

    private void account(String phone) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = 'OWNER' WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("phone", phone)
                .update();
    }

    private String signIn(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
