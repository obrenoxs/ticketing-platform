package dev.obrenoxs.ticketing.auth.internal.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import dev.obrenoxs.ticketing.auth.internal.config.AuthSecrets;
import dev.obrenoxs.ticketing.auth.internal.domain.Cpf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class CpfBlindIndex {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    @Autowired
    CpfBlindIndex(AuthSecrets secrets) {
        this(secrets.cpfHmacKeyBytes());
    }

    public CpfBlindIndex(byte[] key) {
        this.key = new SecretKeySpec(key, ALGORITHM);
    }

    public byte[] hash(Cpf cpf) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(cpf.digits().getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not compute CPF index.", e);
        }
    }
}