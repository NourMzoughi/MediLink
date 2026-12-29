package tn.esprit.donsang;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sécurité Keycloak : 401 sans jeton, 403 si rôle insuffisant, accès selon le rôle. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BloodDonationSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private tn.esprit.donsang.client.UserClient users;

    @BeforeEach
    void identities() {
        for (String role : new String[]{"ADMIN","PATIENT","DOCTOR","VOLUNTEER"}) {
            org.mockito.Mockito.when(users.me("Bearer token-" + role))
                    .thenReturn(new tn.esprit.donsang.client.UserClient.Identity(1L,"sub-"+role,role,"ACTIVE"));
        }
    }

    private static JwtRequestPostProcessor role(String role) {
        return jwt().jwt(j -> j.subject("sub-"+role).tokenValue("token-"+role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private String campagneJson() {
        return """
            {"titre":"Campagne sécurité","type":"DON_DE_SANG","lieu":"Tunis",
             "dateDebut":"%s","dateFin":"%s","objectifDons":5}
            """.formatted(LocalDate.now(), LocalDate.now().plusDays(3));
    }

    @Test
    void sansJeton_401() throws Exception {
        mockMvc.perform(get("/api/campagnes"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/dons/statistiques")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/campagnes").contentType(MediaType.APPLICATION_JSON).content(campagneJson()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jetonInvalide_401() throws Exception {
        mockMvc.perform(get("/api/campagnes").header("Authorization", "Bearer faux-jeton"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tousLesRoles_consultentLesCampagnes() throws Exception {
        for (String r : new String[]{"ADMIN", "PATIENT", "DOCTOR", "VOLUNTEER"}) {
            mockMvc.perform(get("/api/campagnes").with(role(r))).andExpect(status().isOk());
        }
    }

    @Test
    void patientEtBenevole_nePeuventPasVoirLesDons_403() throws Exception {
        for (String r : new String[]{"PATIENT", "VOLUNTEER"}) {
            mockMvc.perform(get("/api/dons").with(role(r)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mockMvc.perform(get("/api/dons/donneur/1/eligibilite").with(role(r))).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/campagnes/1/dons").with(role(r))).andExpect(status().isForbidden());
        }
    }

    @Test
    void profilInactifOuIdentiteIncoherente_refuse() throws Exception {
        org.mockito.Mockito.when(users.me("Bearer token-PATIENT"))
                .thenReturn(new tn.esprit.donsang.client.UserClient.Identity(1L,"sub-PATIENT","PATIENT","SUSPENDED"));
        mockMvc.perform(get("/api/campagnes").with(role("PATIENT"))).andExpect(status().isForbidden());
        org.mockito.Mockito.when(users.me("Bearer token-ADMIN"))
                .thenReturn(new tn.esprit.donsang.client.UserClient.Identity(1L,"autre-sub","ADMIN","ACTIVE"));
        mockMvc.perform(get("/api/dons").with(role("ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void medecin_consulteLesDons_maisNeGerePas() throws Exception {
        mockMvc.perform(get("/api/dons/statistiques").with(role("DOCTOR"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/dons/donneur/1/eligibilite").with(role("DOCTOR"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/campagnes").with(role("DOCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(campagneJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/campagnes/1").with(role("DOCTOR"))).andExpect(status().isForbidden());
    }

    @Test
    void seulAdmin_creeUneCampagne() throws Exception {
        mockMvc.perform(post("/api/campagnes").with(role("PATIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(campagneJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/campagnes").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(campagneJson()))
                .andExpect(status().isCreated());
    }

    @Test
    void analyseIa_adminEtMedecin_seulement() throws Exception {
        mockMvc.perform(get("/api/dons/analyse-ia").with(role("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moteur").value("regles"))
                .andExpect(jsonPath("$.analyse").isNotEmpty());
        mockMvc.perform(get("/api/dons/analyse-ia").with(role("DOCTOR"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/dons/analyse-ia").with(role("PATIENT"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dons/analyse-ia")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerEtHealth_publics() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        // /actuator/health peut être DOWN (RabbitMQ absent en test) mais ne doit jamais demander de jeton
        mockMvc.perform(get("/actuator/health")).andExpect(result -> {
            int s = result.getResponse().getStatus();
            if (s == 401 || s == 403) throw new AssertionError("/actuator/health doit être public, statut " + s);
        });
    }
}
