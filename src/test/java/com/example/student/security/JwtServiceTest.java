package com.example.student.security;

import com.example.student.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService();

    private UserDetails user(String email) {
        return User.withUsername(email).password("x").roles("ADMIN").build();
    }

    @Test
    void generatedToken_containsUsername() {
        String token = jwtService.generateToken("admin@example.com", Set.of(Role.ADMIN));

        assertThat(jwtService.extractUsername(token)).isEqualTo("admin@example.com");
    }

    @Test
    void generatedToken_containsRoles() {
        String token = jwtService.generateToken("boss@example.com", Set.of(Role.ADMIN, Role.TEACHER));

        assertThat(jwtService.extractRoles(token)).containsExactlyInAnyOrder(Role.ADMIN, Role.TEACHER);
    }

    @Test
    void validateToken_sameUser_returnsTrue() {
        String token = jwtService.generateToken("admin@example.com", Set.of(Role.ADMIN));

        assertThat(jwtService.validateToken(token, user("admin@example.com"))).isTrue();
    }

    @Test
    void validateToken_otherUser_returnsFalse() {
        String token = jwtService.generateToken("admin@example.com", Set.of(Role.ADMIN));

        assertThat(jwtService.validateToken(token, user("teacher@example.com"))).isFalse();
    }

    @Test
    void tamperedToken_isRejected() {
        String token = jwtService.generateToken("admin@example.com", Set.of(Role.ADMIN));
        // портим первый символ подписи (подпись идёт после последней точки)
        int i = token.lastIndexOf('.') + 1;
        char c = token.charAt(i);
        String broken = token.substring(0, i) + (c == 'A' ? 'B' : 'A') + token.substring(i + 1);

        assertThatThrownBy(() -> jwtService.extractUsername(broken))
                .isInstanceOf(Exception.class);
    }
}
