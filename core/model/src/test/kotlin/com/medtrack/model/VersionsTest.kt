package com.medtrack.model

import org.junit.Assert.*
import org.junit.Test

class VersionsTest {
    @Test fun repository() {
        assertEquals("owner/MedTrack",githubRepository("https://github.com/owner/MedTrack.git"))
        assertEquals("owner/demo",githubRepository("owner/demo"))
        listOf("","https://github.com.evil.org/a/b","a/..","user:pwd@host/repo","a/b?token=secret","a/b/releases","a/b#tag").forEach {assertNull(githubRepository(it))}
    }
    @Test fun updateChecks() {
        assertTrue(updateStatus(false,true,6,7).contains("包名不同"))
        assertTrue(updateStatus(true,false,6,7).contains("证书不同"))
        assertTrue(updateStatus(true,true,7,6).contains("较旧"))
        assertTrue(updateStatus(true,true,7,7).contains("相同"))
        assertTrue(updateStatus(true,true,6,7).contains("更高"))
    }
}
