package nl.teldedays.app;

import android.util.Xml;

import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Credentials;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Nextcloud: Login Flow v2 (log in through the browser) and reading calendars over CalDAV. */
final class Nextcloud {

    static final String USER_AGENT = "Telde Days (Android)";
    private static final MediaType XML = MediaType.get("application/xml; charset=utf-8");
    private static final MediaType FORM = MediaType.get("application/x-www-form-urlencoded");
    private static final String DAV = "DAV:", CALDAV = "urn:ietf:params:xml:ns:caldav", APPLE = "http://apple.com/ns/ical/";

    static final OkHttpClient HTTP = new OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .build();

    static final class Calendar {
        final String href, name, color;
        Calendar(String href, String name, String color) { this.href = href; this.name = name; this.color = color; }
    }

    static String normalizeServer(String s) {
        s = s.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.matches("(?i)^https?://.*")) s = "https://" + s;
        return s;
    }

    static String enc(String segment) throws Exception {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20");
    }

    private static String call(Request.Builder rb, int... ok) throws Exception {
        try (Response r = HTTP.newCall(rb.header("User-Agent", USER_AGENT).build()).execute()) {
            String body = r.body() != null ? r.body().string() : "";
            for (int c : ok) if (r.code() == c) return body;
            throw new IllegalStateException("Nextcloud answered " + r.code());
        }
    }

    /** Step 1 of Login Flow v2: returns {login, poll:{token, endpoint}}. */
    static JSONObject startLogin(String server) throws Exception {
        return new JSONObject(call(new Request.Builder().url(server + "/index.php/login/v2")
            .post(RequestBody.create("", FORM)), 200));
    }

    /** Step 2: poll once. null as long as the user has not logged in yet. */
    static JSONObject poll(String endpoint, String token) throws Exception {
        Request rq = new Request.Builder().url(endpoint).header("User-Agent", USER_AGENT)
            .post(RequestBody.create("token=" + enc(token), FORM)).build();
        try (Response r = HTTP.newCall(rq).execute()) {
            if (r.code() == 200) return new JSONObject(r.body().string());
            if (r.code() == 404) return null;
            throw new IllegalStateException("poll: " + r.code());
        }
    }

    /** The real user id (the DAV folder name); logging in can also be done with an e-mail address. */
    static String userId(String server, String login, String pass) {
        try {
            String body = call(new Request.Builder().url(server + "/ocs/v2.php/cloud/user?format=json")
                .header("OCS-APIRequest", "true").header("Accept", "application/json")
                .header("Authorization", Credentials.basic(login, pass)), 200);
            return new JSONObject(body).getJSONObject("ocs").getJSONObject("data").getString("id");
        } catch (Exception e) {
            return login;
        }
    }

    /** Revokes the app password at Nextcloud so it stops working everywhere. */
    static void revoke(SecureStore.Account a) {
        try {
            call(new Request.Builder().url(a.server + "/ocs/v2.php/core/apppassword").delete()
                .header("OCS-APIRequest", "true").header("Authorization", auth(a)), 200);
        } catch (Exception ignored) { }
    }

    private static String auth(SecureStore.Account a) {
        return Credentials.basic(a.loginName, a.appPassword);
    }

    /** All calendars of the user that can hold events. */
    static List<Calendar> calendars(SecureStore.Account a) throws Exception {
        String url = a.server + "/remote.php/dav/calendars/" + enc(a.userId) + "/";
        String body = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\" xmlns:c=\"" + CALDAV + "\" xmlns:x=\"" + APPLE + "\">"
            + "<d:prop><d:displayname/><d:resourcetype/><c:supported-calendar-component-set/><x:calendar-color/></d:prop></d:propfind>";
        String xml = call(new Request.Builder().url(url).header("Authorization", auth(a)).header("Depth", "1")
            .method("PROPFIND", RequestBody.create(body, XML)), 207);

        List<Calendar> out = new ArrayList<>();
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        p.setInput(new StringReader(xml));
        String href = null, name = null, color = null, inside = null;
        boolean isCal = false, events = false, hasCompSet = false;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG) {
                String ns = p.getNamespace(), tag = p.getName();
                if (DAV.equals(ns) && tag.equals("response")) {
                    href = name = color = null; isCal = events = hasCompSet = false;
                } else if (DAV.equals(ns) && (tag.equals("href") || tag.equals("displayname"))) {
                    inside = tag;
                } else if (APPLE.equals(ns) && tag.equals("calendar-color")) {
                    inside = "color";
                } else if (CALDAV.equals(ns) && tag.equals("calendar")) {
                    isCal = true;
                } else if (CALDAV.equals(ns) && tag.equals("supported-calendar-component-set")) {
                    hasCompSet = true;
                } else if (CALDAV.equals(ns) && tag.equals("comp") && "VEVENT".equals(p.getAttributeValue(null, "name"))) {
                    events = true;
                }
            } else if (ev == XmlPullParser.TEXT && inside != null) {
                String t = p.getText().trim();
                if (inside.equals("href") && href == null) href = t;
                else if (inside.equals("displayname")) name = t;
                else if (inside.equals("color")) color = t;
            } else if (ev == XmlPullParser.END_TAG) {
                inside = null;
                if (DAV.equals(p.getNamespace()) && p.getName().equals("response")
                        && isCal && href != null && (events || !hasCompSet)) {
                    out.add(new Calendar(href, name == null || name.isEmpty() ? href : name, color));
                }
            }
        }
        return out;
    }

    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    /** Events (with repeating events expanded by the server) between two dates. */
    static List<Ics.Event> events(SecureStore.Account a, String calendarHref, LocalDate from, LocalDate to) throws Exception {
        return report(a, calendarHref, from, to, true);
    }

    /** The events as stored, not expanded: repeating events come back once, with their RRULE and first date. */
    static List<Ics.Event> masters(SecureStore.Account a, String calendarHref, LocalDate from, LocalDate to) throws Exception {
        return report(a, calendarHref, from, to, false);
    }

    private static List<Ics.Event> report(SecureStore.Account a, String calendarHref, LocalDate from, LocalDate to,
                                          boolean expand) throws Exception {
        String start = from.atStartOfDay(ZoneOffset.UTC).minusDays(1).format(UTC);
        String end = to.atStartOfDay(ZoneOffset.UTC).plusDays(1).format(UTC);
        String body = "<?xml version=\"1.0\"?><c:calendar-query xmlns:d=\"DAV:\" xmlns:c=\"" + CALDAV + "\">"
            + "<d:prop><c:calendar-data>"
            + (expand ? "<c:expand start=\"" + start + "\" end=\"" + end + "\"/>" : "")
            + "</c:calendar-data></d:prop>"
            + "<c:filter><c:comp-filter name=\"VCALENDAR\"><c:comp-filter name=\"VEVENT\">"
            + "<c:time-range start=\"" + start + "\" end=\"" + end + "\"/>"
            + "</c:comp-filter></c:comp-filter></c:filter></c:calendar-query>";
        String url = URI.create(a.server + "/").resolve(calendarHref).toString();
        String xml = call(new Request.Builder().url(url).header("Authorization", auth(a)).header("Depth", "1")
            .method("REPORT", RequestBody.create(body, XML)), 207);

        List<Ics.Event> out = new ArrayList<>();
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        p.setInput(new StringReader(xml));
        StringBuilder data = null;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG && CALDAV.equals(p.getNamespace()) && p.getName().equals("calendar-data")) {
                data = new StringBuilder();
            } else if ((ev == XmlPullParser.TEXT || ev == XmlPullParser.CDSECT) && data != null) {
                data.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG && data != null && p.getName().equals("calendar-data")) {
                out.addAll(Ics.parse(data.toString()));
                data = null;
            }
        }
        return out;
    }
}
