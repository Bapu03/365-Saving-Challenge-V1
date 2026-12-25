package com.bapu.saving365;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

public class SavingWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) {
            manager.updateAppWidget(id, build(context));
        }
    }

    public static void refreshAll(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, SavingWidget.class));
            for (int id : ids) {
                manager.updateAppWidget(id, build(context));
            }
        } catch (Exception ignored) {
            // The widget must never crash the app.
        }
    }

    private static String loadRaw(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("CapacitorStorage", Context.MODE_PRIVATE);
        String raw = prefs.getString("save365_widget", null);
        if (raw == null) {
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                if (e.getKey().endsWith("save365_widget") && e.getValue() instanceof String) {
                    raw = (String) e.getValue();
                }
            }
        }
        return raw;
    }

    private static boolean isPaused(JSONArray pauses, int day) {
        if (pauses == null) return false;
        for (int i = 0; i < pauses.length(); i++) {
            JSONObject r = pauses.optJSONObject(i);
            if (r == null) continue;
            int from = r.optInt("from", 0);
            boolean open = r.isNull("to");
            int to = r.optInt("to", 0);
            if (day >= from && (open || day <= to)) return true;
        }
        return false;
    }

    private static RemoteViews build(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_saving);
        String title = "\uD83D\uDCB0 365 Saving";
        String main = "Open the app";
        String sub = "";
        try {
            String raw = loadRaw(context);
            if (raw != null) {
                JSONObject j = new JSONObject(raw);
                JSONObject flips = j.optJSONObject("flips");
                JSONObject added = j.optJSONObject("added");
                JSONArray pauses = j.optJSONArray("pauses");
                JSONObject l = j.optJSONObject("L");
                final int YEAR = j.optInt("year", 2027);
                boolean hide = j.optBoolean("hide", false);
                if (flips == null) flips = new JSONObject();
                if (added == null) added = new JSONObject();
                if (l == null) l = new JSONObject();

                Calendar now = Calendar.getInstance();
                int year = now.get(Calendar.YEAR);
                int day;
                if (year < YEAR) {
                    day = 0;
                } else if (year > YEAR) {
                    day = 366;
                } else {
                    day = now.get(Calendar.DAY_OF_YEAR);
                }

                long total = 0;
                Iterator<String> keys = added.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    total += flips.optInt(k, 0);
                }

                String dayKey = String.valueOf(day);
                if (day < 1) {
                    Calendar start = new GregorianCalendar(YEAR, Calendar.JANUARY, 1);
                    long diff = start.getTimeInMillis() - now.getTimeInMillis();
                    int left = (int) Math.ceil(diff / 86400000.0);
                    main = l.optString("notyet", "Starts 1 Jan 2027").replace("{n}", String.valueOf(left));
                } else if (day > 365) {
                    main = l.optString("ended", "Challenge complete");
                } else if (flips.has(dayKey)) {
                    String amt = String.valueOf(flips.optInt(dayKey, 0));
                    if (added.has(dayKey)) {
                        main = l.optString("done", "Done").replace("{n}", amt);
                    } else {
                        main = l.optString("addamt", "Add").replace("{n}", amt);
                    }
                } else if (isPaused(pauses, day)) {
                    main = l.optString("paused", "Paused");
                } else {
                    main = l.optString("flip", "Flip today");
                }

                int shownDay = Math.max(0, Math.min(day, 365));
                if (hide) {
                    sub = l.optString("day", "Day") + " " + shownDay + "/365";
                } else {
                    sub = l.optString("tot", "Total") + " \u20B9" + String.format(Locale.US, "%,d", total)
                            + "  \u2022  " + l.optString("day", "Day") + " " + shownDay + "/365";
                }
            }
        } catch (Exception ignored) {
            // Keep the default texts if the saved data cannot be read.
        }

        views.setTextViewText(R.id.w_title, title);
        views.setTextViewText(R.id.w_main, main);
        views.setTextViewText(R.id.w_sub, sub);

        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch != null) {
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getActivity(context, 0, launch, flags);
            views.setOnClickPendingIntent(R.id.widget_root, pi);
        }
        return views;
    }
}
