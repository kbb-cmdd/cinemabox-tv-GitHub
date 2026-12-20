package tv.cinemabox.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.SafeBrowsingResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://rezka-ua.co/";
    private static final int BG = Color.rgb(7, 11, 19);
    private static final int PANEL = Color.rgb(19, 27, 40);
    private static final int GOLD = Color.rgb(239, 190, 99);
    private static final int WHITE = Color.rgb(244, 246, 250);
    private static final int MUTED = Color.rgb(169, 180, 196);

    private FrameLayout root, loading;
    private LinearLayout home, menu;
    private WebView web;
    private TextView error;
    private View videoView;
    private WebChromeClient.CustomViewCallback videoCallback;
    private int oldUi;
    private boolean opened, loaded;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        WebView.setWebContentsDebuggingEnabled(false);
        build();
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        configureWeb();
        root.addView(web, match());
        web.setVisibility(View.GONE);

        buildHome();
        root.addView(home, match());

        loading = new FrameLayout(this);
        loading.setBackgroundColor(0xCC070B13);
        LinearLayout wait = new LinearLayout(this);
        wait.setOrientation(LinearLayout.VERTICAL);
        wait.setGravity(Gravity.CENTER);
        wait.setPadding(dp(32), dp(28), dp(32), dp(28));
        wait.setBackground(shape(PANEL, 16, 0));
        ProgressBar spinner = new ProgressBar(this);
        wait.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView waitText = text("Открываем каталог…", 18, WHITE, true);
        LinearLayout.LayoutParams wt = wrap();
        wt.topMargin = dp(16);
        wait.addView(waitText, wt);
        loading.addView(wait, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(loading, match());
        loading.setVisibility(View.GONE);

        error = text("", 15, WHITE, false);
        error.setPadding(dp(20), dp(12), dp(20), dp(12));
        error.setBackground(shape(Color.rgb(105, 39, 39), 10, 1));
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        ep.setMargins(dp(28), 0, dp(28), dp(24));
        root.addView(error, ep);
        error.setVisibility(View.GONE);

        buildMenu();
        setContentView(root);
    }

    private void buildHome() {
        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setPadding(dp(58), dp(34), dp(58), dp(28));
        home.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(13, 22, 36), BG, Color.rgb(23, 24, 34)}));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("CB", 20, BG, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(GOLD, 13, 0));
        top.addView(logo, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(dp(15), 0, 0, 0);
        brand.addView(text("CINEMABOX", 20, WHITE, true));
        brand.addView(text("TV EDITION", 11, GOLD, true));
        top.addView(brand);
        TextView right = text("КИНОТЕАТР ДЛЯ ANDROID TV", 12, MUTED, true);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        top.addView(right, new LinearLayout.LayoutParams(0, dp(48), 1));
        home.addView(top);

        View gap = new View(this);
        home.addView(gap, new LinearLayout.LayoutParams(1, dp(62)));
        home.addView(text("КИНО И СЕРИАЛЫ НА БОЛЬШОМ ЭКРАНЕ", 13, GOLD, true));

        TextView heading = text("Что будем смотреть?", 38, WHITE, true);
        LinearLayout.LayoutParams hp = wrap();
        hp.topMargin = dp(12);
        home.addView(heading, hp);

        TextView desc = text("Открой каталог, выбери фильм или сериал и управляй просмотром\\nстрелками и кнопкой OK на пульте телевизора.",
                18, MUTED, false);
        LinearLayout.LayoutParams descParams = wrap();
        descParams.topMargin = dp(12);
        home.addView(desc, descParams);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.setPadding(0, dp(28), 0, 0);
        info.addView(infoCard("01", "КАТАЛОГ", "Поиск фильмов и сериалов"));
        info.addView(infoCard("02", "ПУЛЬТ", "Стрелки и кнопка OK"));
        info.addView(infoCard("03", "ПРОСМОТР", "Полноэкранное видео"));
        home.addView(info);

        View flex = new View(this);
        home.addView(flex, new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button go = actionButton("▶   ОТКРЫТЬ КАТАЛОГ", true);
        go.setOnClickListener(v -> openCatalog());
        buttons.addView(go, new LinearLayout.LayoutParams(dp(300), dp(62)));
        Button resume = actionButton("ПРОДОЛЖИТЬ", false);
        resume.setOnClickListener(v -> showCatalog());
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(dp(220), dp(62));
        rp.leftMargin = dp(14);
        buttons.addView(resume, rp);
        Button refresh = actionButton("ОБНОВИТЬ", false);
        refresh.setOnClickListener(v -> { if (opened) { showCatalog(); web.reload(); } else openCatalog(); });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(dp(180), dp(62));
        fp.leftMargin = dp(14);
        buttons.addView(refresh, fp);
        home.addView(buttons);
        View btm = new View(this);
        home.addView(btm, new LinearLayout.LayoutParams(1, dp(24)));
        home.addView(text("▲ ▼ ◀ ▶  Навигация     OK  Выбрать     BACK  Назад     MENU  Управление",
                13, MUTED, false));
    }

    private View infoCard(String no, String title, String note) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(shape(Color.rgb(18, 29, 44), 12, 1));
        card.addView(text(no, 12, GOLD, true));
        TextView t = text(title, 15, WHITE, true);
        LinearLayout.LayoutParams tp = wrap(); tp.topMargin = dp(5); card.addView(t, tp);
        TextView n = text(note, 12, MUTED, false);
        LinearLayout.LayoutParams np = wrap(); np.topMargin = dp(3); card.addView(n, np);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(250), dp(92));
        p.rightMargin = dp(14);
        card.setLayoutParams(p);
        return card;
    }

    private void buildMenu() {
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(22), dp(24), dp(22), dp(22));
        menu.setBackground(shape(Color.rgb(16, 24, 37), 18, 2));
        menu.addView(text("МЕНЮ CINEMABOX", 17, GOLD, true));
        addMenuButton("Продолжить просмотр", () -> closeMenu());
        addMenuButton("Главный экран", () -> { closeMenu(); showHome(); });
        addMenuButton("Назад по каталогу", () -> {
            closeMenu();
            if (web.canGoBack()) web.goBack(); else showHome();
        });
        addMenuButton("Обновить каталог", () -> { closeMenu(); web.reload(); });
        TextView hint = text("MENU — закрыть меню", 12, MUTED, false);
        LinearLayout.LayoutParams p = wrap(); p.topMargin = dp(12); menu.addView(hint, p);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(dp(360), -1, Gravity.RIGHT);
        mp.setMargins(0, dp(24), dp(24), dp(24));
        root.addView(menu, mp);
        menu.setVisibility(View.GONE);
    }

    private void addMenuButton(String title, Runnable click) {
        Button b = actionButton(title, false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        b.setPadding(dp(18), 0, dp(12), 0);
        b.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(58));
        p.topMargin = dp(10);
        menu.addView(b, p);
    }

    private void configureWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setLoadsImagesAutomatically(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDatabaseEnabled(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                if ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme)) return false;
                showError("Переход по этой ссылке заблокирован.");
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                loading.setVisibility(View.VISIBLE);
                error.setVisibility(View.GONE);
            }
            @Override public void onPageFinished(WebView v, String url) {
                loaded = true;
                loading.setVisibility(View.GONE);
                v.evaluateJavascript("(function(){if(document.getElementById('cb-tv-style'))return;" +
                        "var s=document.createElement('style');s.id='cb-tv-style';" +
                        "s.textContent=':focus,:focus-visible{outline:3px solid #efbe63!important;" +
                        "outline-offset:3px!important;}a,button,input,select,textarea,[tabindex]" +
                        "{scroll-margin:90px;}';document.head.appendChild(s);})();", null);
                v.requestFocus();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) {
                    loading.setVisibility(View.GONE);
                    showError("Каталог не загрузился. Проверь подключение и нажми MENU → Обновить.");
                }
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r,
                    android.webkit.WebResourceResponse response) {
                if (r.isForMainFrame()) {
                    loading.setVisibility(View.GONE);
                    showError("Сайт ответил ошибкой HTTP " + response.getStatusCode() +
                            ". Приложение не обходит ограничения сайта.");
                }
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel();
                loading.setVisibility(View.GONE);
                showError("Сертификат сайта не прошёл проверку. Подключение отменено.");
            }
            @Override public void onSafeBrowsingHit(WebView v, WebResourceRequest r, int type,
                    SafeBrowsingResponse callback) {
                if (Build.VERSION.SDK_INT >= 27) {
                    callback.backToSafety(true);
                    showError("Android заблокировал потенциально опасную страницу.");
                } else super.onSafeBrowsingHit(v, r, type, callback);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (videoView != null) { callback.onCustomViewHidden(); return; }
                videoView = view;
                videoCallback = callback;
                oldUi = getWindow().getDecorView().getSystemUiVisibility();
                root.addView(view, match());
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                view.requestFocus();
            }
            @Override public void onHideCustomView() { exitVideo(); }
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture,
                    android.os.Message result) {
                showError("Всплывающее окно заблокировано.");
                return false;
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin,
                    GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
        });
        web.setDownloadListener((url, agent, disposition, mime, size) ->
                Toast.makeText(this, "Загрузка файлов отключена.", Toast.LENGTH_LONG).show());
    }

    private void openCatalog() {
        opened = true;
        showCatalog();
        if (web.getUrl() == null) web.loadUrl(HOME_URL);
    }

    private void showCatalog() {
        home.setVisibility(View.GONE);
        menu.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        if (loaded) web.requestFocus();
    }

    private void showHome() {
        menu.setVisibility(View.GONE);
        loading.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
        web.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        home.requestFocus();
    }

    private void toggleMenu() {
        if (videoView != null) return;
        if (home.getVisibility() == View.VISIBLE) {
            if (opened) showCatalog(); else openCatalog();
        }
        boolean visible = menu.getVisibility() != View.VISIBLE;
        menu.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible && menu.getChildCount() > 1) menu.getChildAt(1).requestFocus();
        else web.requestFocus();
    }

    private void closeMenu() {
        menu.setVisibility(View.GONE);
        web.requestFocus();
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private void exitVideo() {
        if (videoView == null) return;
        root.removeView(videoView);
        videoView = null;
        getWindow().getDecorView().setSystemUiVisibility(oldUi);
        if (videoCallback != null) {
            WebChromeClient.CustomViewCallback cb = videoCallback;
            videoCallback = null;
            cb.onCustomViewHidden();
        }
        web.requestFocus();
    }

    private Button actionButton(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(primary ? Color.rgb(26, 25, 22) : WHITE);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        int normal = primary ? GOLD : PANEL;
        int focus = primary ? Color.rgb(255, 211, 130) : Color.rgb(43, 57, 78);
        b.setBackground(shape(normal, 12, 1));
        b.setOnFocusChangeListener((v, has) ->
                v.setBackground(shape(has ? focus : normal, 12, has ? 2 : 1)));
        return b;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke > 0) d.setStroke(dp(stroke), GOLD);
        return d;
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(-1, -1);
    }
    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(-2, -2);
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if (key == KeyEvent.KEYCODE_BACK) {
            if (videoView != null) exitVideo();
            else if (menu.getVisibility() == View.VISIBLE) closeMenu();
            else if (home.getVisibility() == View.VISIBLE) finish();
            else if (web.canGoBack()) web.goBack();
            else showHome();
            return true;
        }
        if (key == KeyEvent.KEYCODE_MENU || key == KeyEvent.KEYCODE_INFO) {
            toggleMenu();
            return true;
        }
        if (key == KeyEvent.KEYCODE_F5) {
            if (opened) web.reload(); else openCatalog();
            return true;
        }
        return super.onKeyDown(key, event);
    }

    @Override protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }
    @Override protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.loadUrl("about:blank");
            web.removeAllViews();
            web.destroy();
        }
        super.onDestroy();
    }
}