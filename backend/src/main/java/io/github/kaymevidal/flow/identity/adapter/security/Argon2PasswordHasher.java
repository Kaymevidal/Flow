package io.github.kaymevidal.flow.identity.adapter.security;

import java.text.Normalizer;
import java.util.Map;

import io.github.kaymevidal.flow.identity.application.PasswordHasher;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Argon2id. The stored value starts with {argon2id}, so another algorithm can take over later. */
@Component
class Argon2PasswordHasher implements PasswordHasher {

    private static final String ALGORITHM = "argon2id";
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    // OWASP minimum: 19 MiB, 2 iterations, 1 lane. The Spring Security default uses less memory.
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;

    private final PasswordEncoder encoder = new DelegatingPasswordEncoder(ALGORITHM, Map.of(ALGORITHM,
            new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS)));

    @Override
    public String hash(String password) {
        return encoder.encode(normalize(password));
    }

    @Override
    public boolean matches(String password, String hash) {
        return encoder.matches(normalize(password), hash);
    }

    /** The same accented letter may arrive as one character or as two, depending on the system it was typed on. */
    private static String normalize(String password) {
        return Normalizer.normalize(password, Normalizer.Form.NFC);
    }
}
