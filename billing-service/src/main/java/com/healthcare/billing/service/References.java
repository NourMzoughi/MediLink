package com.healthcare.billing.service;
import com.healthcare.billing.client.UserClient;
import com.healthcare.billing.client.AppointmentClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import feign.FeignException;
@Component
public class References {
    private final UserClient users;
    private final AppointmentClient appointments;
    private final String key;
    public References(UserClient users, AppointmentClient appointments,@Value("${medilink.directory.key:}") String key) {
        this.users=users;this.appointments=appointments;this.key=key;
    }
    public void validate(Long patient,Long consultation) {
        try {
            var profile=users.find(patient,key);
            if (!"PATIENT".equals(profile.get("role")) || !"ACTIVE".equals(profile.get("status")))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Patient actif requis");
            if (consultation!=null) {
                var ref=appointments.find(consultation,patient,key);
                if (!(ref.get("id") instanceof Number id) || id.longValue()!=consultation)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Consultation introuvable");
            }
        } catch (FeignException.NotFound ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Référence introuvable"); }
        catch (FeignException ex) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Service de référence indisponible"); }
    }
}
