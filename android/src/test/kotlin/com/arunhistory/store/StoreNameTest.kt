package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StoreNameTest {
    @Test
    fun wp15U01AppName() {
        val source = File(requireNotNull(System.getProperty("astore.android.source")))
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val resources = parser.parse(source.resolve("res/values/strings.xml"))
        val strings = resources.getElementsByTagName("string")
        val appName =
            (0 until strings.length)
                .map { strings.item(it) }
                .single { it.attributes.getNamedItem("name").nodeValue == "app_name" }
        assertEquals("PenACE.oc", appName.textContent)
        val manifest = parser.parse(source.resolve("AndroidManifest.xml"))
        val application = manifest.getElementsByTagName("application").item(0)
        assertEquals("@string/app_name", application.attributes.getNamedItem("android:label").nodeValue)
    }
}
