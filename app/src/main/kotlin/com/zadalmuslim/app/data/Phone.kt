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

    /** A new number after the app was removed and installed again, when Android gives its settings back but not its permissions. */
    fun installedAt(context: Context): Long = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime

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

    /**
     * The maker of the phone, when it is one whose phones put apps to sleep in ways of their own.
     * No phone tells whether its own list lets this app through, so [how] says what to press there.
     */
    class Maker(
        val name: String,
        /** What the phone calls its own rule, and what it does to an adhan. */
        val rule: String,
        val why: String,
        /** What to press on the page, in order. */
        val how: List<String>,
        /** Where the page is when the button does not reach it. */
        val place: String,
        internal val screens: List<String>,
        /** What to press in the list of battery limits. The names there differ too. */
        val battery: List<String> = listOf("اختر «كل التطبيقات» من أعلى القائمة.", "اضغط زاد المسلم، ثم اختر «عدم التحسين»."),
        /** Two makers have a switch of their own for windows over the lock screen. */
        val overLock: OverLock? = null,
    )

    class OverLock(val how: List<String>, internal val screen: String, internal val extra: String)

    fun maker(name: String = Build.MANUFACTURER): Maker? = STRICT.entries.find { name.lowercase().contains(it.key) }?.value

    /** Opens the maker's own list of apps that may start by themselves. Its place differs from phone to phone. */
    fun openAutostart(context: Context) {
        for (screen in maker()?.screens.orEmpty()) if (start(context, Intent().setComponent(component(screen)))) return
        openDetails(context)
    }

    /** The maker's own switches for this app, where showing over the lock screen is one of them. */
    fun openMakerOverLock(context: Context) {
        val over = maker()?.overLock ?: return openDetails(context)
        if (!start(context, Intent().setComponent(component(over.screen)).putExtra(over.extra, context.packageName))) openDetails(context)
    }

    private fun component(screen: String): ComponentName {
        val (pack, name) = screen.split('/')
        return ComponentName(pack, if (name.startsWith('.')) pack + name else name)
    }

    /**
     * From Android 15 an app from outside a store cannot be let over other apps until the user allows it
     * once more in the menu of the app's page.
     */
    fun isHeldBack(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || canFloat(context)) return false
        val from = try {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            null
        }
        return from !in STORES
    }

    private val STORES = setOf(
        "com.android.vending", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.hihonor.appmarket", "com.xiaomi.mipicks",
        "com.heytap.market", "com.oppo.market", "com.vivo.appstore", "com.transsnet.store",
    )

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

    private const val FIND = "ابحث عن زاد المسلم في القائمة."
    private const val TURN_ON = "شغّل الزر الذي بجانبه."
    private const val AUTOSTART = "التشغيل التلقائي"

    private fun stops(name: String) = "هواتف $name توقف التطبيقات لتوفير البطارية، فقد لا يأتي الأذان والشاشة مطفأة أو بعد إعادة التشغيل."

    private val huaweiScreens = listOf(
        "com.huawei.systemmanager/.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager/.appcontrol.activity.StartupAppControlActivity",
        "com.huawei.systemmanager/.optimize.process.ProtectActivity",
    )

    // Honor and Huawei share the page and its names.
    private fun launchManager(name: String, screens: List<String>) = Maker(
        name, "تشغيل التطبيقات", stops(name),
        listOf(
            "ابحث عن زاد المسلم وأطفئ الزر الذي بجانبه، فهو «إدارة تلقائية».",
            "شغّل الخيارات الثلاثة التي تظهر، ومنها «التشغيل في الخلفية».",
            "اضغط «موافق».",
        ),
        "مدير الهاتف، ثم «تشغيل التطبيقات»", screens,
        listOf("اختر «جميع التطبيقات» من أعلى القائمة.", "اضغط زاد المسلم، ثم «عدم السماح»، ثم «موافق»."),
    )

    private val honor = launchManager(
        "هونر",
        listOf(
            "com.hihonor.systemmanager/.startupmgr.ui.StartupNormalAppListActivity",
            "com.hihonor.systemmanager/.appcontrol.activity.StartupAppControlActivity",
        ) + huaweiScreens,
    )
    private val huawei = launchManager("هواوي", huaweiScreens)

    private val xiaomi = Maker(
        "شاومي", AUTOSTART, stops("شاومي"), listOf(FIND, TURN_ON), "تطبيق الأمان، ثم الأذونات، ثم «التشغيل التلقائي»",
        listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity"),
        overLock = OverLock(
            listOf("شغّل «العرض على شاشة القفل».", "شغّل «عرض النوافذ المنبثقة أثناء التشغيل في الخلفية»."),
            "com.miui.securitycenter/com.miui.permcenter.permissions.PermissionsEditorActivity", "extra_pkgname",
        ),
    )

    private fun oplus(name: String, vararg first: String) = Maker(
        name, AUTOSTART, stops(name),
        listOf(
            "إن ظهرت قائمة، فشغّل الزر الذي بجانب زاد المسلم.",
            "وإن ظهرت صفحة التطبيق، فافتح «استخدام البطارية» واسمح بالتشغيل التلقائي وبالنشاط في الخلفية.",
        ),
        "الإعدادات، ثم التطبيقات، ثم زاد المسلم، ثم «استخدام البطارية»",
        first.toList() + listOf(
            "com.coloros.safecenter/.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter/.startupapp.StartupAppListActivity",
            "com.oppo.safe/.permission.startup.StartupAppListActivity",
        ),
    )

    private val transsion = Maker(
        "إنفينكس وتكنو", AUTOSTART, stops("إنفينكس وتكنو"), listOf(FIND, TURN_ON), "تطبيق Phone Master، ثم «التشغيل التلقائي»",
        listOf("com.transsion.phonemaster/com.cyin.himgr.autostart.AutoStartActivity"),
    )

    private val STRICT = mapOf(
        "honor" to honor, "huawei" to huawei,
        "xiaomi" to xiaomi, "redmi" to xiaomi, "poco" to xiaomi,
        "oppo" to oplus("أوبو"), "realme" to oplus("ريلمي"),
        "oneplus" to oplus("وان بلس", "com.oneplus.security/.chainlaunch.view.ChainLaunchAppListActivity"),
        "vivo" to Maker(
            "فيفو", AUTOSTART, stops("فيفو"), listOf(FIND, TURN_ON), "مدير الأذونات، ثم «التشغيل التلقائي»",
            listOf("com.vivo.permissionmanager/.activity.BgStartUpManagerActivity", "com.iqoo.secure/.ui.phoneoptimize.BgStartUpManager"),
            overLock = OverLock(
                listOf("شغّل «العرض على شاشة القفل».", "شغّل النوافذ المنبثقة في الخلفية."),
                "com.vivo.permissionmanager/.activity.SoftPermissionDetailActivity", "packagename",
            ),
        ),
        "infinix" to transsion, "tecno" to transsion, "itel" to transsion,
        "asus" to Maker(
            "أسوس", AUTOSTART, stops("أسوس"), listOf(FIND, TURN_ON), "تطبيق Mobile Manager، ثم «التشغيل التلقائي»",
            listOf("com.asus.mobilemanager/.autostart.AutoStartActivity", "com.asus.mobilemanager/.MainActivity"),
        ),
        "samsung" to Maker(
            "سامسونج", "سكون التطبيقات", "هواتف سامسونج تضع التطبيقات في السكون إذا لم تفتحها أيامًا، فقد يتأخر الأذان.",
            listOf("افتح «حدود استخدام الخلفية».", "أضف زاد المسلم إلى قائمة التطبيقات التي لا توضع في السكون."),
            "الإعدادات، ثم البطارية، ثم «حدود استخدام الخلفية»",
            listOf(
                "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
                "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity",
            ),
            listOf("اختر «كل التطبيقات» من أعلى القائمة.", "أطفئ الزر الذي بجانب زاد المسلم."),
        ),
    )
}
