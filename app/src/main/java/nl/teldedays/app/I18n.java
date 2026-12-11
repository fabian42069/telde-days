package nl.teldedays.app;

import android.content.Context;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** All text of the app in English, Dutch and Japanese. The language is chosen in the app's menu. */
final class I18n {

    static final String[] LANGS = {"en", "nl", "ja"};
    static final String[] LANG_NAMES = {"English", "Nederlands", "日本語"};

    private static final Map<String, String[]> T = new HashMap<>();
    private static void t(String key, String en, String nl, String ja) { T.put(key, new String[]{en, nl, ja}); }

    static {
        // main screen
        t("get_started", "Connect your Nextcloud calendar and Ollama below to get started.",
            "Koppel hieronder je Nextcloud-agenda en Ollama om te beginnen.",
            "下でNextcloudカレンダーとOllamaを接続して始めましょう。");
        t("not_updated", "Not updated yet.", "Nog niet bijgewerkt.", "まだ更新されていません。");
        t("updated_ago", "Updated %s.", "Bijgewerkt: %s.", "更新：%s");
        t("last_failed", "Last try failed: %s", "Laatste poging mislukt: %s", "前回の更新に失敗しました：%s");
        t("update_now", "Update now", "Nu bijwerken", "今すぐ更新");
        t("add_widget", "Add widget to home screen", "Widget op startscherm zetten", "ホーム画面にウィジェットを追加");
        t("coming_up", "Coming up", "Binnenkort", "これからの予定");
        t("legend", "Green = something to look forward to. Tap an event to change it.",
            "Groen = iets om naar uit te kijken. Tik op een afspraak om dat te wijzigen.",
            "緑 = 楽しみな予定。予定をタップすると変更できます。");
        t("nothing_yet", "Nothing yet.", "Nog niks.", "まだありません。");
        t("marked_fun", "Marked as something to look forward to", "Gemarkeerd als iets leuks", "楽しみな予定にしました");
        t("marked_not_fun", "Marked as not fun", "Gemarkeerd als niet leuk", "楽しみな予定から外しました");
        t("nc_section", "Nextcloud calendar", "Nextcloud-agenda", "Nextcloudカレンダー");
        t("server_address", "Server address", "Serveradres", "サーバーアドレス");
        t("login", "Log in with Nextcloud", "Inloggen met Nextcloud", "Nextcloudでログイン");
        t("waiting_login", "Waiting for login in the browser…", "Wachten op inloggen in de browser…", "ブラウザでのログインを待っています…");
        t("connected_as", "Connected as %1$s on %2$s", "Verbonden als %1$s op %2$s", "%2$s に %1$s として接続中");
        t("calendars", "Calendars to look in", "Agenda's om in te kijken", "使うカレンダー");
        t("logout", "Log out", "Uitloggen", "ログアウト");
        t("ollama_section", "Ollama (AI)", "Ollama (AI)", "Ollama（AI）");
        t("ollama_address", "Ollama address", "Ollama-adres", "Ollamaのアドレス");
        t("load_models", "Load models", "Modellen laden", "モデルを読み込む");
        t("model", "Model", "Model", "モデル");
        t("taste_section", "Your taste", "Jouw smaak", "あなたの好み");
        t("taste_help", "Tell the AI what you do and don't look forward to.",
            "Vertel de AI waar je wel en niet naar uitkijkt.",
            "楽しみなこと・楽しみじゃないことをAIに教えてください。");
        t("likes", "Looking forward to", "Leuk", "楽しみ");
        t("dislikes", "Not looking forward to", "Niet leuk", "楽しみじゃない");
        t("likes_hint", "e.g. concerts, trips, friends", "bijv. concerten, reizen, vrienden", "例：コンサート、旅行、友達");
        t("dislikes_hint", "e.g. dentist, shopping", "bijv. tandarts, boodschappen", "例：歯医者、買い物");
        t("step_calendar", "Reading your calendar…", "Agenda ophalen…", "カレンダーを読み込み中…");
        t("step_ai", "The AI is looking at event %1$d of %2$d…", "AI bekijkt afspraak %1$d van %2$d…", "AIが予定を確認中（%1$d/%2$d）…");
        t("look_ahead", "Look ahead (days)", "Vooruitkijken (dagen)", "先読み（日数）");
        t("save_update", "Save and update", "Opslaan en bijwerken", "保存して更新");
        t("help", "The widget updates by itself every few hours and every night at midnight. Ollama must be reachable from your phone.",
            "De widget werkt zichzelf om de paar uur bij, en elke nacht om middernacht. Ollama moet bereikbaar zijn vanaf je telefoon.",
            "ウィジェットは数時間ごとと毎晩0時に自動で更新されます。Ollamaにスマホからアクセスできる必要があります。");
        t("language", "Language", "Taal", "言語");
        t("fill_server", "Fill in your Nextcloud address first.", "Vul eerst je Nextcloud-adres in.", "先にNextcloudのアドレスを入力してください。");
        t("login_failed", "Login failed: %s", "Inloggen mislukt: %s", "ログインに失敗しました：%s");
        t("connected_nc", "Connected to Nextcloud", "Verbonden met Nextcloud", "Nextcloudに接続しました");
        t("loading_cals", "Loading calendars…", "Agenda's laden…", "カレンダーを読み込み中…");
        t("cals_failed", "Couldn't load calendars: %s", "Agenda's laden mislukt: %s", "カレンダーを読み込めません：%s");
        t("no_cals", "No calendars found.", "Geen agenda's gevonden.", "カレンダーが見つかりません。");
        t("fill_ollama", "Fill in the Ollama address first.", "Vul eerst het Ollama-adres in.", "先にOllamaのアドレスを入力してください。");
        t("no_models", "Ollama has no models installed.", "Ollama heeft geen modellen.", "Ollamaにモデルがありません。");
        t("found_models", "Found %d models", "%d modellen gevonden", "%d個のモデルが見つかりました");
        t("ollama_failed", "Couldn't reach Ollama: %s", "Ollama niet bereikbaar: %s", "Ollamaに接続できません：%s");
        t("tick_one", "Tick at least one calendar.", "Vink minstens één agenda aan.", "カレンダーを1つ以上選んでください。");
        t("updating", "Updating… the AI can take a minute.", "Bezig met bijwerken… de AI kan even nodig hebben.", "更新中…AIには少し時間がかかります。");
        t("updated", "Updated", "Bijgewerkt", "更新しました");
        t("pin_fallback", "Long-press your home screen, choose Widgets and find Telde Days.",
            "Houd je startscherm ingedrukt, kies Widgets en zoek Telde Days.",
            "ホーム画面を長押しして「ウィジェット」からTelde Daysを選んでください。");
        // widget
        t("w_connect", "Tap to connect your calendar", "Tik om je agenda te koppelen", "タップしてカレンダーを接続");
        t("w_failed", "Couldn't update: %s", "Bijwerken mislukt: %s", "更新できません：%s");
        t("w_updating", "Updating…", "Bezig met bijwerken…", "更新中…");
        t("w_nothing", "Nothing fun planned yet… time to plan something!",
            "Nog niks leuks gepland… tijd om iets te plannen!", "楽しみな予定はまだありません…何か計画しよう！");
        t("in", "in", "over", "あと");
        t("today", "Today!", "Vandaag!", "今日！");
        t("day", "day", "dag", "日");
        t("days", "days", "dagen", "日");
        t("until", "until %s", "tot %s", "まで %s");
        t("no_title", "(no title)", "(geen titel)", "（タイトルなし）");
        // errors from the updater
        t("err_not_connected", "Not connected to Nextcloud yet.", "Nog niet verbonden met Nextcloud.", "まだNextcloudに接続していません。");
        t("err_choose_ollama", "Choose an Ollama server and model first.", "Kies eerst een Ollama-server en model.", "先にOllamaサーバーとモデルを選んでください。");
    }

    static String lang(Context c) {
        String l = Updater.settings(c).getString("lang", "en");
        return l.equals("nl") || l.equals("ja") ? l : "en";
    }

    static String s(Context c, String key, Object... args) {
        String l = lang(c);
        String[] v = T.get(key);
        if (v == null) return key;
        String text = v[l.equals("nl") ? 1 : l.equals("ja") ? 2 : 0];
        return args.length == 0 ? text : String.format(locale(c), text, args);
    }

    static Locale locale(Context c) {
        switch (lang(c)) {
            case "nl": return new Locale("nl", "NL");
            case "ja": return Locale.JAPAN;
            default: return Locale.UK;
        }
    }

    /** The language name the AI should write titles in. */
    static String aiLanguage(Context c) {
        switch (lang(c)) {
            case "nl": return "Dutch";
            case "ja": return "Japanese";
            default: return "English";
        }
    }

    /** Short date, with the year only when it is not this year. */
    static String date(Context c, LocalDate d) {
        boolean thisYear = d.getYear() == LocalDate.now().getYear();
        String p;
        switch (lang(c)) {
            case "ja": p = thisYear ? "M月d日(E)" : "yyyy年M月d日(E)"; break;
            case "nl": p = thisYear ? "EEE d MMM" : "EEE d MMM yyyy"; break;
            default: p = thisYear ? "EEE d MMM" : "EEE d MMM yyyy";
        }
        return d.format(DateTimeFormatter.ofPattern(p, locale(c)));
    }
}
