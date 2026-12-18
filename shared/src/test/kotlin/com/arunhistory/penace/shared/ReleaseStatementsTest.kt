package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ReleaseStatementsTest {
    @Test
    fun release() {
        val result = ReleaseStatements.parse("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
        assertEquals("kingdom30", result.app)
        assertEquals("android", result.platform)
        assertEquals("jp.arun.kingdom30", result.packageName)
        assertEquals(16L, result.versionCode)
        assertEquals("3.0.1", result.versionName)
        assertEquals(1, result.files.size)
        assertEquals(52428800L, result.files.single().size)
        assertEquals(1797000000L, result.approvedAt)
        assertEquals("243f8afd5b18d987", result.keyId)
    }

    @Test
    fun syntax1() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V2\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected bad_header")
        } catch (e: StatementException) {
            assertEquals("bad_header", e.code)
        }
    }

    @Test
    fun syntax2() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V1\nplatform=android\napp=kingdom30\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected bad_order")
        } catch (e: StatementException) {
            assertEquals("bad_order", e.code)
        }
    }

    @Test
    fun syntax3() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1 beta\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected bad_value")
        } catch (e: StatementException) {
            assertEquals("bad_value", e.code)
        }
    }

    @Test
    fun syntax4() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected no_file")
        } catch (e: StatementException) {
            assertEquals("no_file", e.code)
        }
    }

    @Test
    fun syntax5() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F3F:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected bad_value")
        } catch (e: StatementException) {
            assertEquals("bad_value", e.code)
        }
    }

    @Test
    fun syntax6() {
        try {
            ReleaseStatements.parse("PENACE-RELEASE-V1\napp=kingdom30\nplatform=android\npackage=jp.arun.kingdom30\nversion_code=16\nversion_name=3.0.1\nfile=universal:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f:52428800:fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a\nnote=x\napproved_at=1797000000\nkey_id=243f8afd5b18d987\n")
            fail("Expected bad_order")
        } catch (e: StatementException) {
            assertEquals("bad_order", e.code)
        }
    }
}
