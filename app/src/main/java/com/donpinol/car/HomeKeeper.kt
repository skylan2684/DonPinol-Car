package com.donpinol.car

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/** Utilidades Android para mantener DonPinol Car como pantalla de inicio. */
object HomeKeeper {

    const val PREF_ENABLED = "home_keeper"        // por defecto: activado
    const val PREF_ASKED_OVERLAY = "overlay_asked"

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences("donpinol", Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, true)

    /** Desde Android 10 una app en segundo plano solo puede abrir pantallas si tiene "mostrar sobre otras apps". */
    fun canStartFromBackground(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(ctx)

    fun launcherPackages(ctx: Context): Set<String> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.toSet()
    }

    /** App visible ahora. Solo se sabe si el usuario dio "acceso de uso"; si no, null. */
    fun foregroundPackage(ctx: Context): String? {
        return try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            @Suppress("DEPRECATION")
            val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            if (mode != AppOpsManager.MODE_ALLOWED) return null
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000L, now)
            stats?.maxByOrNull { it.lastTimeUsed }?.packageName
        } catch (_: Exception) {
            null
        }
    }

    fun bringToFront(ctx: Context) {
        val i = Intent(ctx, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        try { ctx.startActivity(i) } catch (_: Exception) {}
    }

    fun tryBringToFront(ctx: Context) {
        if (HomeKeeperLogic.shouldBringToFront(
                enabled(ctx), canStartFromBackground(ctx), foregroundPackage(ctx),
                launcherPackages(ctx), ctx.packageName)) bringToFront(ctx)
    }

    fun startService(ctx: Context) {
        if (!enabled(ctx)) return
        val i = Intent(ctx, HomeKeeperService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        } catch (_: Exception) {}
    }

    /** Pide una sola vez el permiso de "mostrar sobre otras apps". Devuelve true si abrio la pantalla de ajustes. */
    fun askOverlayOnce(ctx: Context): Boolean {
        if (canStartFromBackground(ctx)) return false
        val prefs = ctx.getSharedPreferences("donpinol", Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_ASKED_OVERLAY, false)) return false
        prefs.edit().putBoolean(PREF_ASKED_OVERLAY, true).apply()
        return try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Exception) { false }
    }
}
