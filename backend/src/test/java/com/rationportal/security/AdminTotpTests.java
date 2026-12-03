package com.rationportal.security;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminTotpTests {
    @Test
    void acceptsRfcTestVectorOnlyOnceAndRejectsMalformedCode() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        String email = "admin@example.test";
        Clock clock = Clock.fixed(Instant.ofEpochSecond(59), ZoneOffset.UTC);
        // RFC 6238 Appendix B HMAC-SHA1 key, with a six-digit display.
        AdminTotp totp = new AdminTotp(jdbc, "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", clock);
        when(jdbc.update(anyString(), eq(1L), eq(email), eq(1L))).thenReturn(1, 0);

        assertFalse(totp.verify(email, "123"));
        assertTrue(totp.verify(email, "287082"));
        assertFalse(totp.verify(email, "287082"));
    }
}
