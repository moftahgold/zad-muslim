package com.zadalmuslim.app

import android.app.Application
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.Phone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/** The app as it is installed: from the first start to the prayers, and through every screen by its own buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 31, 33, 34, 36], qualifiers = "ar-rLY-ldrtl-w390dp-h844dp-xhdpi")
class WholeAppTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule { base, about ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() {
                ShadowBuild.setManufacturer("HONOR")
                val app = ApplicationProvider.getApplicationContext<Application>()
                if ("again" in about.methodName) app.zad.settings.update { it.copy(introDone = true, askedIn = -1) }
                if ("screen" in about.methodName) app.zad.settings.update { it.copy(introDone = true, askedIn = Phone.installedAt(app)) }
                base.evaluate()
            }
        }
    }.around(compose)

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun press(matcher: SemanticsMatcher) {
        compose.onAllNodes(matcher and hasClickAction()).onFirst().performClick()
        compose.waitForIdle()
    }

    private fun press(name: String) = press(hasText(name, substring = true) or hasContentDescription(name, substring = true))

    private fun throughTheSteps(): Int {
        var steps = 0
        while (!shows("ابدأ استعمال التطبيق")) {
            press("ليس الآن")
            assertTrue("no end", ++steps < 12)
        }
        press("ابدأ استعمال التطبيق")
        compose.waitUntil(5000) { shows("متبقي على") }
        return steps
    }

    @Test
    fun `the first start leads to the prayers`() {
        press("ابدأ")
        press("اختر مدينتي بنفسي")
        compose.waitUntil(5000) { shows("اعتمد") }
        press("اعتمد")
        throughTheSteps()
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(app.zad.settings.current.introDone)
        assertEquals(Phone.installedAt(app), app.zad.settings.current.askedIn)
    }

    @Test
    fun `an app that is updated asks again for what is missing`() {
        assertTrue(shows("أكمل ضبط هاتفك"))
        press("ابدأ")
        assertTrue(throughTheSteps() >= 2)
    }

    @Test
    fun `every screen opens and comes back`() {
        compose.waitUntil(5000) { shows("متبقي على") }
        for (tab in listOf("القبلة", "الأذكار", "المساجد", "الصلاة")) press(hasText(tab) and !hasText("اتجاه", substring = true))
        press("الإعدادات")
        for (row in listOf("صوت الأذان", "التنبيهات", "ضبط الهاتف", "سياسة الخصوصية")) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(row, substring = true) and hasClickAction())
            press(row)
            if (row == "صوت الأذان") {
                press("مشاهير المؤذنين")
                press("أضف")
                compose.waitUntil(5000) { shows("تحميل المادة") }
                press("أضفه من المتصفح أو من ملفاتك")
                compose.waitUntil(5000) { shows("افتح صفحته") }
                press("أغلق")
                press("رجوع")
            }
            press("رجوع")
            assertTrue(row, shows("الإعدادات"))
        }
        press("رجوع")
        TestMushaf.server("good").use(::throughTheMushaf)
        press("رجوع")
        compose.waitUntil(5000) { shows("متبقي على") }
    }

    /** On a phone that has none of its pages yet. */
    private fun throughTheMushaf(source: TestMushaf.Server) {
        TestMushaf.empty(ApplicationProvider.getApplicationContext(), source.address)
        press(hasText("المصحف"))
        compose.waitUntil(5000) { shows("كيف تريد المصحف؟") }
        press("صفحة صفحة وأنا أقرأ")
        compose.waitUntil(5000) { shows("صفحة 1") && !shows("كيف تريد المصحف؟") }
        press("نسخة المصحف وألوانه")
        compose.waitUntil(5000) { shows("أحكام التجويد") }
        press("أحكام التجويد")
        press("أغلق")
        press("الفهرس والعلامات")
        press("البقرة")
        compose.waitUntil(5000) { shows("صفحة 2") }
        press("الصفحة التالية")
        press("الصفحة التالية")
        compose.waitUntil(20_000) { shows("صفحة 4") && !shows("جارٍ تنزيل الصفحة 4") }
        assertTrue(source.asked.any { "hafs/01.zad" in it })
        assertTrue(!shows("لا إنترنت الآن"))
    }
}
