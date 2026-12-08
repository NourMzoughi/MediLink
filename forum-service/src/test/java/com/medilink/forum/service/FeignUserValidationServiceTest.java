package com.medilink.forum.service;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ExternalServiceException;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeignUserValidationServiceTest {

    @Mock UserClient userClient;
    @InjectMocks FeignUserValidationService service;

    private static Request dummyRequest() {
        return Request.create(Request.HttpMethod.GET, "http://user-service/api/users/1",
                Collections.emptyMap(), null, StandardCharsets.UTF_8, new RequestTemplate());
    }

    @Test
    void activeUserIsAccepted() {
        when(userClient.getUserById(10L)).thenReturn(
                new UserSummary(10L, UserSummary.Role.VOLUNTEER, UserSummary.Status.ACTIVE));
        assertThatCode(() -> service.assertUserExists(10L)).doesNotThrowAnyException();
    }

    @Test
    void inactiveUserIsRejected() {
        when(userClient.getUserById(1099L)).thenReturn(
                new UserSummary(1099L, UserSummary.Role.PATIENT, UserSummary.Status.INACTIVE));
        assertThatThrownBy(() -> service.assertUserExists(1099L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactif");
    }

    @Test
    void suspendedUserIsRejected() {
        when(userClient.getUserById(1100L)).thenReturn(
                new UserSummary(1100L, UserSummary.Role.DOCTOR, UserSummary.Status.SUSPENDED));
        assertThatThrownBy(() -> service.assertUserExists(1100L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("suspendu");
    }

    @Test
    void nonExistentUserIsRejected() {
        FeignException notFound = FeignException.errorStatus("UserClient#getUserById(Long)",
                feign.Response.builder().status(404).reason("Not Found").request(dummyRequest())
                        .headers(Collections.emptyMap()).build());
        when(userClient.getUserById(999L)).thenThrow(notFound);

        assertThatThrownBy(() -> service.assertUserExists(999L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inexistant");
    }

    @Test
    void incompleteResponseWithoutStatusIsRejectedWith502() {
        when(userClient.getUserById(11L)).thenReturn(new UserSummary(11L, UserSummary.Role.PATIENT, null));
        assertThatThrownBy(() -> service.assertUserExists(11L))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void mismatchedUserIdIsRejectedWith502() {
        when(userClient.getUserById(11L)).thenReturn(
                new UserSummary(99L, UserSummary.Role.PATIENT, UserSummary.Status.ACTIVE));
        assertThatThrownBy(() -> service.assertUserExists(11L))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void decodeErrorIsRejectedWith502() {
        when(userClient.getUserById(12L)).thenThrow(new DecodeException(200, "Invalid JSON", dummyRequest()));
        assertThatThrownBy(() -> service.assertUserExists(12L))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void timeoutIsRejectedWith504() {
        RetryableException timeout = new RetryableException(
                -1, "Read timed out", Request.HttpMethod.GET,
                new SocketTimeoutException("Read timed out"), (Date) null, dummyRequest());
        when(userClient.getUserById(13L)).thenThrow(timeout);

        assertThatThrownBy(() -> service.assertUserExists(13L))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    }

    @Test
    void serviceUnavailableIsRejectedWith503() {
        FeignException unavailable = FeignException.errorStatus("UserClient#getUserById(Long)",
                feign.Response.builder().status(503).reason("Service Unavailable").request(dummyRequest())
                        .headers(Collections.emptyMap()).build());
        when(userClient.getUserById(14L)).thenThrow(unavailable);

        assertThatThrownBy(() -> service.assertUserExists(14L))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
