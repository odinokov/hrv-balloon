package com.hrvballoon

import com.hrvballoon.ui.TestText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Manifest and text rules that only show on a phone when they are broken. Unit tests run in the app/ directory. */
class AppResourcesTest {
    /**
     * An activity restarted for a configuration change loses the running session, and the app has no resources that
     * depend on any of them, so both activities handle them all (connecting a keyboard changes `keyboard` and `navigation`).
     */
    @Test fun noConfigurationChangeRestartsAnActivity() {
        val all = setOf(
            "mcc", "mnc", "locale", "touchscreen", "keyboard", "keyboardHidden", "navigation", "orientation", "screenLayout",
            "uiMode", "screenSize", "smallestScreenSize", "density", "layoutDirection", "colorMode", "fontScale",
            "fontWeightAdjustment", "grammaticalGender",
        )
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val activities = doc.getElementsByTagName("activity")
        assertEquals(2, activities.length)
        for (i in 0 until activities.length) {
            val a = activities.item(i).attributes
            val handled = a.getNamedItem("android:configChanges").nodeValue.split("|").toSet()
            assertEquals(a.getNamedItem("android:name").nodeValue, emptySet<String>(), all - handled)
        }
    }

    @Test fun helpStatesTheStarRuleAsCoded() {
        val help = TestText.strings.getValue("help_text")
        assertTrue(help.contains("A star falls in each 10 s window in which the balloon is at the ceiling, even for a moment."))
        assertFalse(help.contains("stays at the ceiling"))
    }

    @Test fun helpStatesTheRankThresholdAsCoded() {
        val help = TestText.strings.getValue("help_text")
        assertTrue(help.contains("Sessions rank after 2 min with a live estimate;"))
        assertFalse(help.contains("valid signal"))
    }

    @Test fun helpExplainsTheDottedBridgeInTheTraceParagraph() {
        assertTrue(
            TestText.strings.getValue("help_text").contains(
                "the band at the right edge is the breath you are in. Dotted stretches join gaps where beats were missing.\n\n",
            ),
        )
    }

    @Test fun helpOpensWithTheMedicalNotice() {
        assertTrue(
            TestText.strings.getValue("help_text").startsWith(
                "Not a medical device. It does not diagnose, treat, cure or prevent any medical condition. " +
                    "Ask a healthcare professional for medical advice.\n\n",
            ),
        )
    }

    @Test fun versionAndUpdateTextsTakeExactlyTheVersionOrUrl() {
        for (key in listOf("help_updates", "a11y_updates", "updates_no_browser")) {
            val text = TestText.strings.getValue(key)
            assertEquals(key, 1, Regex("%\\d+\\$[a-z]").findAll(text).count())
            assertTrue(key, text.contains("%1\$s"))
        }
    }
}
