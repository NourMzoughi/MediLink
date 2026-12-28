package com.healthcare.billing;

import com.healthcare.billing.client.UserClient;
import com.healthcare.billing.client.AppointmentClient;
import com.healthcare.billing.repository.InvoiceRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;

@SpringBootTest
@AutoConfigureMockMvc
class BillingIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired InvoiceRepository invoices;
    @MockitoBean UserClient users;
    @MockitoBean AppointmentClient appointments;
    @MockitoBean JwtDecoder jwtDecoder;
    @BeforeEach void setup() {
        when(users.me("Bearer admin")).thenReturn(Map.of("id",1,"keycloakId","admin","role","ADMIN","status","ACTIVE"));
        when(users.me("Bearer patient")).thenReturn(Map.of("id",2,"keycloakId","patient","role","PATIENT","status","ACTIVE"));
        when(users.me("Bearer other")).thenReturn(Map.of("id",9,"keycloakId","other","role","PATIENT","status","ACTIVE"));
        when(users.me("Bearer inactive")).thenReturn(Map.of("id",1,"keycloakId","inactive","role","ADMIN","status","INACTIVE"));
        when(users.find(eq(2L),anyString())).thenReturn(Map.of("id",2,"role","PATIENT","status","ACTIVE"));
    }
    RequestPostProcessor auth(String sub,String role) {
        return jwt().jwt(j->j.subject(sub).tokenValue(sub)).authorities(new SimpleGrantedAuthority("ROLE_"+role));
    }
    String invoice(String number) {
        return "{\"invoiceNumber\":\""+number+"\",\"patientId\":2,\"totalAmount\":100,\"status\":\"PENDING\",\"issueDate\":\"2026-01-01\",\"dueDate\":\"2026-01-02\",\"items\":[{\"description\":\"Fictif\",\"quantity\":2,\"unitPrice\":50}]}";
    }
    long create(String number) throws Exception {
        mvc.perform(post("/api/invoices").with(auth("admin","ADMIN")).contentType("application/json").content(invoice(number))).andExpect(status().isCreated());
        return invoices.findAll().stream().filter(i->i.getInvoiceNumber().equals(number)).findFirst().orElseThrow().getId();
    }
    String payment(long id,int amount,String ref) {
        return "{\"invoice\":{\"id\":"+id+"},\"amount\":"+amount+",\"method\":\"CASH\",\"status\":\"COMPLETED\",\"transactionReference\":\""+ref+"\"}";
    }
    @Test void accessAndOwnership() throws Exception {
        long id=create("ACCESS");
        mvc.perform(get("/api/invoices")).andExpect(status().isUnauthorized());
        for(String role:new String[]{"DOCTOR","VOLUNTEER","MODERATOR"})mvc.perform(get("/api/invoices").with(auth(role,role))).andExpect(status().isForbidden());
        mvc.perform(get("/api/invoices").with(auth("inactive","ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/invoices/"+id).with(auth("patient","PATIENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/invoices/"+id+"/pdf").with(auth("other","PATIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/payments").with(auth("patient","PATIENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/invoices").with(auth("patient","PATIENT")).contentType("application/json").content(invoice("REJECT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/invoices/"+id+"/items").with(auth("patient","PATIENT"))).andExpect(status().isOk()).andExpect(jsonPath("$[0].lineTotal").value(100));
        byte[] pdf=mvc.perform(get("/api/invoices/"+id+"/pdf").with(auth("patient","PATIENT"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(pdf,0,4).equals("%PDF"));
    }
    @Test void amountAndStatusIntegrity() throws Exception {
        long id=create("PAY");
        mvc.perform(post("/api/invoices").with(auth("admin","ADMIN")).contentType("application/json").content(invoice("PAY"))).andExpect(status().isConflict());
        mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,-1,"NEG"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,40,"FIRST"))).andExpect(status().isCreated());
        mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,40,"FIRST"))).andExpect(status().isConflict());
        mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,61,"TOO-MUCH"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,60,"LAST"))).andExpect(status().isCreated());
        mvc.perform(get("/api/invoices/"+id).with(auth("admin","ADMIN"))).andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(delete("/api/invoices/"+id).with(auth("admin","ADMIN"))).andExpect(status().isConflict());
    }
    @Test void concurrentPaymentsCannotExceedBalance() throws Exception {
        long id=create("RACE");
        var executor=java.util.concurrent.Executors.newFixedThreadPool(2);
        var gate=new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Integer> first=()->{gate.await();return mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,70,"RACE-A"))).andReturn().getResponse().getStatus();};
            java.util.concurrent.Callable<Integer> second=()->{gate.await();return mvc.perform(post("/api/payments").with(auth("admin","ADMIN")).contentType("application/json").content(payment(id,70,"RACE-B"))).andReturn().getResponse().getStatus();};
            var a=executor.submit(first); var b=executor.submit(second); gate.countDown();
            assertEquals(java.util.Set.of(201,400),java.util.Set.of(a.get(10,java.util.concurrent.TimeUnit.SECONDS),b.get(10,java.util.concurrent.TimeUnit.SECONDS)));
        } finally { executor.shutdownNow(); }
    }
    @Test void riskAndLineValidation() throws Exception {
        long id=create("RISK");
        mvc.perform(get("/api/risk/invoices/"+id).with(auth("admin","ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.score").isNumber());
        mvc.perform(post("/api/invoices").with(auth("admin","ADMIN")).contentType("application/json").content(invoice("BAD").replace("\"totalAmount\":100","\"totalAmount\":99"))).andExpect(status().isBadRequest());
    }
}
