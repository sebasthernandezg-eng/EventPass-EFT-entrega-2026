package cl.eventpass.auth.service;

import cl.eventpass.auth.model.UserAccount;
import cl.eventpass.auth.repository.UserRepository;
import cl.eventpass.auth.security.JwtToken;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class AuthService {

    private final UserRepository users;

    public AuthService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public Map<String, Object> register(String username, String password, String requestedRole) {
        if (username == null || username.isBlank() || password == null || password.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Usuario requerido y clave de mínimo 8 caracteres");
        }

        String role = requestedRole == null ? "BUYER" : requestedRole.toUpperCase(Locale.ROOT);
        if (!Set.of("BUYER", "STAFF").contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol debe ser BUYER o STAFF");
        }
        if (users.findByUsername(username).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Usuario ya existe");
        }

        UserAccount user = users.save(new UserAccount(username, hash(password), role));
        return Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole());
    }

    public Map<String, Object> login(String username, String password) {
        UserAccount user = users.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas"));
        if (!verify(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }
        return Map.of("tokenType", "Bearer", "token", JwtToken.issue(user.getId(), user.getRole()),
                "userId", user.getId(), "role", user.getRole());
    }

    private String hash(String password) {
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] derived = derive(password, salt);
            return Base64.getEncoder().encodeToString(salt) + ":" + Base64.getEncoder().encodeToString(derived);
        } catch (Exception exception) {
            throw new IllegalStateException("No se pudo proteger la contraseña", exception);
        }
    }

    private boolean verify(String password, String stored) {
        try {
            String[] parts = stored.split(":");
            return java.security.MessageDigest.isEqual(
                    Base64.getDecoder().decode(parts[1]),
                    derive(password, Base64.getDecoder().decode(parts[0])));
        } catch (Exception exception) {
            return false;
        }
    }

    private byte[] derive(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
