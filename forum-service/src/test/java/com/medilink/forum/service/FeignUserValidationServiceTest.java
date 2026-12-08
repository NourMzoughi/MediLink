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

    @Test
    void activeUserIsAccepted() {
        when(userClient.getUserById(10L)).thenReturn(new UserSummary(10L, "Test", "Patient", "t@medilink.tn", "PATIENT", true));
        assertThatCode(() -> service.assertUserExists(10L)).doesNotThrowAnyException();
    }

    @Test
    void userWithoutActiveFieldIsAccepted() {
        when(userClient.getUserById(11L)).thenReturn(new UserSummary(11L, null, null, null, null, null));
        assertThatCode(() -> service.assertUserExists(11L)).doesNotThrowAnyException();
    }

    @Test
    void inactiveUserIsRejected() {
        when(userClient.getUserById(1099L)).thenReturn(new UserSummary(1099L, null, null, null, null, false));
        assertThatThrownBy(() -> service.assertUserExists(1099L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactif");
    }
}
