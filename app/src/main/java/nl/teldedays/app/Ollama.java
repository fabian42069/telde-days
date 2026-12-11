package nl.teldedays.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Asks an Ollama model which calendar events are something to look forward to, and for a nicer title. */
final class Ollama {

    /** Bump when the instruction changes, so all events are judged again. */
    static final int PROMPT_VERSION = 5;

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    // Loading a model the first time can take a while, so the read timeout is long.
    private static final OkHttpClient HTTP = Nextcloud.HTTP.newBuilder()
        .readTimeout(5, TimeUnit.MINUTES)
        .followRedirects(true)
        .build();

    static final class Verdict {
        final boolean fun; final String emoji, title;
        Verdict(boolean fun, String emoji, String title) { this.fun = fun; this.emoji = emoji; this.title = title; }
    }

    /** "ollama.example.com" → "https://ollama.example.com". */
    static String normalizeUrl(String s) {
        s = s.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (s.isEmpty()) return s;
        if (!s.matches("(?i)^https?://.*")) s = "https://" + s;
        return s;
    }

    static List<String> models(String url) throws Exception {
        Request rq = new Request.Builder().url(url + "/api/tags").header("User-Agent", Nextcloud.USER_AGENT).build();
        try (Response r = HTTP.newBuilder().readTimeout(15, TimeUnit.SECONDS).build().newCall(rq).execute()) {
            if (r.code() != 200) throw new IllegalStateException("Ollama answered " + r.code());
            JSONArray a = new JSONObject(r.body().string()).getJSONArray("models");
            List<String> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i).getString("name"));
            return out;
        }
    }

    private static final String SYSTEM =
        "You look at someone's calendar and decide which events they will be happy about and can look forward to. "
        + "You also rewrite every title so it reads nicely in a countdown widget (\"12 days until <title>\").\n\n"
        + "For every numbered event give:\n\n"
        + "1. fun — true only for something enjoyable to look forward to: holidays, trips, concerts, festivals, "
        + "parties (\"feest\", \"borrel\", \"パーティー\"; a party at someone's work such as a New Year party "
        + "is fun too), birthdays (also their own), dinners out, meeting friends or "
        + "family, days off, hobbies, games, cinema, theatre, sports events, dates, yearly anniversaries.\n"
        + "   false for:\n"
        + "   - tasks and errands: shopping, buying or picking up things or presents, groceries (\"halen\", \"kopen\", \"boodschappen\")\n"
        + "   - having to work, meetings, calls, deadlines, exams\n"
        + "   - anything medical or cosmetic: doctor, dentist, dental hygienist (\"tandarts\", \"mondhygiënist\"), "
        + "hospital, physiotherapy, beauty clinics, hairdresser\n"
        + "   - chores, repairs, bills, taxes, paperwork\n"
        + "   - travelling back home: the flights back to the city where the trip started\n"
        + "   - events marked \"(repeats every month)\" or \"(repeats every week)\"\n"
        + "   If you don't know what an event is, choose false.\n"
        + "   Flights: in \"AAA->BBB\" the plane leaves from AAA and lands in BBB. The first flight of a trip and its "
        + "connecting flights are fun; the flights back home are not.\n\n"
        + "2. emoji — one emoji that fits the event.\n\n"
        + "3. title — a short, natural title in {LANG} (at most 5 words) that says what it is. Leave out booking codes, "
        + "flight numbers and airport codes, and write the destination city out in full (for example \"{EXAMPLE}\"). "
        + "Use the city names, not the airport codes. Keep people's names. Always write the title in "
        + "{LANG}, even when the event is written in another language.\n\n"
        + "Answer for every number.";

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK);

    /** Verdicts by index into {@code events}. {@code lang} is "en", "nl" or "ja". */
    static Map<Integer, Verdict> classify(String url, String model, String likes, String dislikes, String lang,
                                          List<Ics.Event> events, java.util.function.IntConsumer onProgress) throws Exception {
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < events.size(); i++) {
            Ics.Event e = events.get(i);
            list.append(i + 1).append(". ").append(e.title.isEmpty() ? "(no title)" : e.title)
                .append(" — ").append(e.date.format(WHEN));
            if (e.time != null) list.append(' ').append(e.time.format(TIME)); else list.append(" (all day)");
            if (!e.location.isEmpty()) list.append(", at ").append(oneLine(e.location, 60));
            if (!e.note.isEmpty()) list.append(' ').append(e.note);
            if (!e.description.isEmpty()) list.append(" — notes: ").append(oneLine(e.description, 120));
            list.append('\n');
        }
        String language = lang.equals("nl") ? "Dutch" : lang.equals("ja") ? "Japanese" : "English";
        String example = lang.equals("nl") ? "Vlucht naar Parijs" : lang.equals("ja") ? "パリへのフライト" : "Flight to Paris";
        String system = SYSTEM.replace("{LANG}", language).replace("{EXAMPLE}", example);
        // The person's own taste goes first: a small model follows what it reads first more closely.
        if (!likes.trim().isEmpty() || !dislikes.trim().isEmpty()) {
            StringBuilder own = new StringBuilder(
                "MOST IMPORTANT: this person's own taste comes first and overrules every general rule below.\n");
            if (!likes.trim().isEmpty()) own.append("They look forward to: ").append(likes.trim()).append('\n');
            if (!dislikes.trim().isEmpty()) own.append("They do NOT look forward to: ").append(dislikes.trim()).append('\n');
            own.append("Match by meaning, not only by exact words (e.g. \"reizen\" means travel, so flights and trips "
                + "to a destination count; \"tandarts\" means dentist).\n\n");
            system = own + system;
        }

        JSONObject item = new JSONObject()
            .put("type", "object")
            .put("properties", new JSONObject()
                .put("n", new JSONObject().put("type", "integer"))
                .put("fun", new JSONObject().put("type", "boolean"))
                .put("emoji", new JSONObject().put("type", "string"))
                .put("title", new JSONObject().put("type", "string")))
            .put("required", new JSONArray().put("n").put("fun").put("emoji").put("title"));
        JSONObject schema = new JSONObject()
            .put("type", "object")
            .put("properties", new JSONObject().put("events",
                new JSONObject().put("type", "array").put("items", item)))
            .put("required", new JSONArray().put("events"));

        JSONObject req = new JSONObject()
            .put("model", model)
            .put("stream", true) // streamed, so the progress bar can follow along event by event
            .put("think", false) // thinking models (qwen3) answer faster and just as well without it
            .put("format", schema)
            .put("options", new JSONObject().put("temperature", 0).put("num_ctx", 8192))
            .put("messages", new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", system))
                .put(new JSONObject().put("role", "user").put("content", "Calendar events:\n" + list)));

        String content;
        try {
            content = chat(url, req, onProgress);
        } catch (IllegalStateException e) {
            // Older models/servers may refuse the "think" option: try once more without it.
            if (!String.valueOf(e.getMessage()).contains("think")) throw e;
            req.remove("think");
            content = chat(url, req, onProgress);
        }

        Map<Integer, Verdict> out = new HashMap<>();
        JSONArray a = new JSONObject(content).getJSONArray("events");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            int n = o.optInt("n", 0) - 1;
            if (n < 0 || n >= events.size()) continue;
            String emoji = o.optString("emoji", "").trim();
            if (emoji.length() > 12) emoji = "";
            String title = oneLine(o.optString("title", ""), 60);
            out.put(n, new Verdict(o.optBoolean("fun", false), emoji, title));
        }
        return out;
    }

    /** Sends the chat request and reads the streamed answer; reports how many events are answered so far. */
    private static String chat(String url, JSONObject req, java.util.function.IntConsumer onProgress) throws Exception {
        Request rq = new Request.Builder().url(url + "/api/chat").header("User-Agent", Nextcloud.USER_AGENT)
            .post(RequestBody.create(req.toString(), JSON)).build();
        try (Response r = HTTP.newCall(rq).execute()) {
            if (r.code() != 200) {
                String body = r.body() != null ? r.body().string() : "";
                throw new IllegalStateException("Ollama answered " + r.code() + ": " + oneLine(body, 120));
            }
            StringBuilder content = new StringBuilder();
            int reported = 0;
            java.io.BufferedReader in = new java.io.BufferedReader(
                new java.io.InputStreamReader(r.body().byteStream(), java.nio.charset.StandardCharsets.UTF_8));
            for (String line; (line = in.readLine()) != null; ) {
                if (line.trim().isEmpty()) continue;
                JSONObject part = new JSONObject(line);
                if (part.has("error")) throw new IllegalStateException("Ollama: " + part.optString("error"));
                JSONObject msg = part.optJSONObject("message");
                if (msg != null) content.append(msg.optString("content", ""));
                // every finished event in the answer ends with its "title"
                int n = count(content.toString(), "\"title\"");
                if (n != reported && onProgress != null) { reported = n; onProgress.accept(n); }
                if (part.optBoolean("done")) break;
            }
            return content.toString();
        }
    }

    private static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + 1)) n++;
        return n;
    }

    private static String oneLine(String s, int max) {
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }
}
