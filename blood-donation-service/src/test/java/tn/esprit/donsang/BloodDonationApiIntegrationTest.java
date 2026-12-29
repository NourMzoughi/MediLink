package tn.esprit.donsang;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.donsang.entity.CampagneSante;
import tn.esprit.donsang.entity.Don;
import tn.esprit.donsang.entity.GroupeSanguin;
import tn.esprit.donsang.entity.TypeCampagne;

import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BloodDonationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private tn.esprit.donsang.client.UserClient users;

    @org.junit.jupiter.api.BeforeEach
    void identity() {
        org.mockito.Mockito.when(users.me("Bearer token"))
                .thenReturn(new tn.esprit.donsang.client.UserClient.Identity(1L,"user","ADMIN","ACTIVE"));
    }

    /** Jeton Keycloak simulé avec le rôle ADMIN. */
    private static JwtRequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    @Test
    void scenarioComplet_creerCampagne_enregistrerDon_verifierProgressionEtEligibilite() throws Exception {
        CampagneSante campagne = CampagneSante.builder()
                .titre("Campagne Test Intégration")
                .type(TypeCampagne.DON_DE_SANG)
                .lieu("Tunis")
                .dateDebut(LocalDate.now())
                .dateFin(LocalDate.now().plusDays(5))
                .objectifDons(10)
                .build();

        String createdJson = mockMvc.perform(post("/api/campagnes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(campagne))
                        .with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("PLANIFIEE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long campagneId = objectMapper.readTree(createdJson).get("id").asLong();

        Don don = Don.builder()
                .donneurId(777L)
                .groupeSanguin(GroupeSanguin.AB_POSITIF)
                .build();

        mockMvc.perform(post("/api/campagnes/" + campagneId + "/dons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(don))
                        .with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantiteMl").value(450))
                .andExpect(jsonPath("$.statut").value("EFFECTUE"));

        mockMvc.perform(get("/api/campagnes/" + campagneId + "/progression").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.donsEffectues").value(1))
                .andExpect(jsonPath("$.pourcentage").value(10));

        mockMvc.perform(get("/api/dons/donneur/777/eligibilite").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false));
    }
}
