package com.rationportal.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Locale;

@Component
public class AdminTotp {
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final byte[] secret;

    @Autowired
    public AdminTotp(JdbcTemplate jdbc, @Value("${ADMIN_TOTP_SECRET:}") String configuredSecret) {
        this(jdbc, configuredSecret, Clock.systemUTC());
    }

    AdminTotp(JdbcTemplate jdbc, String configuredSecret, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.secret = configuredSecret.isBlank() ? new byte[0] : decode(configuredSecret.strip());
    }

    public boolean enabled() {
        return secret.length > 0;
    }

    public boolean verify(String email, String code) {
        if (!enabled() || code == null || !code.matches("[0-9]{6}")) return false;
        long current = clock.instant().getEpochSecond() / 30;
        byte[] entered = code.getBytes(StandardCharsets.US_ASCII);
        for (long counter = current + 1; counter >= current - 1; counter--) {
            if (MessageDigest.isEqual(entered, generate(counter))) {
                return jdbc.update("""
                    UPDATE users SET admin_totp_last_counter = ?
                    WHERE email = ? AND role = 'ADMIN' AND status = 'ACTIVE'
                    AND (admin_totp_last_counter IS NULL OR admin_totp_last_counter < ?)
                    """, counter, email, counter) == 1;
            }
        }
        return false;
    }

    private byte[] generate(long counter) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ByteBuffer.wrap(hash, offset, Integer.BYTES).getInt() & Integer.MAX_VALUE;
            return String.format(Locale.ROOT, "%06d", binary % 1_000_000).getBytes(StandardCharsets.US_ASCII);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Administrator MFA is unavailable.", e);
        }
    }

    private static byte[] decode(String configuredSecret) {
        String value = configuredSecret.toUpperCase(Locale.ROOT).replaceFirst("=+$", "");
        if (value.length() < 32 || value.length() > 128 || !value.matches("[A-Z2-7]+")) {
            throw new IllegalStateException("ADMIN_TOTP_SECRET must contain at least 32 Base32 characters.");
        }
        byte[] decoded = new byte[value.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int index = 0;
        for (char symbol : value.toCharArray()) {
            buffer = (buffer << 5) | BASE32.indexOf(symbol);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                decoded[index++] = (byte) (buffer >> bits);
            }
        }
        return decoded;
    }
}
