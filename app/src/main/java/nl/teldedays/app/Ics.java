package nl.teldedays.app;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Minimal iCalendar reader: just the parts of a VEVENT this app needs. */
final class Ics {

    static final class Event {
        String uid = "", title = "", location = "", description = "";
        LocalDate date;              // local start date
        LocalDateTime time;          // local start time, null for all-day events
        boolean cancelled;
        String freq;                 // RRULE FREQ of a repeating (unexpanded) event, e.g. MONTHLY
        String note = "";            // extra hint for the AI, e.g. "(repeats every month)"
        boolean forceNotFun;         // set by the app: never counts as fun

        /** The same event can be in the calendar twice (e.g. imported twice): treat those as one. */
        String key() { return title.trim().toLowerCase() + "|" + (time != null ? time : date); }
    }

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyyMMdd");

    static List<Event> parse(String ics) {
        List<Event> out = new ArrayList<>();
        // Unfold lines: a line starting with a space or tab continues the previous one.
        String unfolded = ics.replace("\r\n", "\n").replaceAll("\n[ \t]", "");
        Event cur = null;
        int depth = 0; // depth inside the VEVENT (to skip VALARM etc.)
        for (String line : unfolded.split("\n")) {
            if (line.equals("BEGIN:VEVENT")) { cur = new Event(); depth = 0; continue; }
            if (cur == null) continue;
            if (line.startsWith("BEGIN:")) { depth++; continue; }
            if (line.startsWith("END:")) {
                if (depth > 0) { depth--; continue; }
                if (line.equals("END:VEVENT")) {
                    if (cur.date != null && !cur.cancelled) out.add(cur);
                    cur = null;
                }
                continue;
            }
            if (depth > 0) continue;
            int colon = colonIndex(line);
            if (colon < 0) continue;
            String head = line.substring(0, colon), value = line.substring(colon + 1);
            String[] params = head.split(";");
            String name = params[0].toUpperCase();
            switch (name) {
                case "UID": cur.uid = value; break;
                case "SUMMARY": cur.title = unescape(value); break;
                case "LOCATION": cur.location = unescape(value); break;
                case "DESCRIPTION": cur.description = unescape(value); break;
                case "STATUS": cur.cancelled = value.equalsIgnoreCase("CANCELLED"); break;
                case "DTSTART": readStart(cur, params, value); break;
                case "RRULE":
                    for (String part : value.split(";")) {
                        if (part.toUpperCase().startsWith("FREQ=")) cur.freq = part.substring(5).toUpperCase();
                    }
                    break;
                default: break;
            }
        }
        return out;
    }

    /** First ':' that is not inside a quoted parameter value. */
    private static int colonIndex(String line) {
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') q = !q;
            else if (c == ':' && !q) return i;
        }
        return -1;
    }

    private static void readStart(Event e, String[] params, String value) {
        String tzid = null;
        boolean dateOnly = false;
        for (int i = 1; i < params.length; i++) {
            String p = params[i];
            if (p.toUpperCase().startsWith("TZID=")) tzid = p.substring(5).replace("\"", "");
            if (p.equalsIgnoreCase("VALUE=DATE")) dateOnly = true;
        }
        try {
            value = value.trim();
            if (dateOnly || value.length() == 8) {
                e.date = LocalDate.parse(value.substring(0, 8), D);
                e.time = null;
                return;
            }
            ZoneId local = ZoneId.systemDefault();
            LocalDateTime ldt = LocalDateTime.parse(value.substring(0, 15), DT);
            ZonedDateTime zdt;
            if (value.endsWith("Z")) zdt = ldt.atZone(ZoneOffset.UTC);
            else if (tzid != null) {
                ZoneId z;
                try { z = ZoneId.of(tzid); } catch (Exception ex) { z = local; }
                zdt = ldt.atZone(z);
            } else zdt = ldt.atZone(local);
            LocalDateTime here = zdt.withZoneSameInstant(local).toLocalDateTime();
            e.time = here;
            e.date = here.toLocalDate();
        } catch (Exception ignored) { }
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' || n == 'N' ? '\n' : n);
            } else b.append(c);
        }
        return b.toString().trim();
    }
}
