package com.payora.backend.pin;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class PinHasher {

    private final PasswordEncoder encoder;
    private final SecretKeySpec key;

    public PinHasher(PasswordEncoder encoder, PinProperties props) {
        this.encoder = encoder;
        this.key = new SecretKeySpec(props.pepper().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String hash(String pin) {
        return encoder.encode(withPepper(pin));
    }

    public boolean matches(String pin, String hash) {
        return encoder.matches(withPepper(pin), hash);
    }

    /** HMAC of PIN + secret pepper */
    private String withPepper(String pin) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(pin.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}