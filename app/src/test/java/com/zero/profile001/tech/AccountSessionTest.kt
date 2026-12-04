package com.zero.profile001.tech

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AccountSessionTest {
    @After fun reset() { AccountSession.clear() }
    private fun identity(expires: Long = System.currentTimeMillis() / 1000 + 3600) =
        AccountIdentity("test-id", "test_user", "opaque-test-token", "https://example.test", expires)

    @Test fun credentialOnlyGoesToTheLoggedInBackend() {
        AccountSession.accept(identity())
        assertEquals("opaque-test-token", AccountSession.tokenFor("https://example.test"))
        assertEquals("", AccountSession.tokenFor("https://another.test"))
        assertEquals("", AccountSession.tokenFor("http://example.test"))
    }
    @Test fun expiredCredentialIsNotSent() {
        AccountSession.accept(identity(1))
        assertEquals("", AccountSession.tokenFor("https://example.test"))
    }
    @Test fun logoutAndAccountSwitchClearPriorKnowledge() {
        AccountSession.accept(identity())
        TechRouteKnowledgeStore.latestManualId = "previous-user-manual"
        AccountSession.accept(identity().copy(id = "another-user"))
        assertNull(TechRouteKnowledgeStore.latestManualId)
        AccountSession.clear()
        assertNull(AccountSession.current)
        assertEquals("", AccountSession.tokenFor("https://example.test"))
    }
}
