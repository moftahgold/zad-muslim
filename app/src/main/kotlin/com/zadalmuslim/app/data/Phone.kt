package com.zadalmuslim.app.data

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.zadalmuslim.app.alarm.Alarms

/** What the phone allows the app to do, and the system screens where the user can change it. */
object Phone {
    fun canNotify(context: Context): Boolean = com.zadalmuslim.app.alarm.Notices.allowed(context)

    /** From Android 14 a user can take away the right to open the adhan screen on a locked phone. */
    fun canOpenOverLock(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            NotificationManagerCompat.from(context).canUseFullScreenIntent()

    fun canFloat(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun canSilence(context: Context): Boolean =
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted

    fun isFreeOfBatteryLimits(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

    fun canBeExact(context: Context): Boolean = Alarms.canBeExact(context)

    fun openNotifications(context: Context) = open(
        context,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            details(context)
        },
    )

    fun openExact(context: Context) = open(
        context,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self(context))
        } else {
            details(context)
        },
    )

    fun openOverLock(context: Context) = open(
        context,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self(context))
        } else {
            details(context)
        },
    )

    fun openFloat(context: Context) = open(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self(context)))

    fun openSilence(context: Context) = open(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))

    fun openBattery(context: Context) = open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    fun openLocation(context: Context) = open(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    fun openDetails(context: Context) = open(context, details(context))

    /** The maker of the phone, when it is one whose phones put apps to sleep in ways of their own. */
    val strictMaker: String? by lazy { strictMaker(Build.MANUFACTURER) }

    internal fun strictMaker(maker: String): String? = STRICT.entries.find { maker.lowercase().contains(it.key) }?.value?.name

    /** Opens the maker's own list of apps that may start by themselves. Its place differs from phone to phone. */
    fun openAutostart(context: Context) {
        val screens = STRICT.entries.find { Build.MANUFACTURER.lowercase().contains(it.key) }?.value?.screens.orEmpty()
        for (screen in screens) {
            val (pack, name) = screen.split('/')
            val intent = Intent().setComponent(ComponentName(pack, if (name.startsWith('.')) pack + name else name))
            if (start(context, intent)) return
        }
        openDetails(context)
    }

    /** In whichever map app the user has, or in the browser when there is none. */
    fun openRoute(context: Context, mosque: Mosque) {
        val at = "${mosque.place.latitude},${mosque.place.longitude}"
        val map = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at(${Uri.encode(mosque.title)})"))
        if (!start(context, map)) openWeb(context, "https://www.google.com/maps/dir/?api=1&travelmode=walking&destination=$at")
    }

    fun openWeb(context: Context, address: String) {
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    }

    private fun open(context: Context, intent: Intent) {
        if (!start(context, intent)) start(context, details(context))
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun details(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self(context))

    private fun self(context: Context) = Uri.fromParts("package", context.packageName, null)

    private class Maker(val name: String, vararg val screens: String)

    private val xiaomi = Maker("شاومي", "com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity")
    private val oppo = Maker(
        "أوبو وريلمي",
        "com.coloros.safecenter/.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter/.startupapp.StartupAppListActivity",
        "com.oppo.safe/.permission.startup.StartupAppListActivity",
    )
    private val transsion = Maker("إنفينكس وتكنو", "com.transsion.phonemaster/com.cyin.himgr.autostart.AutoStartActivity")
    private val huawei = Maker(
        "هواوي",
        "com.huawei.systemmanager/.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager/.appcontrol.activity.StartupAppControlActivity",
        "com.huawei.systemmanager/.optimize.process.ProtectActivity",
    )

    private val STRICT = mapOf(
        "xiaomi" to xiaomi, "redmi" to xiaomi, "poco" to xiaomi,
        "oppo" to oppo, "realme" to oppo,
        "oneplus" to Maker("وان بلس", "com.oneplus.security/.chainlaunch.view.ChainLaunchAppListActivity"),
        "vivo" to Maker(
            "فيفو",
            "com.vivo.permissionmanager/.activity.BgStartUpManagerActivity",
            "com.iqoo.secure/.ui.phoneoptimize.BgStartUpManager",
        ),
        "infinix" to transsion, "tecno" to transsion, "itel" to transsion,
        "huawei" to huawei,
        "honor" to Maker("هونر", "com.hihonor.systemmanager/.startupmgr.ui.StartupNormalAppListActivity", *huawei.screens),
        "asus" to Maker("أسوس", "com.asus.mobilemanager/.autostart.AutoStartActivity"),
        "samsung" to Maker("سامسونج", "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity"),
    )
}
