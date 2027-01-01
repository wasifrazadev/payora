package com.payora.backend.virtualcard;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.payora.backend.webhook.SecretCipher;

@Component
public class VirtualCardCrypto {

    private final SecretCipher cipher;
    private final SecretKeySpec hmacKey;

    public VirtualCardCrypto(VirtualCardProperties props) {
        this.cipher = new SecretCipher(props.encryptionKey()); // same AES-GCM helper the webhooks use, with its own key
        this.hmacKey = new SecretKeySpec(props.hmacKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** The reference is the additional authenticated data: a ciphertext copied into another card's row no longer decrypts. */
    public String encryptNumber(String number, String reference) {
        return cipher.encrypt(number, "virtual-card:" + reference);
    }

    public String decryptNumber(String encrypted, String reference) {
        return cipher.decrypt(encrypted, "virtual-card:" + reference);
    }

    /** Keyed hash used to find a card from its number. A plain hash could be brute forced from a leaked database. */
    public String numberHash(String number) {
        return HexFormat.of().formatHex(hmac("number|" + number));
    }

    /**
     * The CVV is never stored. It is derived from the number and the expiry with the secret key,
     * the same idea real card issuers use. Whoever has the database but not the key cannot compute it.
     */
    public String cvv(String number, int expiryMonth, int expiryYear) {
        byte[] mac = hmac("cvv|" + number + "|" + String.format("%02d", expiryMonth) + "|" + expiryYear);
        int value = ByteBuffer.wrap(mac, 0, 4).getInt() & 0x7fffffff;
        return String.format("%03d", value % 1000);
    }

    public boolean cvvMatches(String number, int expiryMonth, int expiryYear, String submitted) {
        if (submitted == null) {
            return false;
        }
        byte[] expected = cvv(number, expiryMonth, expiryYear).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, submitted.getBytes(StandardCharsets.UTF_8));   // constant time
    }

    private byte[] hmac(String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}