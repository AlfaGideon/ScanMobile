package dev.scanmobile;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.AlertDialog;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Android platform UI bridge; app inventory remains a lightweight Android-side feature. */
public final class MainActivity extends Activity {
    private LinearLayout content;
    private TextView status;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, dp(12));

        TextView title = new TextView(this);
        title.setText("ScanMobile 0.1.3 · приложения");
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, dp(12), 0, dp(12));
        root.addView(status);

        Button usageAccess = new Button(this);
        usageAccess.setText("Разрешить доступ к статистике использования");
        usageAccess.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        root.addView(usageAccess);

        Button scan = new Button(this);
        scan.setText("Сканировать приложения");
        scan.setOnClickListener(v -> refresh());
        root.addView(scan);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        status.setText("Нажмите «Сканировать приложения», чтобы увидеть приложения и объявленные Activity.");
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception ignored) { return false; }
    }

    private String[] foregroundApp() {
        if (!hasUsageAccess()) return new String[] { null, "" };
        try {
            UsageStatsManager manager = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            long end = System.currentTimeMillis();
            UsageEvents events = manager.queryEvents(end - 24L * 60 * 60 * 1000, end);
            UsageEvents.Event event = new UsageEvents.Event();
            String lastPackage = null;
            long lastTime = 0;
            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(event);
                if (event.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND && event.getTimeStamp() >= lastTime) {
                    lastPackage = event.getPackageName();
                    lastTime = event.getTimeStamp();
                }
            }
            String time = lastTime == 0 ? "Время: —" : DateFormat.getDateTimeInstance().format(new Date(lastTime));
            return new String[] { lastPackage, time };
        } catch (Exception ignored) { return new String[] { null, "" }; }
    }

    @SuppressWarnings("deprecation")
    private void refresh() {
        content.removeAllViews();
        status.setText("Сканирую…");
        try {
            String[] foreground = foregroundApp();
            if (hasUsageAccess()) {
                status.setText("Последнее известное приложение на переднем плане: " +
                        (foreground[0] == null ? "нет данных" : foreground[0]) + "\n" + foreground[1]);
            } else {
                status.setText("Usage Access не выдан. Android может показать приложение на переднем плане, но не внутренний экран.");
            }

            PackageManager pm = getPackageManager();
            List<ApplicationInfo> apps = new ArrayList<>(pm.getInstalledApplications(PackageManager.GET_META_DATA));
            apps.sort((a, b) -> pm.getApplicationLabel(a).toString().toLowerCase(Locale.ROOT)
                    .compareTo(pm.getApplicationLabel(b).toString().toLowerCase(Locale.ROOT)));

            for (ApplicationInfo app : apps) {
                PackageInfo info;
                try { info = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES); }
                catch (PackageManager.NameNotFoundException ignored) { continue; }
                final android.content.pm.ActivityInfo[] activities = info.activities;
                final String label = pm.getApplicationLabel(app).toString();
                TextView row = new TextView(this);
                row.setText(label + "\n" + app.packageName + "\nActivity в манифесте: " +
                        (activities == null ? 0 : activities.length) +
                        (app.packageName.equals(foreground[0]) ? "\n● Последнее событие foreground" : ""));
                row.setTextSize(15);
                row.setPadding(dp(12), dp(14), dp(12), dp(14));
                row.setOnClickListener(v -> {
                    StringBuilder names = new StringBuilder();
                    if (activities != null) for (android.content.pm.ActivityInfo activity : activities) names.append(activity.name).append('\n');
                    if (names.length() == 0) names.append("Нет опубликованных Activity");
                    new AlertDialog.Builder(MainActivity.this).setTitle(label + " · Activity")
                            .setMessage("Компоненты из манифеста, не история действий и не текущий экран.\n\n" + names)
                            .setPositiveButton("Закрыть", null).show();
                });
                content.addView(row);
                TextView divider = new TextView(this);
                divider.setText("────────────────────────────────────────");
                divider.setTextColor(0xffdddddd);
                content.addView(divider);
            }
        } catch (Exception error) {
            status.setText("Ошибка сканирования: " + error.getClass().getSimpleName() + ". Проверьте разрешения и попробуйте снова.");
        }
    }
}
