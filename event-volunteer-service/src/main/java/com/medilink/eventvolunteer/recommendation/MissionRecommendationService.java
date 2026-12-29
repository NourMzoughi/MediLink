package com.medilink.eventvolunteer.recommendation;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class MissionRecommendationService {
    public record Recommendation(EligibleMissions.Mission mission,int score,String reason,List<String> matchingSkills) {}
    public record Result(List<Recommendation> recommendations,String message) {}
    private record Candidate(int alias, EligibleMissions.Mission mission,List<String> tags) {}

    private static final Duration COOLDOWN=Duration.ofSeconds(45);
    private static final Map<String,List<String>> TERMS=Map.of(
            "Communication",List.of("communication","sensibilisation","informer","orientation"),
            "Accueil",List.of("accueil","reception","orienter"),
            "Organisation",List.of("organisation","coordination","preparation","gestion"),
            "Logistique",List.of("logistique","materiel","transport","installation"),
            "Premiers secours",List.of("premiers secours","secourisme"),
            "Animation",List.of("animation","atelier","animer"),
            "Informatique",List.of("informatique","numerique","saisie"),
            "Travail en équipe",List.of("equipe","coordination","collaboration"),
            "Langues",List.of("langue","traduction","interprete"),
            "Écoute",List.of("ecoute","accompagnement","orientation"));
    private final PreferencesService preferences;
    private final EligibleMissions missions;
    private final GroqRecommendationClient groq;
    private final Map<String,Instant> lastCall=new ConcurrentHashMap<>();

    public MissionRecommendationService(PreferencesService preferences, EligibleMissions missions, GroqRecommendationClient groq) {
        this.preferences=preferences;this.missions=missions;this.groq=groq;
    }

    public Result generate(String subject,long userId,boolean consent) {
        if(!consent) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Consentez à l’envoi des préférences anonymisées.");
        VolunteerPreferences profile=preferences.find(subject)
                .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enregistrez d’abord vos préférences."))
                .validated();
        List<EligibleMissions.Mission> eligible=missions.find(userId,profile,null);
        if(eligible.isEmpty())return new Result(List.of(),"Aucune mission éligible selon vos disponibilités et les places restantes.");
        groq.requireAvailable();
        acquire(subject);
        Map<Integer,Candidate> candidates=new LinkedHashMap<>();
        List<Map<String,Object>> data=new ArrayList<>();
        int alias=0;
        for(var mission:eligible) {
            Candidate candidate=new Candidate(++alias,mission,tags(mission));
            candidates.put(alias,candidate);
            data.add(Map.of("missionId",alias,"type",mission.type().name(),"tags",candidate.tags(),
                    "villeCorrespondante",!profile.city().isEmpty()&&VolunteerPreferences.normalize(profile.city()).equals(VolunteerPreferences.normalize(mission.city())),
                    "jour",mission.startTime().getDayOfWeek().name(),"heure",mission.startTime().toLocalTime().toString(),
                    "dureeMinutes",Duration.between(mission.startTime(),mission.endTime()).toMinutes()));
        }
        // The provider never receives actual IDs, profile IDs, raw titles/descriptions, or personal data.
        Map<String,Object> input=Map.of("preferences",Map.of("competences",profile.skills(),"interets",profile.interests(),
                "experience",profile.experience(),"types",profile.preferredTypes(),"jours",profile.days()),"missions",data);
        List<Recommendation> ranked=validate(groq.recommend(input),candidates,profile);
        Set<Long> ids=new HashSet<>();
        ranked.forEach(r->ids.add(r.mission().id()));
        Map<Long,EligibleMissions.Mission> fresh=new HashMap<>();
        missions.find(userId,profile,ids).forEach(m->fresh.put(m.id(),m));
        List<Recommendation> result=ranked.stream().filter(r->fresh.containsKey(r.mission().id()))
                .map(r->new Recommendation(fresh.get(r.mission().id()),r.score(),r.reason(),r.matchingSkills()))
                .sorted(Comparator.comparingInt(Recommendation::score).reversed()).toList();
        return new Result(result,result.isEmpty()?"Aucune recommandation encore disponible.":null);
    }

    public List<EligibleMissions.Mission> availability(String subject,long userId,List<Long> ids) {
        if(ids==null||ids.size()>5||ids.stream().anyMatch(id->id==null||id<=0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Identifiants de missions invalides.");
        var profile=preferences.find(subject).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"Préférences non enregistrées."));
        return missions.find(userId,profile.validated(),ids);
    }

    private void acquire(String subject) {
        Instant now=Instant.now();
        lastCall.entrySet().removeIf(entry->entry.getValue().plus(COOLDOWN).isBefore(now));
        lastCall.compute(subject,(id,previous)->{
            if(previous!=null && previous.plus(COOLDOWN).isAfter(now))
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Attendez 45 secondes entre deux recommandations.");
            return now;
        });
    }

    private List<String> tags(EligibleMissions.Mission mission) {
        String text=Objects.toString(mission.title(),"")+" "+Objects.toString(mission.description(),"");
        String normalized=VolunteerPreferences.normalize(text.substring(0,Math.min(2000,text.length())));
        return VolunteerPreferences.SKILLS.stream().filter(skill->TERMS.get(skill).stream().anyMatch(normalized::contains)).toList();
    }

    private List<Recommendation> validate(JsonNode response,Map<Integer,Candidate> candidates,VolunteerPreferences profile) {
        var items=response.path("recommendations");
        if(!response.isObject()||response.size()!=1||!items.isArray()||items.size()>5)throw GroqRecommendationClient.invalid();
        Set<Integer> seen=new HashSet<>();
        List<Recommendation> result=new ArrayList<>();
        for(var item:items) {
            if(!item.isObject()||item.size()!=4||!item.path("missionId").isIntegralNumber()||!item.path("missionId").canConvertToInt()||
                    !item.path("score").isIntegralNumber()||!item.path("score").canConvertToInt()||!item.path("reason").isString()||!item.path("matchingSkills").isArray())
                throw GroqRecommendationClient.invalid();
            long alias=item.path("missionId").asLong();
            long score=item.path("score").asLong();
            Candidate candidate=alias>=1&&alias<=candidates.size()?candidates.get((int)alias):null;
            String reason=item.path("reason").asString("").strip();
            if(candidate==null||!seen.add((int)alias)||score<0||score>100||reason.length()<8||reason.length()>400||
                    reason.matches("(?s).*[<>\\p{Cntrl}].*")||reason.contains("@")||reason.matches("(?is).*(https?://|\\d{7,}).*"))
                throw GroqRecommendationClient.invalid();
            Set<String> matching=new LinkedHashSet<>();
            for(var skill:item.path("matchingSkills")) {
                if(!skill.isString()||!profile.skills().contains(skill.asString())||
                        !candidate.tags().contains(skill.asString())||!matching.add(skill.asString()))
                    throw GroqRecommendationClient.invalid();
            }
            result.add(new Recommendation(candidate.mission(),(int)score,reason,List.copyOf(matching)));
        }
        return result;
    }
}
