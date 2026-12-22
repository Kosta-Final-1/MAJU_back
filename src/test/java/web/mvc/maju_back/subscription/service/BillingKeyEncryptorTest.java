package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class BillingKeyEncryptorTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void decryptsEncryptedValueAndUsesNewIvEveryTime() {
        BillingKeyEncryptor encryptor = new BillingKeyEncryptor(KEY);

        String first = encryptor.encrypt("billing-key");
        String second = encryptor.encrypt("billing-key");

        assertNotEquals(first, second);
        assertEquals("billing-key", encryptor.decrypt(first));
    }

    @Test
    void emptyKeyFailsOnlyWhenUsed() {
        BillingKeyEncryptor encryptor = new BillingKeyEncryptor("");

        assertThrows(IllegalStateException.class, () -> encryptor.encrypt("billing-key"));
    }
}
