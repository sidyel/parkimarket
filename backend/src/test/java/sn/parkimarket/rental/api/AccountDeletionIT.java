package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** F-CLI-06 : suppression du compte et fermeture d'un établissement, avec leurs refus. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AccountDeletionIT extends MoneyIT {

    @org.springframework.beans.factory.annotation.Autowired
    private sn.parkimarket.common.storage.FileStorage storage;

    private ResultActions deleteAccount(String token, String password) throws Exception {
        return mvc.perform(post("/api/v1/me/account/delete")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("password", password))));
    }

    private ResultActions closeParking(String token, String name) throws Exception {
        return mvc.perform(post("/api/v1/owner/parkings/" + parking + "/close")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("confirmName", name))));
    }

    private void finish(String reservation) {
        jdbc.sql("UPDATE reservations SET status = 'TERMINEE' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
    }

    private void owed() {
        jdbc.sql("""
                INSERT INTO payouts (parking_id, owner_id, transaction_type, transaction_id, amount, released_at)
                VALUES (:parking, :owner, 'LOCATION', gen_random_uuid(), 10000, now())
                """).param("parking", parking).param("owner", owner).update();
    }

    @Test
    void fCli06_aWrongPasswordDeletesNothing() throws Exception {
        deleteAccount(token(CLIENT), "MauvaisMotDePasse1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));

        assertThat(count("SELECT count(*) FROM users WHERE status = 'SUPPRIME'"))
                .isZero();
    }

    @Test
    void fCli06_aRentalInProgressBlocksTheDeletionAndTheCheckSaysWhy() throws Exception {
        paid(10);
        String client = token(CLIENT);

        mvc.perform(get("/api/v1/me/account/deletion-check").header(HttpHeaders.AUTHORIZATION, client))
                .andExpect(jsonPath("$.deletable").value(false))
                .andExpect(jsonPath("$.reasons[0]").value("OPEN_RENTAL"));
        deleteAccount(client, PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_DELETABLE"))
                .andExpect(jsonPath("$.reasons[0]").value("OPEN_RENTAL"));
        assertThat(count("SELECT count(*) FROM users WHERE status = 'SUPPRIME'"))
                .isZero();
    }

    @Test
    void fCli06_anAccountWithoutOpenBusinessIsAnonymizedAndTheFinancialHistoryStays() throws Exception {
        String reservation = paid(10);
        finish(reservation);
        UUID client = id(CLIENT);
        byte[] png = java.util.Base64.getDecoder()
                .decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");
        String file = storage.upload(
                sn.parkimarket.common.storage.Folders.identity(client),
                png,
                sn.parkimarket.common.storage.FileType.PNG,
                sn.parkimarket.common.storage.Visibility.PRIVATE);
        jdbc.sql("""
                INSERT INTO identity_documents (user_id, type, number, public_id, content_type, status)
                VALUES (:user, 'CNI', '1234567890123', :file, 'image/png', 'VALIDE')
                """).param("user", client).param("file", file).update();
        long payments = count("SELECT count(*) FROM payments");
        String clientToken = token(CLIENT);

        deleteAccount(clientToken, PASSWORD).andExpect(status().isNoContent());

        assertThat(jdbc.sql(
                                "SELECT first_name || ' ' || last_name || '|' || status || '|' || phone FROM users WHERE id = :id")
                        .param("id", client)
                        .query(String.class)
                        .single())
                .startsWith("Utilisateur supprimé|SUPPRIME|x")
                .doesNotContain(CLIENT);
        assertThat(count("SELECT count(*) FROM identity_documents WHERE number IS NOT NULL"))
                .isZero();
        // L'historique financier reste, rattaché au compte anonyme.
        assertThat(count("SELECT count(*) FROM payments")).isEqualTo(payments);
        assertThat(count("SELECT count(*) FROM reservations")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ACCOUNT_DELETED' AND entity_id = '" + client
                        + "'"))
                .isEqualTo(1);
        // Le numéro peut servir à un nouveau compte, et l'ancien ne se connecte plus.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", CLIENT, "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fCli06_anOwnerOwedMoneyAndWithAnOpenEstablishmentCannotDeleteTheAccount() throws Exception {
        owed();

        deleteAccount(token(OWNER), PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reasons[?(@ == 'MONEY_OWED_TO_YOU')]").exists())
                .andExpect(jsonPath("$.reasons[?(@ == 'ESTABLISHMENT_OPEN')]").exists());
    }

    @Test
    void fCli06_theLastSuperAdministratorCannotDeleteTheAccount() throws Exception {
        String phone = "+221775929999";
        jdbc.sql("DELETE FROM user_roles WHERE role = 'SUPER_ADMIN'").update();
        account(phone, "SUPER_ADMIN");

        deleteAccount(token(phone), PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reasons[0]").value("LAST_SUPER_ADMIN"));

        // Avec un second super-administrateur, la suppression redevient possible.
        account("+221775929998", "SUPER_ADMIN");
        deleteAccount(token(phone), PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void fCli06_closingAnEstablishmentNeedsItsNameAndRefusesWhileARentalIsOpen() throws Exception {
        String reservation = paid(10);
        String owner = token(OWNER);

        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/closure-check")
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.closable").value(false))
                .andExpect(jsonPath("$.reasons[0]").value("OPEN_RENTAL"));
        String name = jdbc.sql("SELECT name FROM parkings").query(String.class).single();
        closeParking(owner, name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_NOT_CLOSABLE"));

        finish(reservation);
        closeParking(owner, "Autre nom").andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM parkings WHERE deleted_at IS NOT NULL"))
                .isZero();
    }

    @Test
    void fCli06_aClosedEstablishmentDisappearsButItsHistoryStays() throws Exception {
        String reservation = paid(10);
        finish(reservation);
        assertThat(count("SELECT count(*) FROM visible_listings")).isEqualTo(1);
        String name = jdbc.sql("SELECT name FROM parkings").query(String.class).single();

        closeParking(token(OWNER), name.toUpperCase()).andExpect(status().isNoContent());

        assertThat(count("SELECT count(*) FROM parkings WHERE deleted_at IS NOT NULL"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM visible_listings")).isZero();
        assertThat(count("SELECT count(*) FROM reservations")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ESTABLISHMENT_CLOSED'"))
                .isEqualTo(1);
        // Une fois fermé, il ne bloque plus la suppression du compte du propriétaire.
        deleteAccount(token(OWNER), PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void fCli06_moneyOwedToTheEstablishmentBlocksItsClosureAndOnlyTheOwnerMayClose() throws Exception {
        owed();
        String name = jdbc.sql("SELECT name FROM parkings").query(String.class).single();

        closeParking(token(OWNER), name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reasons[0]").value("MONEY_OWED_TO_YOU"));
        closeParking(token(OTHER_OWNER), name).andExpect(status().is4xxClientError());
        closeParking(token(CLIENT), name).andExpect(status().isForbidden());
    }
}
