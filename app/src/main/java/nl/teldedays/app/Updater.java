package nl.teldedays.app;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fetches the calendar, lets Ollama judge new events, and saves the result for the widget. */
final class Updater {

    static final String SETTINGS = "settings", DATA = "data", VERDICTS = "verdicts", OVERRIDES = "overrides";
    private static final int MAX_EVENTS = 80, BATCH = 20;
    private static final int JOB_ID = 1;

    /** One upcoming event as the widget sees it. */
    static final class Item {
        final String key, title, original, emoji, time; final LocalDate date; final boolean fun;
        Item(String key, String title, String original, LocalDate date, String time, boolean fun, String emoji) {
            this.key = key; this.title = title; this.original = original; this.date = date; this.time = time;
            this.fun = fun; this.emoji = emoji;
        }
    }

    static SharedPreferences settings(Context c) { return c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE); }
    static SharedPreferences data(Context c) { return c.getSharedPreferences(DATA, Context.MODE_PRIVATE); }
    private static SharedPreferences overrides(Context c) { return c.getSharedPreferences(OVERRIDES, Context.MODE_PRIVATE); }

    /** Runs every few hours in the background (needs a network connection). */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(JOB_ID) != null) return;
        js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(4 * 60 * 60 * 1000L)
            .setPersisted(true)
            .build());
    }

    private static final Object LOCK = new Object();
    /** True while an update is running (also the background one), for the loading bar. */
    static volatile boolean running = false;
    /** Progress of the running update for the progress bar: 0..1000, and how many events the AI has judged. */
    static volatile int progress = 0, aiDone = 0, aiTotal = 0;

    /** Does the whole update. Returns null when it worked, otherwise an error message (also saved). */
    static String run(Context c) {
        synchronized (LOCK) {
            String err;
            running = true;
            progress = 0; aiDone = 0; aiTotal = 0;
            try {
                err = update(c);
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : e.toString();
            } finally {
                running = false;
            }
            data(c).edit().putString("error", err).putLong("tried", System.currentTimeMillis()).apply();
            CountdownWidget.refreshAll(c);
            return err;
        }
    }

    private static String update(Context c) throws Exception {
        SecureStore.Account acc = new SecureStore(c).load();
        if (acc == null) return I18n.s(c, "err_not_connected");
        SharedPreferences s = settings(c);
        String ollama = s.getString("ollamaUrl", ""), model = s.getString("model", "");
        if (ollama.isEmpty() || model.isEmpty()) return I18n.s(c, "err_choose_ollama");
        int days = s.getInt("days", 180);
        String lang = I18n.lang(c);

        // Which calendars: the ones the user ticked, or all of them.
        Set<String> chosen = new HashSet<>();
        JSONArray sel = new JSONArray(s.getString("calendars", "[]"));
        for (int i = 0; i < sel.length(); i++) chosen.add(sel.getString(i));
        List<String> hrefs = new ArrayList<>();
        if (chosen.isEmpty()) for (Nextcloud.Calendar cal : Nextcloud.calendars(acc)) hrefs.add(cal.href);
        else hrefs.addAll(chosen);

        LocalDate today = LocalDate.now(), last = today.plusDays(days);
        Map<String, Ics.Event> byKey = new LinkedHashMap<>();
        Map<String, Ics.Event> repeating = new HashMap<>(); // uid → the stored repeating event (with its first date)
        // Reading the calendar is the first 10% of the progress bar, the AI the other 90%.
        int done = 0;
        for (String href : hrefs) {
            progress = 100 * done++ / Math.max(1, hrefs.size());
            for (Ics.Event m : Nextcloud.masters(acc, href, today, last)) {
                if (m.freq != null) repeating.put(m.uid, m);
            }
            for (Ics.Event e : Nextcloud.events(acc, href, today, last)) {
                if (e.date.isBefore(today) || e.date.isAfter(last)) continue;
                byKey.put(e.key(), e);
            }
        }
        List<Ics.Event> events = new ArrayList<>(byKey.values());
        events.sort((a, b) -> {
            int d = a.date.compareTo(b.date);
            if (d != 0) return d;
            if (a.time == null) return b.time == null ? 0 : -1;
            return b.time == null ? 1 : a.time.compareTo(b.time);
        });
        if (events.size() > MAX_EVENTS) events = events.subList(0, MAX_EVENTS);

        // Repeating events: only the yearly ones count. A monthly reminder is only fun on its yearly date.
        for (Ics.Event e : events) {
            Ics.Event m = repeating.get(e.uid);
            if (m == null) continue;
            switch (m.freq) {
                case "YEARLY":
                    e.note = "(repeats every year)";
                    break;
                case "MONTHLY": case "WEEKLY": case "DAILY":
                    boolean anniversary = e.date.getYear() > m.date.getYear()
                        && e.date.getMonth() == m.date.getMonth() && e.date.getDayOfMonth() == m.date.getDayOfMonth();
                    if (anniversary) {
                        e.note = "(yearly anniversary)";
                    } else {
                        e.note = m.freq.equals("MONTHLY") ? "(repeats every month)"
                            : m.freq.equals("WEEKLY") ? "(repeats every week)" : "(repeats every day)";
                        e.forceNotFun = true;
                    }
                    break;
                default:
                    break;
            }
        }

        // Verdicts are remembered per event so Ollama only sees new ones.
        SharedPreferences vp = c.getSharedPreferences(VERDICTS, Context.MODE_PRIVATE);
        String likes = s.getString("likes", ""), dislikes = s.getString("dislikes", "");
        String fingerprint = Ollama.PROMPT_VERSION + "|" + ollama + "|" + model + "|" + lang + "|" + likes + "|" + dislikes;
        JSONObject cache = fingerprint.equals(vp.getString("for", null))
            ? new JSONObject(vp.getString("map", "{}")) : new JSONObject();

        List<Ics.Event> todo = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Ics.Event e : events) {
            String k = cacheKey(e);
            if (!cache.has(k) && seen.add(k)) todo.add(e);
        }
        progress = 100;
        aiTotal = todo.size();
        for (int i = 0; i < todo.size(); i += BATCH) {
            List<Ics.Event> batch = todo.subList(i, Math.min(todo.size(), i + BATCH));
            final int before = i;
            Map<Integer, Ollama.Verdict> v = Ollama.classify(ollama, model, likes, dislikes, lang, batch, n -> {
                aiDone = Math.min(aiTotal, before + n);
                progress = 100 + 900 * aiDone / Math.max(1, aiTotal);
            });
            for (int j = 0; j < batch.size(); j++) {
                Ollama.Verdict vd = v.get(j);
                if (vd == null) continue; // the model skipped it: try again next time
                cache.put(cacheKey(batch.get(j)), new JSONObject()
                    .put("fun", vd.fun).put("emoji", vd.emoji).put("title", vd.title));
            }
        }

        // Keep only verdicts of events that are still coming.
        JSONObject kept = new JSONObject();
        JSONArray out = new JSONArray();
        for (Ics.Event e : events) {
            String k = cacheKey(e);
            JSONObject v = cache.optJSONObject(k);
            if (v != null) kept.put(k, v);
            String nice = v != null ? v.optString("title", "") : "";
            out.put(new JSONObject()
                .put("key", k)
                .put("title", nice.isEmpty() ? e.title : nice)
                .put("original", e.title)
                .put("date", e.date.toString())
                .put("time", e.time != null ? e.time.toLocalTime().toString() : "")
                .put("fun", !e.forceNotFun && v != null && v.optBoolean("fun"))
                .put("emoji", v != null ? v.optString("emoji") : ""));
        }
        progress = 1000;
        vp.edit().putString("for", fingerprint).putString("map", kept.toString()).apply();
        data(c).edit().putString("events", out.toString()).putLong("updated", System.currentTimeMillis()).apply();
        return null;
    }

    /** Title + place + date: a repeating event can be fun on one date (its anniversary) and not on another. */
    private static String cacheKey(Ics.Event e) {
        return (e.title.trim() + "|" + e.location.trim() + "|" + e.date).toLowerCase();
    }

    /** All stored events from today on, with the user's own corrections applied. */
    static List<Item> items(Context c) {
        List<Item> list = new ArrayList<>();
        SharedPreferences ov = overrides(c);
        try {
            JSONArray a = new JSONArray(data(c).getString("events", "[]"));
            LocalDate today = LocalDate.now();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                LocalDate d = LocalDate.parse(o.getString("date"));
                if (d.isBefore(today)) continue;
                String key = o.optString("key");
                boolean fun = ov.contains(key) ? ov.getBoolean(key, false) : o.optBoolean("fun");
                list.add(new Item(key, o.optString("title"), o.optString("original"), d, o.optString("time"),
                    fun, o.optString("emoji")));
            }
        } catch (Exception ignored) { }
        return list;
    }

    /** The user taps an event: flip it between fun and not fun. Remembered until the event has passed. */
    static boolean toggle(Context c, Item it) {
        boolean now = !it.fun;
        SharedPreferences ov = overrides(c);
        SharedPreferences.Editor ed = ov.edit().putBoolean(it.key, now);
        // forget corrections of events that have passed
        Set<String> live = new HashSet<>();
        for (Item x : items(c)) live.add(x.key);
        for (String k : ov.getAll().keySet()) if (!live.contains(k) && !k.equals(it.key)) ed.remove(k);
        ed.apply();
        CountdownWidget.refreshAll(c);
        return now;
    }

    /** The first fun event from today on, or null. */
    static Item next(Context c) {
        for (Item it : items(c)) if (it.fun) return it;
        return null;
    }
}
