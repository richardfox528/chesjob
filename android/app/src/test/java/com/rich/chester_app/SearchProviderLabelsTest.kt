package com.rich.chester_app

import com.rich.chester_app.ui.screens.searchProviderDisplayName
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchProviderLabelsTest {
    @Test
    fun formatsKnownAndUnknownProviderNames() {
        assertEquals("Remote OK", searchProviderDisplayName("remoteok"))
        assertEquals("Get on Board", searchProviderDisplayName("getonbrd"))
        assertEquals("Jobicy", searchProviderDisplayName("jobicy"))
        assertEquals("Newprovider", searchProviderDisplayName("newprovider"))
    }
}
