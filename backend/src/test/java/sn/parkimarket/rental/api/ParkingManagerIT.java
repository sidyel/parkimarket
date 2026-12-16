package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.SmsSender;
import sn.parkimarket.user.application.NewAccount;

/** F-PRO-04, matrice 2.1, SEC-03 : invitation, rattachement et désactivation d'un gestionnaire. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ParkingManagerIT extends MoneyIT {

    private static final String MANAGER = "+221775920011";
    private static final String NEWCOMER = "+221775920012";

    @MockitoBean
    private SmsSender sms;

    @BeforeEach
    void existingAccount() {
        clean();
        account(MANAGER, "CLIENT");
        clearInvocations(sms);
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM parking_manager_invitation_sends").update();
        jdbc.sql("DELETE FROM parking_managers").update();
    }

    private ResultActions invite(String as, UUID parkingId, String phone, List<UUID> others) throws Exception {
        return mvc.perform(post("/api/v1/owner/parkings/" + parkingId + "/managers")
                .header(HttpHeaders.AUTHORIZATION, token(as))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("phone", phone, "otherParkingIds", others))));
    }

    private ResultActions invite(String phone) throws Exception {
        return invite(OWNER, parking, phone, List.of());
    }

    private ResultActions answer(String as, UUID invitation, String answer) throws Exception {
        return mvc.perform(post("/api/v1/me/manager-invitations/" + invitation + "/" + answer)
                .header(HttpHeaders.AUTHORIZATION, token(as)));
    }

    private void acceptAll() throws Exception {
        for (UUID invitation : jdbc.sql(
                        "SELECT id FROM parking_managers WHERE phone = :p AND active AND user_id IS NULL")
                .param("p", MANAGER)
                .query(UUID.class)
                .list()) {
            answer(MANAGER, invitation, "accept").andExpect(status().isNoContent());
        }
    }

    /** Invite la personne qui a déjà un compte, puis elle accepte. */
    private void join() throws Exception {
        invite(MANAGER).andExpect(status().isOk());
        acceptAll();
    }

    private UUID rowOf(String phone) {
        return jdbc.sql("SELECT id FROM parking_managers WHERE phone = :p AND parking_id = :id")
                .param("p", phone)
                .param("id", parking)
                .query(UUID.class)
                .single();
    }

    private ResultActions remove(String phone, boolean everywhere) throws Exception {
        return mvc.perform(delete("/api/v1/owner/parkings/" + parking + "/managers/" + rowOf(phone))
                .param("everywhere", String.valueOf(everywhere))
                .header(HttpHeaders.AUTHORIZATION, token(OWNER)));
    }

    private ResultActions reservationsAs(String phone, UUID parkingId) throws Exception {
        return mvc.perform(get("/api/v1/owner/parkings/" + parkingId + "/reservations")
                .header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private UUID secondParking() {
        return jdbc.sql("INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)"
                        + " SELECT owner_id, type, 'Second', 'second-parc', phone, city_id, 'VALIDE' FROM parkings"
                        + " WHERE id = :id RETURNING id")
                .param("id", parking)
                .query(UUID.class)
                .single();
    }

    private boolean hasManagerRole(String phone) {
        return count("SELECT count(*) FROM user_roles r JOIN users u ON u.id = r.user_id"
                        + " WHERE r.role = 'MANAGER' AND u.phone = '" + phone + "'")
                > 0;
    }

    @Test
    void f_pro04_anExistingAccountIsAttachedOnlyAfterAccepting() throws Exception {
        invite(MANAGER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("INVITE"));

        // Les notifications partent en tâche de fond.
        verify(sms, org.mockito.Mockito.timeout(5_000)).send(eq(MANAGER), contains("/mes-notifications"));
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'MANAGER_INVITATION' AND user_id = '"
                        + id(MANAGER) + "'"))
                .isEqualTo(1);
        assertThat(hasManagerRole(MANAGER)).isFalse();
        reservationsAs(MANAGER, parking).andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/me/manager-invitations").header(HttpHeaders.AUTHORIZATION, token(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].establishment").isNotEmpty());
        acceptAll();

        assertThat(hasManagerRole(MANAGER)).isTrue();
        reservationsAs(MANAGER, parking).andExpect(status().isOk());
        mvc.perform(get("/api/v1/owner/workspace").header(HttpHeaders.AUTHORIZATION, token(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].owner").value(false))
                .andExpect(jsonPath("$[0].ninea").doesNotExist());
    }

    @Test
    void f_pro04_aRefusedInvitationGivesNoAccessAndLeavesTheTeam() throws Exception {
        invite(MANAGER).andExpect(status().isOk());
        UUID invitation = rowOf(MANAGER);

        answer(MANAGER, invitation, "refuse").andExpect(status().isNoContent());

        assertThat(hasManagerRole(MANAGER)).isFalse();
        answer(MANAGER, invitation, "accept").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/managers")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void sec03_onlyTheInvitedPersonAnswersAndOnlyWithAProvenNumber() throws Exception {
        invite(MANAGER).andExpect(status().isOk());
        UUID invitation = rowOf(MANAGER);

        answer(CLIENT, invitation, "accept").andExpect(status().isNotFound());
        answer(CLIENT, invitation, "refuse").andExpect(status().isNotFound());

        jdbc.sql("UPDATE users SET phone_verified = false WHERE phone = :p")
                .param("p", MANAGER)
                .update();
        answer(MANAGER, invitation, "accept").andExpect(status().isNotFound());
        assertThat(hasManagerRole(MANAGER)).isFalse();
    }

    @Test
    void f_pro04_anExpiredInvitationOrASuspendedEstablishmentCannotBeAccepted() throws Exception {
        invite(MANAGER).andExpect(status().isOk());
        UUID invitation = rowOf(MANAGER);

        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU' WHERE id = :id")
                .param("id", parking)
                .update();
        answer(MANAGER, invitation, "accept").andExpect(status().isNotFound());

        jdbc.sql("UPDATE parkings SET status = 'VALIDE' WHERE id = :id")
                .param("id", parking)
                .update();
        jdbc.sql("UPDATE parking_managers SET invitation_expires_at = now() - interval '1 minute'")
                .update();
        answer(MANAGER, invitation, "accept").andExpect(status().isNotFound());
        assertThat(hasManagerRole(MANAGER)).isFalse();
    }

    @Test
    void f_pro04_withoutAnAccountTheInvitationIsSentBySmsAndAppliesWhenThePhoneIsProven() throws Exception {
        invite(NEWCOMER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("INVITE"));
        verify(sms).send(eq(NEWCOMER), contains("/inscription"));

        users.create(new NewAccount("Fatou", "Sow", NEWCOMER, null, passwordEncoder.encode(PASSWORD), true, false));

        assertThat(hasManagerRole(NEWCOMER)).isTrue();
        reservationsAs(NEWCOMER, parking).andExpect(status().isOk());
    }

    @Test
    void sec03_anAccountThatDidNotProveTheInvitedNumberGetsNothing() throws Exception {
        invite(NEWCOMER).andExpect(status().isOk());

        // Inscription validée par e-mail : n'importe qui peut avoir écrit ce numéro dans le formulaire.
        users.create(new NewAccount(
                "Usurpateur", "X", NEWCOMER, "x@example.sn", passwordEncoder.encode(PASSWORD), false, true));

        assertThat(hasManagerRole(NEWCOMER)).isFalse();
        reservationsAs(NEWCOMER, parking).andExpect(status().isForbidden());
    }

    @Test
    void f_pro04_anExpiredInvitationNoLongerApplies() throws Exception {
        invite(NEWCOMER).andExpect(status().isOk());
        jdbc.sql("UPDATE parking_managers SET invitation_expires_at = now() - interval '1 minute'")
                .update();

        users.create(new NewAccount("Fatou", "Sow", NEWCOMER, null, passwordEncoder.encode(PASSWORD), true, false));

        assertThat(hasManagerRole(NEWCOMER)).isFalse();
    }

    @Test
    void f_pro04_oneInvitationCanCoverSeveralEstablishmentsWithASingleSms() throws Exception {
        UUID second = secondParking();

        invite(OWNER, parking, NEWCOMER, List.of(second)).andExpect(status().isOk());

        verify(sms, times(1)).send(eq(NEWCOMER), anyString());
        users.create(new NewAccount("Fatou", "Sow", NEWCOMER, null, passwordEncoder.encode(PASSWORD), true, false));
        reservationsAs(NEWCOMER, parking).andExpect(status().isOk());
        reservationsAs(NEWCOMER, second).andExpect(status().isOk());
    }

    @Test
    void sec03_aManagerSeesOnlyTheEstablishmentsTheyAreAttachedTo() throws Exception {
        UUID second = secondParking();
        join();

        reservationsAs(MANAGER, second).andExpect(status().isNotFound());
    }

    @Test
    void f_pro04_removingTheLastAccessTakesEffectAtOnceWithTheSameToken() throws Exception {
        join();
        String session = token(MANAGER);

        remove(MANAGER, false).andExpect(status().isNoContent());

        assertThat(hasManagerRole(MANAGER)).isFalse();
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/reservations")
                        .header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isForbidden());
    }

    @Test
    void f_pro04_removingOneEstablishmentKeepsTheOthersAndRemovingEverywhereDoesNot() throws Exception {
        UUID second = secondParking();
        invite(OWNER, parking, MANAGER, List.of(second)).andExpect(status().isOk());
        acceptAll();

        remove(MANAGER, false).andExpect(status().isNoContent());
        reservationsAs(MANAGER, parking).andExpect(status().isNotFound());
        reservationsAs(MANAGER, second).andExpect(status().isOk());

        join();
        remove(MANAGER, true).andExpect(status().isNoContent());
        assertThat(hasManagerRole(MANAGER)).isFalse();
    }

    @Test
    void f_pro04_aCancelledInvitationDoesNotApply() throws Exception {
        invite(NEWCOMER).andExpect(status().isOk());
        remove(NEWCOMER, false).andExpect(status().isNoContent());

        users.create(new NewAccount("Fatou", "Sow", NEWCOMER, null, passwordEncoder.encode(PASSWORD), true, false));

        assertThat(hasManagerRole(NEWCOMER)).isFalse();
    }

    @Test
    void sec03_aSuspendedOwnerTakesTheAccessOfTheirManagersWithThem() throws Exception {
        join();
        jdbc.sql("UPDATE users SET status = 'SUSPENDU' WHERE phone = :p")
                .param("p", OWNER)
                .update();

        reservationsAs(MANAGER, parking).andExpect(status().isNotFound());
    }

    @Test
    void f_pro04_onlyNumbersReachableBySmsCanBeInvited() throws Exception {
        invite("+33612345678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MANAGER_PHONE_NOT_SUPPORTED"));
        invite("12").andExpect(status().isBadRequest());
        verify(sms, never()).send(anyString(), any());
    }

    @Test
    void f_pro04_theOwnerCannotInviteThemselves() throws Exception {
        invite(OWNER)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MANAGER_SELF"));
    }

    @Test
    void sec03_anotherOwnersEstablishmentCannotBeSharedEvenAsASecondOne() throws Exception {
        UUID second = secondParking();
        jdbc.sql("UPDATE parkings SET owner_id = :other WHERE id = :id")
                .param("other", id(OTHER_OWNER))
                .param("id", second)
                .update();

        invite(OWNER, parking, NEWCOMER, List.of(second)).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM parking_managers")).isZero();
        verify(sms, never()).send(anyString(), any());
    }

    @Test
    void sec04_invitationSmsAreCappedPerDayWhateverTheLoop() throws Exception {
        jdbc.sql("UPDATE settings SET value = '2' WHERE key = 'managers.max_invitations_per_day'")
                .update();
        try {
            invite(NEWCOMER).andExpect(status().isOk());
            // Déjà invité : rien ne repart.
            invite(NEWCOMER).andExpect(status().isOk());
            remove(NEWCOMER, false).andExpect(status().isNoContent());
            invite(NEWCOMER).andExpect(status().isOk());
            remove(NEWCOMER, false).andExpect(status().isNoContent());
            invite(NEWCOMER)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("MANAGER_INVITATION_LIMIT"));
            verify(sms, times(2)).send(eq(NEWCOMER), anyString());
        } finally {
            jdbc.sql("UPDATE settings SET value = '10' WHERE key = 'managers.max_invitations_per_day'")
                    .update();
        }
    }

    @Test
    void r8_4_cashRecordedByAManagerCreatesTheCommissionOnTheOwner() throws Exception {
        join();

        cash(token(MANAGER), reserve("ESPECES", 0), 75_000).andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT owner_id FROM commissions")
                        .query(UUID.class)
                        .single())
                .isEqualTo(owner);
    }

    @Test
    void r13_2_managersAreToldWhenAClientCancels() throws Exception {
        join();
        String reservation = reserve("ESPECES", 0);

        action(token(CLIENT), "/api/v1/me/reservations/" + reservation + "/cancel")
                .andExpect(status().isOk());

        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_CANCELLED' AND user_id = '"
                        + id(MANAGER) + "'"))
                .isEqualTo(1);
    }
}
