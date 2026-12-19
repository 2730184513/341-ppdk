package edu.usm.ppdk.infrastructure.adapter.port;

import org.junit.jupiter.api.Test;
import java.util.Base64;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;

class CredentialPortTest {
    private final CredentialPort port = new CredentialPort();
    @Test void hashesDecodedRandomBytesAndRejectsNonCanonicalOrMalformedTokens() {
        // 独立 SHA-256 固定向量：32 个零字节；不是实际凭据。
        assertEquals("66687aadf862bd776c8fc18b8e9f8e20089714856ee233b3902a591d0d5f2925", port.hash("A".repeat(43)));
        assertNull(port.hash("B".repeat(43)));
        assertNull(port.hash("A".repeat(44)));
        assertNull(port.hash(null));
    }
    @Test void generatedTokensHave32BytesAndSecretComparisonRejectsWrongInputs() {
        var seen = new HashSet<String>();
        for (int i = 0; i < 32; i++) {
            String token = port.generate();
            assertEquals(32, Base64.getUrlDecoder().decode(token).length);
            assertTrue(seen.add(token));
            assertTrue(port.constantTimeMatches(token, token));
            assertFalse(port.constantTimeMatches("wrong", token));
            assertFalse(port.constantTimeMatches(null, token));
        }
    }
}
