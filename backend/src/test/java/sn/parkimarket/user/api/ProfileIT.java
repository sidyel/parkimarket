package sn.parkimarket.user.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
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
import sn.parkimarket.user.application.TestImages;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-04 de bout en bout. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ProfileIT {

    private static final String PHONE = "+221771234567";
    private static final String OTHER = "+221781111111";
    private static final String PASSWORD = "Dakar2026";
    private static final Path UPLOADS = Path.of("target/test-uploads");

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

    private String token;

    @BeforeEach
    void signedIn() throws Exception {
        jdbc.sql("DELETE FROM users").update();
        account("Awa", PHONE);
        token = signIn(PHONE);
    }

    @Test
    void fCli04_updatesAndReadsTheProfile() throws Exception {
        update(profile("Awa", "1990-05-12", "fr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Dakar"))
                .andExpect(jsonPath("$.address").value("Rue 10"))
                .andExpect(jsonPath("$.birthDate").value("1990-05-12"));

        me().andExpect(jsonPath("$.city").value("Dakar"))
                .andExpect(jsonPath("$.locale").value("fr"))
                .andExpect(jsonPath("$.phone").value(PHONE));
    }

    @Test
    void fCli04_clearsTheOptionalFields() throws Exception {
        update(profile("Awa", "1990-05-12", "fr"));

        update(Map.of("firstName", "Awa", "lastName", "Diop", "locale", "fr", "city", "  "))
                .andExpect(jsonPath("$.city").doesNotExist())
                .andExpect(jsonPath("$.birthDate").doesNotExist());
    }

    @Test
    void fCli04_refusesImpossibleValues() throws Exception {
        update(profile("Awa", "2999-01-01", "fr")).andExpect(jsonPath("$.code").value("INVALID_BIRTH_DATE"));
        update(profile("Awa", "1850-01-01", "fr")).andExpect(jsonPath("$.code").value("INVALID_BIRTH_DATE"));
        update(profile("Awa", null, "xx")).andExpect(jsonPath("$.code").value("UNSUPPORTED_LOCALE"));
        update(profile(" ", null, "fr")).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void sec03_eachAccountOnlyChangesItself() throws Exception {
        account("Moussa", OTHER);
        Map<String, Object> body = profile("Fatou", null, "fr");
        body.put(
                "id",
                jdbc.sql("SELECT id FROM users WHERE phone = :phone")
                        .param("phone", OTHER)
                        .query(String.class)
                        .single());
        body.put("phone", "+221700000000");
        body.put("roles", new String[] {"ADMIN"});

        update(body)
                .andExpect(jsonPath("$.phone").value(PHONE))
                .andExpect(jsonPath("$.roles[0]").value("CLIENT"));

        assertThat(jdbc.sql("SELECT first_name FROM users WHERE phone = :phone")
                        .param("phone", OTHER)
                        .query(String.class)
                        .single())
                .isEqualTo("Moussa");
        mvc.perform(put("/api/v1/me").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/v1/me/photo").file(file(TestImages.png(4, 4))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sec06_storesThePhotoUnderARandomNameAndServesIt() throws Exception {
        String url =
                avatarUrl(upload(TestImages.jpegWithExif(60, 30, 1, "secret")).andExpect(status().isOk()));

        assertThat(url).matches("/api/v1/public/avatars/[0-9a-f-]{36}\\.jpg");
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=31536000, public, immutable"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        me().andExpect(jsonPath("$.avatarUrl").value(url));
    }

    @Test
    void fCli04_removesTheReplacedAndTheDeletedPhoto() throws Exception {
        String first = avatarUrl(upload(TestImages.png(10, 10)));
        String second = avatarUrl(upload(TestImages.png(12, 12)));

        assertThat(stored(first)).doesNotExist();
        assertThat(stored(second)).exists();

        mvc.perform(delete("/api/v1/me/photo").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.avatarUrl").doesNotExist());
        assertThat(stored(second)).doesNotExist();
        mvc.perform(get(second)).andExpect(status().isNotFound());
    }

    @Test
    void sec06_refusesAFileThatIsNotAPhoto() throws Exception {
        upload("<svg onload=alert(1)>".getBytes())
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_PHOTO"));
        me().andExpect(jsonPath("$.avatarUrl").doesNotExist());
    }

    @Test
    void sec06_followsTheSizeLimitFromTheSettings() throws Exception {
        setting("files.photo.max_bytes", "50");
        try {
            upload(TestImages.png(100, 100))
                    .andExpect(status().is(413))
                    .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        } finally {
            setting("files.photo.max_bytes", "5242880");
        }
    }

    @Test
    void sec06_servesNothingOutsideTheAvatars() throws Exception {
        // Refusé par le pare-feu HTTP avant même d'atteindre le contrôleur.
        mvc.perform(get("/api/v1/public/avatars/{name}", "..%2F..%2Fpom.xml")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/public/avatars/{name}", "pom.xml")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/avatars/{name}", "00000000-0000-0000-0000-000000000000.jpg"))
                .andExpect(status().isNotFound());
    }

    @Test
    void fCli04_offersTheLanguagesAndThePhotoLimit() throws Exception {
        mvc.perform(get("/api/v1/public/profile-options"))
                .andExpect(jsonPath("$.locales[0]").value("fr"))
                .andExpect(jsonPath("$.photoMaxBytes").value(5242880));
    }

    private void account(String firstName, String phone) {
        users.create(new NewAccount(firstName, "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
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

    private static Map<String, Object> profile(String firstName, String birthDate, String locale) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", firstName);
        body.put("lastName", "Diop");
        body.put("address", "Rue 10");
        body.put("city", "Dakar");
        body.put("birthDate", birthDate);
        body.put("locale", locale);
        return body;
    }

    private ResultActions me() throws Exception {
        return mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions update(Object body) throws Exception {
        return mvc.perform(put("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "../../moi.jpg", "image/jpeg", content);
    }

    private ResultActions upload(byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/me/photo").file(file(content)).header(HttpHeaders.AUTHORIZATION, token));
    }

    private String avatarUrl(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("avatarUrl")
                .asString();
    }

    private static Path stored(String url) {
        Path file = UPLOADS.resolve("avatars").resolve(url.substring(url.lastIndexOf('/') + 1));
        assertThat(Files.isDirectory(UPLOADS)).isTrue();
        return file;
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = :key")
                .param("value", value)
                .param("key", key)
                .update();
    }
}
