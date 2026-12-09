package dev.scanmobile;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.AlertDialog;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private LinearLayout content;
    private TextView status;
    private EditText search;
    private final List<AppRow> apps = new ArrayList<>();
    private String foregroundPackage;
    private boolean scanned = false;

    private static final class AppRow {
        final String label, packageName;
        final String[] activities;
        final Drawable icon;
        AppRow(String label, String packageName, String[] activities, Drawable icon) {
            this.label = label; this.packageName = packageName; this.activities = activities; this.icon = icon;
        }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, dp(10));

        TextView title = new TextView(this);
        title.setText("ScanMobile 0.1.4 · приложения");
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, dp(10), 0, dp(8));
        root.addView(status);

        Button usageAccess = new Button(this);
        usageAccess.setText("Открыть доступ к статистике использования");
        usageAccess.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        root.addView(usageAccess);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Поиск по названию или пакету");
        root.addView(search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { if (scanned) renderRows(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        Button scan = new Button(this);
        scan.setText("Сканировать / обновить список");
        scan.setOnClickListener(v -> refresh());
        root.addView(scan);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        status.setText("Сканирование по кнопке. Для отметки приложения на переднем плане отдельно включите Usage Access.");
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
        status.setText("Сканирую…");
        try {
            String[] foreground = foregroundApp();
            foregroundPackage = foreground[0];
            status.setText(hasUsageAccess()
                    ? "Последнее известное приложение на переднем плане: " + (foregroundPackage == null ? "нет данных" : foregroundPackage) + "\n" + foreground[1]
                    : "Usage Access не выдан. Разрешение включается в настройках Android; оно показывает приложение на переднем плане, не внутренний экран.");
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> installed = new ArrayList<>(pm.getInstalledApplications(PackageManager.GET_META_DATA));
            apps.clear();
            for (ApplicationInfo app : installed) {
                PackageInfo info;
                try { info = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES); }
                catch (PackageManager.NameNotFoundException ignored) { continue; }
                List<String> names = new ArrayList<>();
                if (info.activities != null) for (ActivityInfo activity : info.activities) names.add(activity.name);
                Drawable icon;
                try { icon = pm.getApplicationIcon(app); }
                catch (Exception ignored) { icon = getDrawable(android.R.drawable.sym_def_app_icon); }
                apps.add(new AppRow(pm.getApplicationLabel(app).toString(), app.packageName,
                        names.toArray(new String[0]), icon));
            }
            apps.sort((a, b) -> a.label.toLowerCase(Locale.ROOT).compareTo(b.label.toLowerCase(Locale.ROOT)));
            scanned = true;
            renderRows();
        } catch (Exception error) {
            status.setText("Ошибка сканирования: " + error.getClass().getSimpleName() + ". Проверьте доступ и попробуйте снова.");
        }
    }

    private void renderRows() {
        content.removeAllViews();
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int visible = 0;
        for (AppRow app : apps) {
            if (!app.label.toLowerCase(Locale.ROOT).contains(query) && !app.packageName.toLowerCase(Locale.ROOT).contains(query)) continue;
            visible++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(app.icon);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(48), dp(48));
            iconParams.setMarginEnd(dp(12));
            row.addView(icon, iconParams);
            TextView text = new TextView(this);
            text.setText(app.label + "\n" + app.packageName + "\nActivity: " + app.activities.length +
                    (app.packageName.equals(foregroundPackage) ? " · передний план" : ""));
            text.setTextSize(14);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> showAppDetails(app));
            content.addView(row);
            TextView divider = new TextView(this);
            divider.setText("────────────────────────────────────────");
            divider.setTextColor(0xffdddddd);
            content.addView(divider);
        }
        if (visible == 0) {
            TextView empty = new TextView(this);
            empty.setText(query.isEmpty() ? "Нет приложений для отображения." : "Совпадений не найдено.");
            empty.setPadding(dp(12), dp(18), dp(12), dp(18));
            content.addView(empty);
        }
    }

    private void showAppDetails(AppRow app) {
        StringBuilder list = new StringBuilder();
        for (String activity : app.activities) list.append(activity).append('\n');
        if (list.length() == 0) list.append("Нет опубликованных Activity");
        String manifestText;
        if (app.activities.length == 0) manifestText = "";
        else {
            StringBuilder xml = new StringBuilder();
            for (String name : app.activities) xml.append("<activity android:name=\"").append(name).append("\" />\n");
            manifestText = xml.toString();
        }
        new AlertDialog.Builder(this)
                .setTitle(app.label + " · Activity (" + app.activities.length + ")")
                .setMessage("Это компоненты, объявленные в манифесте, а не действия в реальном времени.\n\n" + list)
                .setPositiveButton("Скопировать список", (dialog, which) -> {
                    String copy = manifestText.isEmpty() ? list.toString() : manifestText;
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Activity manifest", copy));
                    Toast.makeText(this, "Список скопирован", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }
}
