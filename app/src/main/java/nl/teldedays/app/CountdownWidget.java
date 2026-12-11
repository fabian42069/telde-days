package nl.teldedays.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Home screen widget: "12 days until Concert". */
public class CountdownWidget extends AppWidgetProvider {

    static final String ACTION_MIDNIGHT = "nl.teldedays.app.MIDNIGHT";

    /** What the widget shows; also used by the app's own preview. */
    static final class Text {
        String big, unit, until, title, when, emoji, pre = "";
        boolean today;
        boolean empty;
    }

    static Text describe(Context c) {
        Text t = new Text();
        Updater.Item it = Updater.next(c);
        if (it == null) {
            t.empty = true;
            String err = Updater.data(c).getString("error", null);
            if (new SecureStore(c).load() == null) t.title = I18n.s(c, "w_connect");
            else if (Updater.data(c).getLong("updated", 0) == 0) t.title = err != null ? I18n.s(c, "w_failed", err) : I18n.s(c, "w_updating");
            else t.title = I18n.s(c, "w_nothing");
            return t;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), it.date);
        String emoji = it.emoji.isEmpty() ? "🎉" : it.emoji;
        t.emoji = emoji;
        if (days == 0) {
            t.today = true;
            t.big = I18n.s(c, "today"); t.unit = ""; t.until = I18n.s(c, "today");
        } else {
            t.pre = I18n.s(c, "in");
            t.big = String.valueOf(days);
            t.unit = I18n.s(c, days == 1 ? "day" : "days");
            t.until = I18n.s(c, "until", emoji);
        }
        t.title = it.title.isEmpty() ? I18n.s(c, "no_title") : it.title;
        t.when = I18n.date(c, it.date) + (it.time.isEmpty() ? "" : " · " + it.time);
        return t;
    }

    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, CountdownWidget.class))) update(c, m, id);
        scheduleMidnight(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
        scheduleMidnight(c);
        Updater.schedule(c);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        String a = intent.getAction();
        if (ACTION_MIDNIGHT.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            refreshAll(c);
            Updater.schedule(c);
        }
    }

    private static void update(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_countdown);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, open,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));

        Text t = describe(c);
        // Layout: [emoji]  title / date  ............  number / "days"
        int vis = t.empty ? View.GONE : View.VISIBLE;
        v.setViewVisibility(R.id.emoji, vis);
        v.setViewVisibility(R.id.count, vis);
        v.setViewVisibility(R.id.when, vis);
        v.setTextViewText(R.id.title, t.title);
        if (!t.empty) {
            v.setTextViewText(R.id.emoji, t.emoji);
            v.setTextViewText(R.id.big, t.big);
            v.setTextViewTextSize(R.id.big, android.util.TypedValue.COMPLEX_UNIT_SP, t.today ? 20 : 36);
            v.setTextViewText(R.id.pre, t.pre);
            v.setViewVisibility(R.id.pre, t.pre.isEmpty() ? View.GONE : View.VISIBLE);
            v.setTextViewText(R.id.unit, t.unit);
            v.setViewVisibility(R.id.unit, t.unit.isEmpty() ? View.GONE : View.VISIBLE);
            v.setTextViewText(R.id.when, t.when);
        }
        m.updateAppWidget(id, v);
    }

    /** Wakes the widget just after midnight so the number of days goes down. */
    private static void scheduleMidnight(Context c) {
        long at = LocalDate.now().plusDays(1).atTime(LocalTime.of(0, 0, 30))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Intent i = new Intent(c, CountdownWidget.class).setAction(ACTION_MIDNIGHT);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        c.getSystemService(AlarmManager.class).set(AlarmManager.RTC, at, pi);
    }
}
