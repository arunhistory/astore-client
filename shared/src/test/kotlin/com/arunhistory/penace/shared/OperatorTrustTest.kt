package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class OperatorTrustTest {
    @Test
    fun releaseVector() {
        val keys = OperatorTrust.initial(mapOf("243f8afd5b18d987" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEuTypRagI7uhz0W_jZCk1t2s6BH3VjfXaB8iVckhLJ1DWsmJEA-BhuHGqQb6R_zPWWUYMSO-qejhwQYoe2_ptaQ"))
        val release = OperatorTrust.release("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n", "MEUCIHg0mHNbhqTByy1G_g5qP4kFl8RvZ5ite8qkNY3Lqd71AiEAorZtAKQFf-SDNkTwTsTaYlTsnnOXLFIP8l5lZWEuX-Q", "243f8afd5b18d987", keys)
        assertEquals("kingdom30", release.app)
        assertEquals(16L, release.versionCode)
    }

    @Test(expected = StatementException::class)
    fun alteredRelease() {
        val keys = OperatorTrust.initial(mapOf("243f8afd5b18d987" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEuTypRagI7uhz0W_jZCk1t2s6BH3VjfXaB8iVckhLJ1DWsmJEA-BhuHGqQb6R_zPWWUYMSO-qejhwQYoe2_ptaQ"))
        OperatorTrust.release("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=17\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n", "MEUCIHg0mHNbhqTByy1G_g5qP4kFl8RvZ5ite8qkNY3Lqd71AiEAorZtAKQFf-SDNkTwTsTaYlTsnnOXLFIP8l5lZWEuX-Q", "243f8afd5b18d987", keys)
    }
}
