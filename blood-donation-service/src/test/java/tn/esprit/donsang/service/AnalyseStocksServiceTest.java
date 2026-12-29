package tn.esprit.donsang.service;

import org.junit.jupiter.api.Test;
import tn.esprit.donsang.dto.AnalyseStocksResponse;
import tn.esprit.donsang.entity.CampagneSante;
import tn.esprit.donsang.entity.StatutCampagne;
import tn.esprit.donsang.entity.TypeCampagne;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Analyse des stocks sans clé IA : les règles métier produisent alertes et recommandations. */
class AnalyseStocksServiceTest {

    private static Map<String, Long> stats(long oNeg, long oPos, long aPos) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String g : List.of("A_POSITIF", "A_NEGATIF", "B_POSITIF", "B_NEGATIF", "AB_POSITIF", "AB_NEGATIF", "O_POSITIF", "O_NEGATIF")) m.put(g, 3L);
        m.put("O_NEGATIF", oNeg);
        m.put("O_POSITIF", oPos);
        m.put("A_POSITIF", aPos);
        return m;
    }

    @Test
    void penurieONegatif_etCampagneEnRetard_sontSignalees() {
        List<String> campagnes = List.of("Collecte Esprit à Ariana, EN_COURS, du 2026-12-28 au 2027-01-10, 1/3 dons (33 %)");
        List<String> alertes = AnalyseStocksService.alertes(stats(0, 5, 3), campagnes);

        assertThat(alertes).anyMatch(a -> a.contains("Pénurie O−"));
        assertThat(alertes).noneMatch(a -> a.contains("Pénurie O+"));
        assertThat(alertes).anyMatch(a -> a.contains("Campagne en retard"));
    }

    @Test
    void groupeSansDon_etAucuneCampagne_sontSignales() {
        List<String> alertes = AnalyseStocksService.alertes(stats(4, 4, 0), List.of());
        assertThat(alertes).contains("Aucun don A+", "Aucune campagne de don de sang ouverte");
    }

    @Test
    void sansCleIa_lAnalyseEstFaiteParLesRegles() {
        DonService donService = mock(DonService.class);
        CampagneSanteService campagneService = mock(CampagneSanteService.class);
        CampagneSante c = CampagneSante.builder().id(1L).titre("Collecte Esprit").lieu("Ariana").type(TypeCampagne.DON_DE_SANG)
                .statut(StatutCampagne.EN_COURS).dateDebut(LocalDate.now()).dateFin(LocalDate.now().plusDays(5)).objectifDons(3).build();
        when(donService.statistiquesParGroupe()).thenReturn(stats(0, 2, 1));
        when(campagneService.findAll()).thenReturn(List.of(c));
        when(campagneService.progression(1L)).thenReturn(Map.of("donsEffectues", 1L, "pourcentage", 33L));

        AnalyseStocksService service = new AnalyseStocksService(donService, campagneService,
                "https://generativelanguage.googleapis.com/v1beta/openai", "", "gemini-flash-latest", 5);
        AnalyseStocksResponse r = service.analyser();

        assertThat(service.iaConfiguree()).isFalse();
        assertThat(r.moteur()).isEqualTo("regles");
        assertThat(r.analyse()).contains("État des stocks", "Priorités", "O−");
        assertThat(r.alertes()).anyMatch(a -> a.contains("Pénurie O−"));
        assertThat(r.statistiques()).containsEntry("O_NEGATIF", 0L);
    }

    @Test
    void lePromptNEnvoieQueDesTotaux() {
        String prompt = AnalyseStocksService.prompt(stats(0, 2, 1), List.of("Collecte à Tunis, EN_COURS"), List.of("Pénurie O−"));
        assertThat(prompt).contains("O− : 0", "Nombre de campagnes ouvertes : 1")
                .doesNotContain("donneurId", "Collecte à Tunis", "Pénurie O−");
    }

    @Test
    void fournisseurSimuleReçoitUniquementDesAgrégatsEtRepliLocal() throws Exception {
        var dons=mock(DonService.class);
        var campagnes=mock(CampagneSanteService.class);
        when(dons.statistiquesParGroupe()).thenReturn(stats(0,2,1));
        when(campagnes.findAll()).thenReturn(List.of(CampagneSante.builder().id(7L).titre("patient@example.invalid")
                .lieu("lieu confidentiel").type(TypeCampagne.DON_DE_SANG).statut(StatutCampagne.EN_COURS)
                .dateDebut(LocalDate.now()).dateFin(LocalDate.now().plusDays(2)).objectifDons(5).build()));
        when(campagnes.progression(7L)).thenReturn(Map.of("donsEffectues",1L,"pourcentage",20L));
        var request=new java.util.concurrent.atomic.AtomicReference<String>();
        var status=new java.util.concurrent.atomic.AtomicInteger(200);
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat/completions",exchange->{
            try(exchange){
                request.set(new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                byte[] response="{\"choices\":[{\"message\":{\"content\":\"Analyse fictive locale de test\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(status.get(),response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try{
            var service=new AnalyseStocksService(dons,campagnes,"http://127.0.0.1:"+server.getAddress().getPort(),"test-only-key","test",5);
            assertThat(service.analyser().moteur()).isEqualTo("ia");
            assertThat(request.get()).contains("Nombre de campagnes ouvertes : 1")
                    .doesNotContain("patient@example.invalid","lieu confidentiel","donneurId","test-only-key");
            status.set(503);
            assertThat(service.analyser().moteur()).isEqualTo("regles");
        }finally{server.stop(0);}
    }
}
