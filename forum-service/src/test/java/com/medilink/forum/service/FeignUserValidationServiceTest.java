package com.medilink.forum.service;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeignUserValidationServiceTest {

    @Mock UserClient userClient;
    @InjectMocks FeignUserValidationService service;

    private static UserSummary user(long id, String status, Boolean active) {
        return new UserSummary(id, "Test", "Patient", "t@medilink.tn", "PATIENT", status, active);
    }

    @Test
    void activeUserFromRealUserServiceIsAccepted() {
        when(userClient.getUserById(1L)).thenReturn(user(1L, "ACTIVE", null));
        assertThatCode(() -> service.assertUserExists(1L)).doesNotThrowAnyException();
    }

    @Test
    void inactiveUserFromRealUserServiceIsRejected() {
        when(userClient.getUserById(4L)).thenReturn(user(4L, "INACTIVE", null));
        assertThatThrownBy(() -> service.assertUserExists(4L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("INACTIVE");
    }

    @Test
    void suspendedUserIsRejected() {
        when(userClient.getUserById(5L)).thenReturn(user(5L, "SUSPENDED", null));
        assertThatThrownBy(() -> service.assertUserExists(5L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("SUSPENDED");
    }

    @Test
    void legacyStubWithActiveFlagStillWorks() {
        when(userClient.getUserById(10L)).thenReturn(user(10L, null, true));
        assertThatCode(() -> service.assertUserExists(10L)).doesNotThrowAnyException();
        when(userClient.getUserById(1099L)).thenReturn(user(1099L, null, false));
        assertThatThrownBy(() -> service.assertUserExists(1099L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void userWithoutStatusIsAccepted() {
        when(userClient.getUserById(11L)).thenReturn(user(11L, null, null));
        assertThatCode(() -> service.assertUserExists(11L)).doesNotThrowAnyException();
    }
}
