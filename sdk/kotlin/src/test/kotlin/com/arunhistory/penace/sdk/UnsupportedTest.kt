package com.arunhistory.penace.sdk

import android.content.Context
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class UnsupportedTest {
    // 24 §16.2：Android 8.0 未満は Unsupported（試験の JVM では SDK_INT が 0）。
    @Test
    fun belowOreo() =
        runTest {
            val context = Proxy.newProxyInstance(javaClass.classLoader, arrayOf()) { _, _, _ -> null }
            assertEquals(PenaceResult.Unsupported, PenaceServices.connect(android.content.ContextWrapper(null) as Context))
            assertEquals(0, android.os.Build.VERSION.SDK_INT)
            check(context != null)
        }
}
