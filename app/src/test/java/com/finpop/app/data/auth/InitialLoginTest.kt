package com.finpop.app.data.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialLoginTest {
    @Test fun newGuestDoesNotRequireTimestamps() {
        assertTrue(needsRules(seen = false, guest = true, initialLogin = false))
    }

    @Test fun existingGuestWithoutFlagCanSeeMissedGuide() {
        assertTrue(needsRules(seen = null, guest = true, initialLogin = false))
    }

    @Test fun dismissedGuideStaysClosed() {
        assertFalse(needsRules(seen = true, guest = true, initialLogin = true))
        assertFalse(needsRules(seen = true, guest = false, initialLogin = true))
    }

    @Test fun returningGoogleAccountWithoutFlag() {
        assertFalse(needsRules(seen = null, guest = false, initialLogin = false))
    }

    @Test fun freshAccount() {
        assertTrue(isInitialLogin(1000, 1100, 4500))
    }

    @Test fun returningUser() {
        assertFalse(isInitialLogin(1000, 30000, 31000))
    }

    @Test fun restoredOldSession() {
        assertFalse(isInitialLogin(1000, 1100, 86400000))
    }
}
