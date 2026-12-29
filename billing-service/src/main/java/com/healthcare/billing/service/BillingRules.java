package com.healthcare.billing.service;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
final class BillingRules {
    private BillingRules() {}
    static void require(boolean condition,String message) {
        if(!condition) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);
    }
    static void conflict(boolean condition,String message) {
        if(!condition) throw new ResponseStatusException(HttpStatus.CONFLICT,message);
    }
    static boolean amount(BigDecimal value) {
        return value!=null && value.signum()>0 && value.scale()<=2 && value.compareTo(new BigDecimal("99999999.99"))<=0;
    }
}
