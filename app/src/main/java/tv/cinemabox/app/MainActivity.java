package tv.cinemabox.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String PREFS = "cinemabox_local";
    private static final String KEY_FAVOURITES = "favourites";
    private static final String KEY_LAST_ID = "last_id";
    private static final String KEY_LAST_TITLE = "last_title";
    private static final int BG = Color.rgb(10, 14, 22);
    private static final int PANEL = Color.rgb(23, 31, 44);
    private static final int GOLD = Color.rgb(232, 185, 95);

    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Film> films = new ArrayList<>();
    private String currentMode = "popular";
    private LinearLayout results;
    private EditText search;
    private TextView status;
    private ProgressBar progress;
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        buildScreen();
        loadFilms("", "popular");
    }

    private void buildScreen() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.setPadding(dp(42), dp(24), dp(42), dp(20));

        TextView brand = new TextView(this);
        brand.setText("CINEMABOX  TV");
        brand.setTextColor(GOLD);
        brand.setTextSize(30);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        page.addView(brand);

        TextView tagline = new TextView(this);
        tagline.setText("Бесплатное кино из открытых архивов");
        tagline.setTextColor(Color.LTGRAY);
        tagline.setTextSize(15);
        LinearLayout.LayoutParams tagLp = wrap();
        tagLp.bottomMargin = dp(14);
        page.addView(tagline, tagLp);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(17);
        search.setHint("Название фильма");
        search.setHintTextColor(Color.GRAY);
        search.setTextColor(Color.WHITE);
        search.setPadding(dp(14), 0, dp(14), 0);
        search.setBackground(round(PANEL, 10));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        controls.addView(search, new LinearLayout.LayoutParams(0, dp(52), 1f));

        Button find = button("НАЙТИ");
        LinearLayout.LayoutParams findLp = new LinearLayout.LayoutParams(dp(135), dp(52));
        findLp.leftMargin = dp(10);
        controls.addView(find, findLp);
        find.setOnClickListener(v -> loadFilms(search.getText().toString().trim(), currentMode));
        search.setOnEditorActionListener((v, action, event) -> {
            loadFilms(search.getText().toString().trim(), currentMode);
            return true;
        });
        LinearLayout.LayoutParams controlsLp = wrap();
        controlsLp.bottomMargin = dp(10);
        page.addView(controls, controlsLp);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        addTab(tabs, "Популярное", "popular");
        addTab(tabs, "Немое кино", "silent");
        addTab(tabs, "Документальное", "documentary");
        addTab(tabs, "Избранное", "favourites");
        addTab(tabs, "Продолжить", "continue");
        LinearLayout.LayoutParams tabsLp = wrap();
        tabsLp.bottomMargin = dp(8);
        page.addView(tabs, tabsLp);

        status = new TextView(this);
        status.setTextColor(GOLD);
        status.setTextSize(14);
        status.setText("Загружаем каталог…");
        page.addView(status, wrap());

        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        page.addView(progress, new LinearLayout.LayoutParams(dp(34), dp(34)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(page);
        search.setNextFocusDownId(find.getId());
        find.requestFocus();
    }

    private void addTab(LinearLayout row, String title, String mode) {
        Button b = button(title);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        lp.rightMargin = dp(8);
        row.addView(b, lp);
        b.setOnClickListener(v -> {
            currentMode = mode;
            loadFilms(search.getText().toString().trim(), mode);
        });
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setFocusable(true);
        b.setBackground(round(PANEL, 9));
        b.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(round(focused ? Color.rgb(60, 78, 105) : PANEL, 9));
        });
        return b;
    }

    private void loadFilms(String term, String mode) {
        if ("favourites".equals(mode)) {
            showLocalList(true);
            return;
        }
        if ("continue".equals(mode)) {
            showContinue();
            return;
        }
        progress.setVisibility(View.VISIBLE);
        status.setText("Ищем фильмы в открытом архиве…");
        results.removeAllViews();
        io.execute(() -> {
            try {
                String query = "mediatype:movies";
                if ("popular".equals(mode)) query += " AND collection:prelinger";
                if ("silent".equals(mode)) query += " AND (subject:silent OR title:silent)";
                if ("documentary".equals(mode)) query += " AND (subject:documentary OR collection:prelinger)";
                if (term != null && !term.isEmpty()) {
                    String safe = term.replace("\\", " ").replace("\"", " ").replace(":", " ").trim();
                    query += " AND (title:\"" + safe + "\" OR description:\"" + safe + "\")";
                }
                String url = "https://archive.org/advancedsearch.php?q=" +
                        URLEncoder.encode(query, "UTF-8") +
                        "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=description&fl[]=licenseurl" +
                        "&rows=60&page=1&output=json&sort[]=downloads%20desc";
                JSONObject json = getJson(url);
                JSONArray docs = json.getJSONObject("response").getJSONArray("docs");
                List<Film> found = new ArrayList<>();
                for (int i = 0; i < docs.length(); i++) {
                    JSONObject d = docs.getJSONObject(i);
                    String license = d.optString("licenseurl", "");
                    if (!isAllowedLicense(license)) continue;
                    String id = d.optString("identifier", "");
                    if (id.isEmpty()) continue;
                    found.add(new Film(id, d.optString("title", "Без названия"),
                            d.optString("year", ""), d.optString("description", ""),
                            license));
                }
                main.post(() -> {
                    progress.setVisibility(View.GONE);
                    films.clear();
                    films.addAll(found);
                    renderFilms(found);
                    status.setText(found.size() + " фильмов с распознанной открытой лицензией");
                });
            } catch (Exception e) {
                main.post(() -> {
                    progress.setVisibility(View.GONE);
                    status.setText("Не удалось подключиться к архиву. Проверьте интернет и повторите поиск.");
                    Toast.makeText(this, "Ошибка загрузки каталога", Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private boolean isAllowedLicense(String license) {
        String l = license == null ? "" : license.toLowerCase();
        return l.contains("creativecommons.org/publicdomain/mark/1.0") ||
               l.contains("creativecommons.org/publicdomain/zero/1.0") ||
               l.contains("creativecommons.org/licenses/zero/1.0") ||
               l.contains("creativecommons.org/licenses/by/4.0") ||
               l.contains("creativecommons.org/licenses/by-sa/4.0") ||
               l.contains("creativecommons.org/licenses/by/3.0") ||
               l.contains("creativecommons.org/licenses/by-sa/3.0");
    }

    private void renderFilms(List<Film> list) {
        results.removeAllViews();
        if (list.isEmpty()) {
            TextView empty = label("Подходящих фильмов не найдено. Попробуйте другое название.", 18, Color.LTGRAY);
            results.addView(empty, wrap());
            return;
        }
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        for (Film f : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(9), dp(9), dp(9), dp(9));
            card.setBackground(round(PANEL, 12));
            card.setFocusable(true);
            card.setClickable(true);
            card.setOnFocusChangeListener((v, focused) ->
                    v.setBackground(round(focused ? Color.rgb(54, 70, 94) : PANEL, 12)));

            ImageView poster = new ImageView(this);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            poster.setBackground(round(Color.rgb(35, 47, 63), 8));
            card.addView(poster, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(148)));
            loadPoster(f.id, poster);

            TextView title = label(f.title, 15, Color.WHITE);
            title.setMaxLines(2);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams titleLp = wrap();
            titleLp.topMargin = dp(8);
            card.addView(title, titleLp);

            TextView year = label(f.year.isEmpty() ? "Открытая лицензия" : f.year + " · открытая лицензия", 11, GOLD);
            card.addView(year, wrap());
            card.setOnClickListener(v -> showFilm(f));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = dp(182);
            gp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            gp.setMargins(dp(6), dp(6), dp(6), dp(6));
            grid.addView(card, gp);
        }
        results.addView(grid, wrap());
    }

    private void loadPoster(String id, ImageView target) {
        io.execute(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://archive.org/services/img/" + Uri.encode(id)).openConnection();
                c.setConnectTimeout(7000);
                c.setReadTimeout(7000);
                c.setInstanceFollowRedirects(true);
                try (InputStream in = c.getInputStream()) {
                    Bitmap bitmap = BitmapFactory.decodeStream(in);
                    if (bitmap != null) main.post(() -> target.setImageBitmap(bitmap));
                }
            } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        });
    }

    private void showFilm(Film film) {
        String description = film.description.length() > 600
                ? film.description.substring(0, 600) + "…" : film.description;
        new AlertDialog.Builder(this)
                .setTitle(film.title + (film.year.isEmpty() ? "" : " (" + film.year + ")"))
                .setMessage(description + "\n\nЛицензия: " + film.licenseUrl +
                        "\nИсточник: Internet Archive")
                .setPositiveButton("НАЙТИ ФАЙЛ ДЛЯ ПРОСМОТРА", (d, w) -> findVideo(film))
                .setNeutralButton(isFavourite(film.id) ? "УБРАТЬ ИЗ ИЗБРАННОГО" : "В ИЗБРАННОЕ",
                        (d, w) -> toggleFavourite(film))
                .setNegativeButton("ОТКРЫТЬ В АРХИВЕ", (d, w) ->
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://archive.org/details/" + Uri.encode(film.id)))))
                .show();
    }

    private void findVideo(Film film) {
        status.setText("Проверяем доступные видеофайлы…");
        progress.setVisibility(View.VISIBLE);
        io.execute(() -> {
            try {
                JSONObject metadata = getJson("https://archive.org/metadata/" + Uri.encode(film.id));
                JSONObject meta = metadata.optJSONObject("metadata");
                String license = meta == null ? "" : meta.optString("licenseurl", "");
                if (!isAllowedLicense(license)) throw new Exception("Лицензия не подтверждена");
                JSONArray files = metadata.optJSONArray("files");
                String selected = null;
                long bestScore = -1;
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject file = files.optJSONObject(i);
                        if (file == null) continue;
                        String name = file.optString("name", "");
                        String format = file.optString("format", "");
                        String lower = name.toLowerCase();
                        boolean video = lower.endsWith(".mp4") || lower.endsWith(".m4v") ||
                                lower.endsWith(".webm") || lower.endsWith(".m3u8") || lower.endsWith(".mpd");
                        if (!video || lower.contains("sample") || lower.contains("thumb") ||
                                lower.contains("preview")) continue;
                        String source = file.optString("source", "");
                        if (!source.isEmpty() && !"derivative".equalsIgnoreCase(source) &&
                                !"original".equalsIgnoreCase(source)) continue;
                        long size = 0;
                        try { size = Long.parseLong(file.optString("size", "0")); } catch (Exception ignored) {}
                        long score = size;
                        if (format.toLowerCase().contains("mpeg4")) score += 1000000000000L;
                        if (lower.endsWith(".mp4")) score += 2000000000000L;
                        if (score > bestScore) { bestScore = score; selected = name; }
                    }
                }
                if (selected == null) throw new Exception("Совместимый видеофайл не найден");
                String streamUrl = "https://archive.org/download/" + Uri.encode(film.id) +
                        "/" + encodePathSegment(selected);
                String finalUrl = streamUrl;
                main.post(() -> {
                    progress.setVisibility(View.GONE);
                    prefs.edit().putString(KEY_LAST_ID, film.id).putString(KEY_LAST_TITLE, film.title).apply();
                    Intent intent = new Intent(this, PlayerActivity.class);
                    intent.putExtra("title", film.title);
                    intent.putExtra("url", finalUrl);
                    intent.putExtra("film_id", film.id);
                    startActivity(intent);
                });
            } catch (Exception e) {
                main.post(() -> {
                    progress.setVisibility(View.GONE);
                    status.setText("Этот фильм пока нельзя запустить из приложения.");
                    new AlertDialog.Builder(this).setTitle("Источник недоступен")
                            .setMessage("Не найден совместимый видеофайл с подтверждённой открытой лицензией. Можно открыть страницу фильма в Internet Archive.")
                            .setPositiveButton("ОТКРЫТЬ АРХИВ", (d, w) ->
                                    startActivity(new Intent(Intent.ACTION_VIEW,
                                            Uri.parse("https://archive.org/details/" + Uri.encode(film.id)))))
                            .setNegativeButton("ЗАКРЫТЬ", null).show();
                });
            }
        });
    }

    private String encodePathSegment(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
    }

    private JSONObject getJson(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(12000);
        c.setReadTimeout(18000);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "CinemaBoxTV/1.0 (Android TV)");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) out.append(line);
            }
            return new JSONObject(out.toString());
        } finally { c.disconnect(); }
    }

    private void toggleFavourite(Film film) {
        Set<String> ids = new HashSet<>(prefs.getStringSet(KEY_FAVOURITES, new HashSet<>()));
        if (!ids.add(film.id)) ids.remove(film.id);
        prefs.edit().putStringSet(KEY_FAVOURITES, ids).apply();
        Toast.makeText(this, ids.contains(film.id) ? "Добавлено в избранное" : "Удалено из избранного",
                Toast.LENGTH_SHORT).show();
    }

    private boolean isFavourite(String id) {
        return prefs.getStringSet(KEY_FAVOURITES, new HashSet<>()).contains(id);
    }

    private void showLocalList(boolean favourites) {
        Set<String> ids = new HashSet<>(prefs.getStringSet(KEY_FAVOURITES, new HashSet<>()));
        progress.setVisibility(View.VISIBLE);
        results.removeAllViews();
        status.setText("Загружаем избранное…");
        io.execute(() -> {
            List<Film> local = new ArrayList<>();
            int count = 0;
            for (String id : ids) {
                if (count++ >= 40) break;
                try {
                    JSONObject data = getJson("https://archive.org/metadata/" + Uri.encode(id));
                    JSONObject meta = data.optJSONObject("metadata");
                    if (meta == null) continue;
                    String license = meta.optString("licenseurl", "");
                    if (!isAllowedLicense(license)) continue;
                    local.add(new Film(id, meta.optString("title", "Без названия"),
                            meta.optString("year", ""), meta.optString("description", ""), license));
                } catch (Exception ignored) { }
            }
            main.post(() -> {
                progress.setVisibility(View.GONE);
                films.clear();
                films.addAll(local);
                if (local.isEmpty()) {
                    results.removeAllViews();
                    results.addView(label("Избранное пока пустое. Открой фильм и нажми «В избранное».", 18, Color.LTGRAY));
                } else renderFilms(local);
                status.setText("Избранное: " + local.size());
            });
        });
    }

    private void showContinue() {
        String last = prefs.getString(KEY_LAST_ID, "");
        String title = prefs.getString(KEY_LAST_TITLE, "Последний фильм");
        progress.setVisibility(View.GONE);
        results.removeAllViews();
        if (last.isEmpty()) {
            results.addView(label("Вы ещё не запускали фильмы.", 18, Color.LTGRAY));
            status.setText("Продолжить просмотр");
            return;
        }
        results.addView(label(title, 20, Color.WHITE));
        results.addView(label("Позиция просмотра сохранена на этом телевизоре.", 14, Color.LTGRAY));
        Button resume = button("ПРОДОЛЖИТЬ ПРОСМОТР");
        resume.setOnClickListener(v -> findVideo(new Film(last, title, "", "", "")));
        LinearLayout.LayoutParams resumeLp = new LinearLayout.LayoutParams(dp(280), dp(56));
        resumeLp.topMargin = dp(16);
        results.addView(resume, resumeLp);
        status.setText("Продолжить просмотр");
    }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(dp(5), dp(5), dp(5), dp(5));
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), Color.rgb(39, 50, 67));
        return d;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
