package com.medilink.eventvolunteer;

import com.medilink.eventvolunteer.controller.HealthEventController;
import com.medilink.eventvolunteer.exception.ApiExceptionHandler;
import com.medilink.eventvolunteer.service.HealthEventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.sql.SQLException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiErrorsTest {

    private final HealthEventService service = mock(HealthEventService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new HealthEventController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void rejectsInvalidDtoBeforeCallingTheService() throws Exception {
        mvc.perform(post("/api/events").contentType("application/json").content("{\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.path").value("/api/events"))
                .andExpect(jsonPath("$.violations[?(@.field == 'capacity')]").isNotEmpty());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedBodiesAndQueryParameters() throws Exception {
        mvc.perform(post("/api/events").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_BODY"));
        mvc.perform(patch("/api/events/42/status").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void mapsUniqueAndForeignKeyViolationsWithoutLeakingDatabaseDetails() throws Exception {
        for (String sqlState : new String[]{"23505", "23503"}) {
            doThrow(new DataIntegrityViolationException("database detail",
                    new SQLException("private constraint detail", sqlState))).when(service).delete(42L);
            mvc.perform(delete("/api/events/42"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DATA_CONFLICT"))
                    .andExpect(content().string(not(containsString("private constraint detail"))));
        }
    }

    @Test
    void sanitizesUnexpectedExceptions() throws Exception {
        when(service.findAll()).thenThrow(new IllegalStateException("private detail"));
        mvc.perform(get("/api/events"))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("private detail"))));
    }
}
