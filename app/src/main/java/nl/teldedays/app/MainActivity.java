package nl.teldedays.app;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Settings screen: connect Nextcloud and Ollama, pick calendars, and see what the widget will show. */
public class MainActivity extends Activity {

    private static final int TEXT = 0xFFCAD3F5, SUBTEXT = 0xFFA5ADCB, MAUVE = 0xFFC6A0F6, RED = 0xFFED8796,
        BASE = 0xFF24273A, SURFACE = 0xFF5B6078, GREEN = 0xFFA6DA95;

    /** The screen that is open now, so a background update can refresh it. */
    private static WeakReference<MainActivity> current = new WeakReference<>(null);
    private static volatile boolean updating = false;

    private LinearLayout root, calList, upcoming;
    private TextView pvPre, pvBig, pvUnit, pvUntil, pvTitle, pvWhen, status, ncInfo;
    private android.widget.ProgressBar progress;
    private EditText serverField, ollamaField, likesField, dislikesField, daysField;
    private Button loginBtn;
    private LinearLayout loginBox, loggedInBox;
    private Spinner modelSpinner;
    private final List<String> models = new ArrayList<>();
    private volatile int loginAttempt = 0;
    private SharedPreferences settings;

    private String s(String key, Object... args) { return I18n.s(this, key, args); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        current = new WeakReference<>(this);
        settings = Updater.settings(this);
        Updater.schedule(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(40));
        // Take the first focus ourselves so the screen doesn't jump to a text field.
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        scroll.addView(root);
        setContentView(scroll);
        // Android 15+ draws behind the status and navigation bar: keep the content clear of them.
        if (android.os.Build.VERSION.SDK_INT >= 30) scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                | android.view.WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        // Header with the language button
        LinearLayout head = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo_framed);
        head.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = text("Telde Days", 24, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(dp(12), 0, 0, 0);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        String lang = I18n.lang(this);
        TextView langBtn = text("🌐 " + (lang.equals("ja") ? "日本語" : lang.toUpperCase(Locale.ROOT)) + " ▾", 15, TEXT);
        langBtn.setBackgroundResource(R.drawable.card_bg);
        langBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        langBtn.setContentDescription(s("language"));
        langBtn.setOnClickListener(this::showLanguages);
        head.addView(langBtn);
        root.addView(head);

        // Preview, the same as the widget
        LinearLayout card = card();
        // [emoji]  title / date  ....  number / "days"  (same layout as the widget)
        LinearLayout pv = row();
        pvUntil = text("", 26, TEXT); // holds the emoji
        pvUntil.setGravity(Gravity.CENTER);
        pvUntil.setBackgroundResource(R.drawable.emoji_bg);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(dp(52), dp(52));
        ep.setMarginEnd(dp(14));
        pv.addView(pvUntil, ep);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        pvTitle = text("", 18, TEXT);
        pvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pvWhen = text("", 13, SUBTEXT);
        words.addView(pvTitle);
        words.addView(pvWhen);
        pv.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout count = new LinearLayout(this);
        count.setOrientation(LinearLayout.VERTICAL);
        count.setGravity(Gravity.CENTER_HORIZONTAL);
        pvPre = text("", 13, SUBTEXT);
        count.addView(pvPre);
        pvBig = text("", 40, MAUVE);
        pvBig.setTypeface(Typeface.DEFAULT_BOLD);
        pvUnit = text("", 13, SUBTEXT);
        count.addView(pvBig);
        count.addView(pvUnit);
        count.setPadding(dp(14), 0, 0, 0);
        pv.addView(count);
        card.addView(pv);
        status = text("", 13, SUBTEXT);
        status.setPadding(0, dp(10), 0, 0);
        card.addView(status);
        // Progress bar while an update runs: it fills up as the calendar is read and the AI judges each event.
        progress = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(false);
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(MAUVE));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(SURFACE));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        pp.topMargin = dp(8);
        card.addView(progress, pp);
        Button now = button(s("update_now"));
        now.setOnClickListener(v -> saveAndUpdate());
        card.addView(now);
        Button addWidget = button(s("add_widget"));
        addWidget.setOnClickListener(v -> pinWidget());
        card.addView(addWidget);

        boolean connected = new SecureStore(this).load() != null;
        boolean ollamaSet = !settings.getString("ollamaUrl", "").isEmpty() && !settings.getString("model", "").isEmpty();

        // Coming up
        LinearLayout up = fold("upcomingOpen", s("coming_up"), false);
        up.addView(text(s("legend"), 13, SUBTEXT));
        upcoming = new LinearLayout(this);
        upcoming.setOrientation(LinearLayout.VERTICAL);
        upcoming.setPadding(0, dp(6), 0, 0);
        up.addView(upcoming);

        // Your taste: two boxes side by side
        LinearLayout taste = fold("tasteOpen", s("taste_section"), false);
        taste.addView(text(s("taste_help"), 13, SUBTEXT));
        LinearLayout boxes = row();
        boxes.setGravity(Gravity.TOP);
        likesField = tasteBox(boxes, R.drawable.ic_smile, GREEN, s("likes"), s("likes_hint"), settings.getString("likes", ""), true);
        dislikesField = tasteBox(boxes, R.drawable.ic_sad, RED, s("dislikes"), s("dislikes_hint"), settings.getString("dislikes", ""), false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(10);
        taste.addView(boxes, bp);
        Button saveTaste = button(s("save_update"));
        saveTaste.setOnClickListener(v -> saveAndUpdate());
        taste.addView(saveTaste);

        // Nextcloud
        LinearLayout nc = fold("ncOpen", s("nc_section"), !connected);
        loginBox = new LinearLayout(this);
        loginBox.setOrientation(LinearLayout.VERTICAL);
        serverField = field("cloud.example.com", InputType.TYPE_TEXT_VARIATION_URI);
        loginBox.addView(label(s("server_address")));
        loginBox.addView(serverField);
        loginBtn = button(s("login"));
        loginBtn.setOnClickListener(v -> startLogin());
        loginBox.addView(loginBtn);
        nc.addView(loginBox);

        loggedInBox = new LinearLayout(this);
        loggedInBox.setOrientation(LinearLayout.VERTICAL);
        ncInfo = text("", 14, TEXT);
        loggedInBox.addView(ncInfo);
        loggedInBox.addView(label(s("calendars")));
        calList = new LinearLayout(this);
        calList.setOrientation(LinearLayout.VERTICAL);
        loggedInBox.addView(calList);
        Button logoutBtn = button(s("logout"));
        logoutBtn.setOnClickListener(v -> logout());
        loggedInBox.addView(logoutBtn);
        nc.addView(loggedInBox);

        // Ollama
        LinearLayout ol = fold("ollamaOpen", s("ollama_section"), !ollamaSet);
        ol.addView(label(s("ollama_address")));
        ollamaField = field("ollama.example.com", InputType.TYPE_TEXT_VARIATION_URI);
        ollamaField.setText(settings.getString("ollamaUrl", ""));
        ol.addView(ollamaField);
        Button loadModels = button(s("load_models"));
        loadModels.setOnClickListener(v -> loadModels(true));
        ol.addView(loadModels);
        ol.addView(label(s("model")));
        modelSpinner = new Spinner(this);
        ol.addView(modelSpinner);
        ol.addView(label(s("look_ahead")));
        daysField = field("180", InputType.TYPE_CLASS_NUMBER);
        daysField.setInputType(InputType.TYPE_CLASS_NUMBER);
        daysField.setText(String.valueOf(settings.getInt("days", 180)));
        ol.addView(daysField);
        Button save = button(s("save_update"));
        save.setOnClickListener(v -> saveAndUpdate());
        ol.addView(save);

        TextView help = text(s("help"), 13, SUBTEXT);
        help.setPadding(0, dp(24), 0, 0);
        root.addView(help);

        showAccount();
        if (!settings.getString("ollamaUrl", "").isEmpty()) loadModels(false);
        refreshPreview();
    }

    @Override
    protected void onResume() {
        super.onResume();
        current = new WeakReference<>(this);
        refreshPreview();
    }

    @Override
    protected void onDestroy() {
        loginAttempt++; // stops a running login poll
        super.onDestroy();
    }

    // ---------- menu ----------

    private void showLanguages(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        String now = I18n.lang(this);
        for (int i = 0; i < I18n.LANGS.length; i++) {
            pm.getMenu().add(0, i, i, (I18n.LANGS[i].equals(now) ? "✓  " : "     ") + I18n.LANG_NAMES[i]);
        }
        pm.setOnMenuItemClickListener(item -> {
            String lang = I18n.LANGS[item.getItemId()];
            if (!lang.equals(I18n.lang(this))) {
                settings.edit().putString("lang", lang).apply();
                CountdownWidget.refreshAll(this);
                recreate();
                // The AI writes the titles again in the new language.
                if (new SecureStore(this).load() != null) startUpdate(getApplicationContext());
            }
            return true;
        });
        pm.show();
    }

    /** A heading that folds its content open and closed; the choice is remembered under {@code key}. */
    private LinearLayout fold(String key, String title, boolean openByDefault) {
        TextView h = section(title);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body);
        Runnable show = () -> {
            boolean open = settings.getBoolean(key, openByDefault);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            h.setText((open ? "▾  " : "▸  ") + title);
        };
        show.run();
        h.setOnClickListener(v -> {
            settings.edit().putBoolean(key, !settings.getBoolean(key, openByDefault)).apply();
            show.run();
        });
        return body;
    }

    /** One of the two "your taste" boxes: a face, a label and a text field. */
    private EditText tasteBox(LinearLayout parent, int icon, int color, String label, String hint, String value, boolean left) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundResource(R.drawable.card_bg);
        col.setPadding(dp(12), dp(10), dp(12), dp(6));
        LinearLayout top = row();
        ImageView face = new ImageView(this);
        face.setImageResource(icon);
        face.setImageTintList(ColorStateList.valueOf(color));
        top.addView(face, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView l = text(label, 14, color);
        l.setTypeface(Typeface.DEFAULT_BOLD);
        l.setPadding(dp(8), 0, 0, 0);
        top.addView(l);
        col.addView(top);
        EditText e = field(hint, InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setMinLines(4);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setTextSize(14);
        e.setBackgroundTintList(ColorStateList.valueOf(0x00000000));
        e.setText(value);
        col.addView(e);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (left) lp.setMarginEnd(dp(6)); else lp.setMarginStart(dp(6));
        parent.addView(col, lp);
        return e;
    }

    // ---------- preview ----------

    private void refreshPreview() {
        CountdownWidget.Text t = CountdownWidget.describe(this);
        boolean connected = new SecureStore(this).load() != null;
        if (!connected) t.title = s("get_started");
        ((View) pvBig.getParent()).setVisibility(t.empty ? View.GONE : View.VISIBLE);
        pvUntil.setVisibility(t.empty ? View.GONE : View.VISIBLE);
        pvBig.setText(t.empty ? "" : t.big);
        pvPre.setText(t.pre);
        pvPre.setVisibility(t.empty || t.pre.isEmpty() ? View.GONE : View.VISIBLE);
        pvBig.setTextSize(t.today ? 22 : 40);
        pvUnit.setText(t.empty ? "" : t.unit);
        pvUnit.setVisibility(t.empty || t.unit.isEmpty() ? View.GONE : View.VISIBLE);
        pvUntil.setText(t.empty ? "" : t.emoji);
        pvTitle.setText(t.title);
        pvWhen.setText(t.empty ? "" : t.when);

        SharedPreferences d = Updater.data(this);
        String err = d.getString("error", null);
        long updated = d.getLong("updated", 0);
        String st = updated == 0 ? s("not_updated")
            : s("updated_ago", android.text.format.DateUtils.formatDateTime(this, updated,
                android.text.format.DateUtils.FORMAT_SHOW_TIME | android.text.format.DateUtils.FORMAT_SHOW_DATE));
        if (!connected) err = null;
        if (err != null) st += "\n" + s("last_failed", err);
        boolean busy = updating || Updater.running;
        if (busy) { st = progressText(); err = null; }
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) { progress.setProgress(Updater.progress); watchProgress(); }
        status.setText(st);
        status.setTextColor(err != null ? RED : SUBTEXT);

        upcoming.removeAllViews();
        int n = 0;
        for (Updater.Item it : Updater.items(this)) {
            if (n++ >= 30) break;
            LinearLayout r = row();
            r.setGravity(Gravity.TOP);
            r.setPadding(0, dp(5), 0, dp(5));
            // fun: a green smile; not fun: a grey face with a straight mouth
            ImageView face = new ImageView(this);
            face.setImageResource(it.fun ? R.drawable.ic_smile : R.drawable.ic_neutral);
            face.setImageTintList(ColorStateList.valueOf(it.fun ? GREEN : SURFACE));
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(dp(22), dp(22));
            fp.setMarginEnd(dp(12));
            fp.topMargin = dp(1);
            r.addView(face, fp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(text(it.title + (it.fun && !it.emoji.isEmpty() ? "  " + it.emoji : ""), 15, it.fun ? GREEN : SUBTEXT));
            String sub = I18n.date(this, it.date) + (it.time.isEmpty() ? "" : " · " + it.time);
            if (!it.original.isEmpty() && !it.original.equals(it.title)) sub += "  ·  " + it.original;
            TextView subView = text(sub, 12, 0xFF6E738D);
            subView.setMaxLines(1);
            subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(subView);
            r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            r.setOnClickListener(v -> {
                boolean fun = Updater.toggle(this, it);
                toast(s(fun ? "marked_fun" : "marked_not_fun"));
                refreshPreview();
            });
            upcoming.addView(r);
        }
        if (n == 0) upcoming.addView(text(s("nothing_yet"), 14, SUBTEXT));
    }

    private String progressText() {
        if (Updater.aiTotal > 0) return s("step_ai", Math.min(Updater.aiDone + 1, Updater.aiTotal), Updater.aiTotal);
        return s("step_calendar");
    }

    private boolean watching = false;

    /** While an update runs, move the progress bar along a few times a second. */
    private void watchProgress() {
        if (watching) return;
        watching = true;
        status.postDelayed(new Runnable() {
            @Override public void run() {
                if (isDestroyed()) return;
                if (updating || Updater.running) {
                    progress.setProgress(Updater.progress);
                    status.setText(progressText());
                    status.postDelayed(this, 200);
                } else {
                    watching = false;
                    refreshPreview();
                }
            }
        }, 200);
    }

    private void pinWidget() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (m.isRequestPinAppWidgetSupported()) {
            m.requestPinAppWidget(new ComponentName(this, CountdownWidget.class), null, null);
        } else {
            toast(s("pin_fallback"));
        }
    }

    // ---------- Nextcloud ----------

    private void showAccount() {
        SecureStore.Account a = new SecureStore(this).load();
        loginBox.setVisibility(a == null ? View.VISIBLE : View.GONE);
        loggedInBox.setVisibility(a == null ? View.GONE : View.VISIBLE);
        if (a != null) {
            ncInfo.setText(s("connected_as", a.loginName, a.server.replaceFirst("^https?://", "")));
            loadCalendars(a);
        }
    }

    private void startLogin() {
        String server = serverField.getText().toString();
        if (server.trim().isEmpty()) { toast(s("fill_server")); return; }
        String srv = Nextcloud.normalizeServer(server);
        int attempt = ++loginAttempt;
        loginBtn.setEnabled(false);
        loginBtn.setText(s("waiting_login"));
        new Thread(() -> {
            try {
                JSONObject start = Nextcloud.startLogin(srv);
                String loginUrl = start.getString("login");
                JSONObject poll = start.getJSONObject("poll");
                runOnUiThread(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(loginUrl))));
                long until = System.currentTimeMillis() + 20 * 60 * 1000L;
                while (attempt == loginAttempt && System.currentTimeMillis() < until) {
                    Thread.sleep(2000);
                    JSONObject res = Nextcloud.poll(poll.getString("endpoint"), poll.getString("token"));
                    if (res == null) continue;
                    String sv = Nextcloud.normalizeServer(res.getString("server"));
                    String login = res.getString("loginName"), pass = res.getString("appPassword");
                    String uid = Nextcloud.userId(sv, login, pass);
                    new SecureStore(this).save(new SecureStore.Account(sv, uid, login, pass));
                    runOnUiThread(() -> {
                        resetLoginButton();
                        toast(s("connected_nc"));
                        // bring the app back in front of the browser
                        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                        showAccount();
                    });
                    return;
                }
                runOnUiThread(this::resetLoginButton);
            } catch (Exception e) {
                runOnUiThread(() -> { resetLoginButton(); toast(s("login_failed", e.getMessage())); });
            }
        }).start();
    }

    private void resetLoginButton() {
        loginBtn.setEnabled(true);
        loginBtn.setText(s("login"));
    }

    private void logout() {
        SecureStore store = new SecureStore(this);
        SecureStore.Account a = store.load();
        store.clear();
        Updater.data(this).edit().clear().apply();
        settings.edit().remove("calendars").apply();
        if (a != null) new Thread(() -> Nextcloud.revoke(a)).start();
        CountdownWidget.refreshAll(this);
        showAccount();
        refreshPreview();
    }

    private void loadCalendars(SecureStore.Account a) {
        calList.removeAllViews();
        calList.addView(text(s("loading_cals"), 14, SUBTEXT));
        new Thread(() -> {
            try {
                List<Nextcloud.Calendar> cals = Nextcloud.calendars(a);
                runOnUiThread(() -> showCalendars(cals));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    calList.removeAllViews();
                    calList.addView(text(s("cals_failed", e.getMessage()), 14, RED));
                });
            }
        }).start();
    }

    private void showCalendars(List<Nextcloud.Calendar> cals) {
        calList.removeAllViews();
        List<String> chosen = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(settings.getString("calendars", "[]"));
            for (int i = 0; i < a.length(); i++) chosen.add(a.getString(i));
        } catch (Exception ignored) { }
        for (Nextcloud.Calendar c : cals) {
            CheckBox cb = new CheckBox(this);
            cb.setText(c.name);
            cb.setTextColor(TEXT);
            cb.setTag(c.href);
            cb.setChecked(chosen.isEmpty() || chosen.contains(c.href));
            try {
                if (c.color != null && c.color.startsWith("#")) {
                    String col = c.color.length() > 7 ? c.color.substring(0, 7) : c.color;
                    cb.setButtonTintList(ColorStateList.valueOf(Color.parseColor(col)));
                }
            } catch (Exception ignored) { }
            calList.addView(cb);
        }
        if (cals.isEmpty()) calList.addView(text(s("no_cals"), 14, SUBTEXT));
    }

    // ---------- Ollama ----------

    private void loadModels(boolean showErrors) {
        String url = Ollama.normalizeUrl(ollamaField.getText().toString());
        if (url.isEmpty()) { if (showErrors) toast(s("fill_ollama")); return; }
        new Thread(() -> {
            try {
                List<String> list = Ollama.models(url);
                runOnUiThread(() -> {
                    models.clear();
                    models.addAll(list);
                    ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, models);
                    modelSpinner.setAdapter(ad);
                    int i = models.indexOf(settings.getString("model", ""));
                    if (i < 0) i = recommended(models); // nothing chosen yet: suggest the best one
                    if (i >= 0) modelSpinner.setSelection(i);
                    if (showErrors) toast(list.isEmpty() ? s("no_models") : s("found_models", list.size()));
                });
            } catch (Exception e) {
                if (showErrors) runOnUiThread(() -> toast(s("ollama_failed", e.getMessage())));
            }
        }).start();
    }

    /** A recent general chat model that follows instructions well and knows Dutch and Japanese. */
    private static int recommended(List<String> models) {
        String[] prefer = {"qwen3:", "qwen2.5:", "gemma3:", "llama3.1:", "mistral"};
        for (String p : prefer) {
            for (int i = 0; i < models.size(); i++) if (models.get(i).toLowerCase(Locale.ROOT).startsWith(p)) return i;
        }
        return -1;
    }

    // ---------- save ----------

    private void saveAndUpdate() {
        SharedPreferences.Editor ed = settings.edit();
        ed.putString("ollamaUrl", Ollama.normalizeUrl(ollamaField.getText().toString()));
        Object m = modelSpinner.getSelectedItem();
        if (m != null) ed.putString("model", m.toString());
        ed.putString("likes", likesField.getText().toString().trim());
        ed.putString("dislikes", dislikesField.getText().toString().trim());
        int days = 180;
        try { days = Math.max(7, Math.min(730, Integer.parseInt(daysField.getText().toString().trim()))); } catch (Exception ignored) { }
        ed.putInt("days", days);
        if (calList.getChildCount() > 0 && calList.getChildAt(0) instanceof CheckBox) {
            JSONArray sel = new JSONArray();
            boolean all = true;
            for (int i = 0; i < calList.getChildCount(); i++) {
                CheckBox cb = (CheckBox) calList.getChildAt(i);
                if (cb.isChecked()) sel.put(cb.getTag().toString()); else all = false;
            }
            if (sel.length() == 0) { toast(s("tick_one")); return; }
            ed.putString("calendars", all ? "[]" : sel.toString()); // [] = all, also new ones
        }
        ed.apply();
        ollamaField.setText(settings.getString("ollamaUrl", ""));
        daysField.setText(String.valueOf(days));
        startUpdate(getApplicationContext());
    }

    /** Runs an update in the background and refreshes whichever screen is open when it is done. */
    private static void startUpdate(Context app) {
        if (updating) return;
        updating = true;
        MainActivity a0 = current.get();
        if (a0 != null) a0.refreshPreview();
        new Thread(() -> {
            String err = Updater.run(app);
            updating = false;
            MainActivity a = current.get();
            if (a != null && !a.isDestroyed()) a.runOnUiThread(() -> {
                a.refreshPreview();
                a.toast(err == null ? a.s("updated") : err);
            });
        }).start();
    }

    // ---------- small view helpers ----------

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView text(String str, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(str);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (I18n.lang(this).equals("ja")) t.setTextLocale(Locale.JAPAN); // Japanese shapes of the characters
        return t;
    }

    private TextView label(String str) {
        TextView t = text(str, 13, SUBTEXT);
        t.setPadding(0, dp(12), 0, dp(2));
        return t;
    }

    private TextView section(String str) {
        TextView t = text(str, 18, MAUVE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(28), 0, dp(6));
        root.addView(t);
        return t;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(18), dp(16), dp(18), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        root.addView(c, lp);
        return c;
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF6E738D);
        e.setTextColor(TEXT);
        e.setInputType(InputType.TYPE_CLASS_TEXT | type);
        e.setSingleLine((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        e.setBackgroundTintList(ColorStateList.valueOf(SURFACE));
        return e;
    }

    private Button button(String str) {
        Button b = new Button(this);
        b.setText(str);
        b.setAllCaps(false);
        b.setTextColor(BASE);
        b.setBackgroundTintList(ColorStateList.valueOf(MAUVE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private void toast(String str) {
        Toast.makeText(this, str, Toast.LENGTH_LONG).show();
    }
}
