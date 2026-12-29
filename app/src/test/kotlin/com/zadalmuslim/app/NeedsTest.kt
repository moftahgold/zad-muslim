package com.zadalmuslim.app

import android.Manifest
import android.app.Application
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.ui.Need
import com.zadalmuslim.app.ui.needs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/** What the first start asks for, on old and new versions of Android and on phones of each maker. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 30, 31, 33, 34, 36])
class NeedsTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private fun keys() = needs(app).map { it.key }

    @Test
    fun `each version asks for what it can hold back, and for nothing it does not know`() {
        ShadowBuild.setManufacturer("Google")
        val sdk = Build.VERSION.SDK_INT
        val vital = needs(app).filter { !it.optional }.map { it.key }
        assertEquals(listOfNotNull(Need.NOTIFY, "exact".takeIf { sdk >= 31 }, "lock".takeIf { sdk >= 34 }, "battery"), vital)
        assertTrue(needs(app).filter { it.optional }.map { it.key }.containsAll(listOf(Need.FLOAT, Need.SILENCE)))
    }

    @Test
    fun `phones of strict makers get their own page, with what to press`() {
        for (maker in listOf("HONOR", "HUAWEI", "Xiaomi", "OPPO", "realme", "OnePlus", "vivo", "INFINIX", "TECNO", "samsung", "asus")) {
            ShadowBuild.setManufacturer(maker)
            val page = needs(app).single { it.key == "autostart" }
            assertTrue(maker, page.how.isNotEmpty() && page.place != null && page.about.isNotBlank())
            assertNull(maker, page.granted(app))
        }
        ShadowBuild.setManufacturer("Xiaomi")
        assertTrue("makerLock" in keys())
        ShadowBuild.setManufacturer("HONOR")
        assertEquals("هونر", Phone.maker()?.name)
        assertTrue(needs(app).first { it.key == "battery" }.how.any { "عدم السماح" in it })
    }

    @Test
    fun `every page opens, also where the page of the maker is missing`() {
        ShadowBuild.setManufacturer("HONOR")
        // The phone of the test knows none of these pages, so the last way out is taken.
        shadowOf(app).checkActivities(true)
        shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName("com.android.settings", "Details")).also {
            shadowOf(app.packageManager).addIntentFilterForActivity(
                android.content.ComponentName("com.android.settings", "Details"),
                android.content.IntentFilter(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    addCategory(android.content.Intent.CATEGORY_DEFAULT)
                    addDataScheme("package")
                },
            )
        }
        for (need in needs(app)) {
            need.open(app)
            assertEquals(need.key, android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity?.action)
        }
    }

    @Test
    fun `a limit that comes back by itself is noticed once`() {
        val power = shadowOf(app.getSystemService(android.os.PowerManager::class.java))
        if (Build.VERSION.SDK_INT >= 31) org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        power.setIgnoringBatteryOptimizations(app.packageName, false)
        assertFalse("never granted, so nothing was taken back", Alarms.heldAgain(app))
        power.setIgnoringBatteryOptimizations(app.packageName, true)
        assertFalse(Alarms.heldAgain(app))
        power.setIgnoringBatteryOptimizations(app.packageName, false)
        assertTrue(Alarms.heldAgain(app))
        assertFalse(Alarms.heldAgain(app))
    }

    @Test
    fun `nothing is asked that a store would refuse`() {
        val asked = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        assertTrue(Manifest.permission.SYSTEM_ALERT_WINDOW in asked)
        assertFalse(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS in asked)
    }
}
