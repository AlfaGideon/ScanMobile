package dev.scanmobile

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

/** Shows installed app manifest activities and, with Usage Access, the last foreground package. */
class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 16)
        }
        root.addView(TextView(this).apply {
            text = "ScanMobile 0.1.3 · приложения"
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
        })
        status = TextView(this).apply { textSize = 15f; setPadding(0, 16, 0, 16) }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Разрешить доступ к статистике использования"
            setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Сканировать приложения"
            setOnClickListener { refresh() }
        })
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        status.text = "Нажмите «Сканировать приложения», чтобы показать установленные приложения и их объявленные Activity."
    }

    private fun hasUsageAccess(): Boolean = try {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    private fun foregroundPackage(): Pair<String?, Long> {
        val manager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = manager.queryEvents(end - 24 * 60 * 60 * 1000L, end)
        val event = UsageEvents.Event()
        var latest: String? = null
        var timestamp = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && event.timeStamp >= timestamp) {
                latest = event.packageName
                timestamp = event.timeStamp
            }
        }
        return latest to timestamp
    }

    @Suppress("DEPRECATION")
    private fun refresh() {
        content.removeAllViews()
        status.text = "Сканирую…"
        try {
            val hasAccess = hasUsageAccess()
            val foreground = if (hasAccess) foregroundPackage() else (null to 0L)
            status.text = if (hasAccess) {
                val name = foreground.first ?: "нет данных"
                "Последнее известное приложение на переднем плане: $name\n" +
                    if (foreground.second > 0) DateFormat.getDateTimeInstance().format(Date(foreground.second)) else "Время: —"
            } else {
                "Usage Access не выдан. Android может показать только приложение на переднем плане, не внутренний экран."
            }

            val pm = packageManager
            val apps = if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else pm.getInstalledApplications(0)

            apps.sortedBy { pm.getApplicationLabel(it).toString().lowercase() }.forEach { app ->
                val info = try {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()))
                    } else pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES)
                } catch (_: Exception) { null }
                val activities = info?.activities.orEmpty()
                val label = pm.getApplicationLabel(app).toString()
                val row = TextView(this).apply {
                    text = "$label\n${app.packageName}\nActivity в манифесте: ${activities.size}" +
                        if (app.packageName == foreground.first) "\n● Последнее событие foreground" else ""
                    textSize = 15f
                    setPadding(12, 14, 12, 14)
                    setOnClickListener {
                        val names = activities.joinToString("\n") { it.name }.ifBlank { "Нет опубликованных Activity" }
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle("$label · Activity")
                            .setMessage("Это список компонентов из манифеста, а не история действий или текущий экран.\n\n$names")
                            .setPositiveButton("Закрыть", null).show()
                    }
                }
                content.addView(row)
                content.addView(TextView(this).apply {
                    text = "────────────────────────────────────────"
                    setTextColor(0xffdddddd.toInt())
                })
            }
        } catch (error: Exception) {
            status.text = "Ошибка сканирования: ${error.javaClass.simpleName}. Проверьте разрешения и попробуйте снова."
        }
    }
}
