package vn.jobradar.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    record Registration(@NotBlank @Email String email, String password) {}
    record Login(String email, String password) {}
    record Token(String token) {}
    private record Credentials(long id, String hash) {}

    private final JdbcClient db;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder encoder;

    AuthController(JdbcClient db, BCryptPasswordEncoder passwords, JwtEncoder encoder) {
        this.db = db;
        this.passwords = passwords;
        this.encoder = encoder;
    }

    @PostMapping("/register")
    Token register(@Valid @RequestBody Registration request) {
        // Binding errors include the rejected field value in Spring's validation logs.
        if (request.password() == null || request.password().codePointCount(0, request.password().length()) < 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password requires at least 8 characters");
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "BCrypt accepts at most 72 password bytes");
        long id = db.sql("insert into app_user(email, password_hash) values (?, ?) on conflict (email) do nothing returning id")
                .param(request.email().toLowerCase(Locale.ROOT)).param(passwords.encode(request.password()))
                .query(Long.class).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
        return token(id);
    }

    @PostMapping("/login")
    Token login(@RequestBody Login request) {
        if (request.email() == null || request.password() == null || request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var account = db.sql("select id, password_hash from app_user where email = ?")
                .param(request.email().toLowerCase(Locale.ROOT))
                .query((rs, row) -> new Credentials(rs.getLong(1), rs.getString(2))).optional()
                .filter(user -> passwords.matches(request.password(), user.hash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return token(account.id());
    }

    private Token token(long id) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(Long.toString(id)).issuedAt(now)
                .expiresAt(now.plus(Duration.ofDays(7))).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Token(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }
}
