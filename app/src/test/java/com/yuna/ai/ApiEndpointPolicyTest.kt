package com.yuna.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiEndpointPolicyTest {
    @Test fun acceptsValidHttpsProviderEndpoint() {
        assertTrue(isSafeHttpsEndpoint("https://api.openai.com/v1/chat/completions"))
    }

    @Test fun rejectsPlainHttp() {
        assertFalse(isSafeHttpsEndpoint("http://example.com/v1/chat/completions"))
    }

    @Test fun rejectsEmbeddedCredentials() {
        assertFalse(isSafeHttpsEndpoint("https://user:secret@example.com/v1/chat/completions"))
    }

    @Test fun rejectsMissingHostAndFragments() {
        assertFalse(isSafeHttpsEndpoint("https:///v1/chat/completions"))
        assertFalse(isSafeHttpsEndpoint("https://example.com/api#fragment"))
    }

    @Test fun rejectsWhitespaceAndOversizedEndpoints() {
        assertFalse(isSafeHttpsEndpoint(" https://example.com/api"))
        assertFalse(isSafeHttpsEndpoint("https://" + "a".repeat(2048) + ".com/api"))
    }
}
