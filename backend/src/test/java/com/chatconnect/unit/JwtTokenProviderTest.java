package com.chatconnect.unit;

import com.chatconnect.entity.User;
import com.chatconnect.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenProviderTest {

    private JwtTokenProvider createProvider(String secret, long expirationMs) {
        JwtTokenProvider provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", secret);
        ReflectionTestUtils.setField(provider, "expirationMs", expirationMs);
        ReflectionTestUtils.invokeMethod(provider, "init");
        return provider;
    }

    @Test
    void generatesAndValidatesToken() {
        JwtTokenProvider provider = createProvider(
                "unit-test-secret-key-must-be-at-least-32-bytes-long!", 60_000L
        );
        User user = new User("alice", "alice@example.com", "+15551234567", "hashed");
        user.setId(42L);
        user.setTokenVersion(3);

        JwtTokenProvider.GeneratedToken generated = provider.generateToken(user);
        Optional<JwtTokenProvider.ParsedToken> parsed = provider.parseAndValidate(generated.token());

        assertTrue(parsed.isPresent());
        assertEquals(42L, parsed.get().userId());
        assertEquals(3, parsed.get().tokenVersion());
    }

    @Test
    void rejectsTamperedToken() {
        JwtTokenProvider provider = createProvider(
                "unit-test-secret-key-must-be-at-least-32-bytes-long!", 60_000L
        );
        User user = new User("bob", "bob@example.com", "+15557654321", "hashed");
        user.setId(7L);

        String token = provider.generateToken(user).token();
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertTrue(provider.parseAndValidate(tampered).isEmpty());
    }

    @Test
    void rejectsShortSecretOnInit() {
        assertThrows(IllegalStateException.class, () -> createProvider("too-short", 60_000L));
    }
}
