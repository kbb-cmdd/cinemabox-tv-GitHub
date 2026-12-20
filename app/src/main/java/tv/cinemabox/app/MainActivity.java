package tv.cinemabox.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://rezka-ua.co/";
    private static final int BACKGROUND = Color.rgb(10, 14, 22);
    private static final int PANEL = Color.rgb(22, 31, 45);
    private static final int GOLD = Color.rgb(232, 185, 95);

    private FrameLayout root;
    private LinearLayout page;
    private LinearLayout toolbar;
    private WebView webView;
    private EditText address;
    private TextView status;
    private ProgressBar progress;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private int savedSystemUi;
    private boolean mainFrameFailed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        WebView.setWebContentsDebuggingEnabled(false);
        buildBrowser();
        openAddress(HOME_URL);
    }

    private void buildBrowser() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACKGROUND);

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setBackgroundColor(PANEL);
        toolbar.setPadding(dp(12), dp(7), dp(12), dp(7));

        Button back = makeButton("НАЗАД");
        back.setOnClickListener(v -> goBack());
        toolbar.addView(back, buttonParams(88));

        Button forward = makeButton("ВПЕРЁД");
        forward.setOnClickListener(v -> {
            if (webView.canGoForward()) webView.goForward();
        });
        toolbar.addView(forward, buttonParams(96));

        Button reload = makeButton("ОБНОВИТЬ");
        reload.setOnClickListener(v -> webView.reload());
        toolbar.addView(reload, buttonParams(112));

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(15);
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setHint("Адрес сайта");
        address.setPadding(dp(14), 0, dp(14), 0);
        address.setSelectAllOnFocus(true);
        address.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        address.setBackground(round(PANEL));
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        addressParams.setMargins(dp(6), 0, dp(6), 0);
        toolbar.addView(address, addressParams);

        Button open = makeButton("ОТКРЫТЬ");
        open.setOnClickListener(v -> openAddress(address.getText().toString()));
        toolbar.addView(open, buttonParams(100));

        Button home = makeButton("ГЛАВНАЯ");
        home.setOnClickListener(v -> openAddress(HOME_URL));
        toolbar.addView(home, buttonParams(96));

        address.setOnEditorActionListener((v, action, event) -> {
            openAddress(address.getText().toString());
            return true;
        });

        page.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        page.addView(progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        configureWebView();
        page.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        status = new TextView(this);
        status.setText("Открываем " + HOME_URL);
        status.setTextColor(GOLD);
        status.setTextSize(12);
        status.setSingleLine(true);
        status.setPadding(dp(12), dp(4), dp(12), dp(4));
        status.setBackgroundColor(BACKGROUND);
        page.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        back.requestFocus();
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setDatabaseEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        // Keep third-party cookies disabled by default for privacy.
        cookies.setAcceptThirdPartyCookies(webView, false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if ("https".equals(scheme) || "http".equals(scheme)) {
                    return false;
                }
                status.setText("Переход заблокирован: неподдерживаемый тип ссылки");
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                mainFrameFailed = false;
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(5);
                status.setText("Загружаем страницу…");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                address.setText(url);
                progress.setProgress(100);
                progress.setVisibility(View.GONE);
                if (!mainFrameFailed) {
                    status.setText("Страница открыта. Используй пульт для выбора фильма и качества.");
                }
                webView.requestFocus();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    mainFrameFailed = true;
                    progress.setVisibility(View.GONE);
                    status.setText("Не удалось открыть страницу. Проверь соединение или нажми «ОБНОВИТЬ».");
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            android.webkit.WebResourceResponse response) {
                if (request.isForMainFrame()) {
                    mainFrameFailed = true;
                    progress.setVisibility(View.GONE);
                    status.setText("Сайт ответил ошибкой HTTP " + response.getStatusCode() +
                            ". Приложение не обходит блокировки сайта.");
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                mainFrameFailed = true;
                status.setText("Соединение сайта не прошло проверку сертификата — переход отменён.");
            }

            @Override
            public void onSafeBrowsingHit(WebView view, WebResourceRequest request,
                                          int threatType, SafeBrowsingResponse callback) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    callback.backToSafety(true);
                    status.setText("Android Safe Browsing заблокировал опасную страницу.");
                } else {
                    super.onSafeBrowsingHit(view, request, threatType, callback);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                if (newProgress >= 100) progress.setVisibility(View.GONE);
                else progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty()) {
                    status.setText(title);
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreenView = view;
                fullscreenCallback = callback;
                root.removeView(page);
                root.addView(fullscreenView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                savedSystemUi = getWindow().getDecorView().getSystemUiVisibility();
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
                fullscreenView.setFocusable(true);
                fullscreenView.requestFocus();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, android.os.Message resultMsg) {
                // Pop-up windows are blocked to reduce unwanted redirects and fake play buttons.
                status.setText("Всплывающее окно заблокировано настройками безопасности.");
                return false;
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                                                           GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                Toast.makeText(this, "Загрузка файлов отключена в этой версии.", Toast.LENGTH_LONG).show());
    }

    private void openAddress(String value) {
        if (value == null) return;
        String text = value.trim();
        if (text.isEmpty()) text = HOME_URL;
        if (!text.matches("(?i)^https?://.*")) text = "https://" + text;
        Uri uri = Uri.parse(text);
        String scheme = uri.getScheme();
        if (uri.getHost() == null || !("https".equalsIgnoreCase(scheme) ||
                "http".equalsIgnoreCase(scheme)) || uri.getUserInfo() != null) {
            status.setText("Введи обычный адрес сайта, начинающийся с https://");
            return;
        }
        address.setText(text);
        status.setText("Подключаемся к " + uri.getHost() + "…");
        webView.loadUrl(text);
    }

    private void goBack() {
        if (fullscreenView != null) {
            exitFullscreen();
        } else if (webView.canGoBack()) {
            webView.goBack();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Закрыть CinemaBox TV?")
                    .setMessage("Ты находишься на начальной странице.")
                    .setPositiveButton("ЗАКРЫТЬ", (d, w) -> finish())
                    .setNegativeButton("ОСТАТЬСЯ", null)
                    .show();
        }
    }

    private void toggleToolbar() {
        boolean visible = toolbar.getVisibility() == View.VISIBLE;
        toolbar.setVisibility(visible ? View.GONE : View.VISIBLE);
        if (!visible) address.requestFocus();
        else webView.requestFocus();
    }

    private void exitFullscreen() {
        if (fullscreenView == null) return;
        root.removeView(fullscreenView);
        fullscreenView = null;
        getWindow().getDecorView().setSystemUiVisibility(savedSystemUi);
        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
        webView.requestFocus();
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setFocusable(true);
        button.setBackground(round(PANEL));
        button.setOnFocusChangeListener((view, focused) ->
                view.setBackground(round(focused ? Color.rgb(55, 74, 99) : PANEL)));
        return button;
    }

    private LinearLayout.LayoutParams buttonParams(int widthDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(widthDp), dp(48));
        params.setMargins(dp(3), 0, dp(3), 0);
        return params;
    }

    private android.graphics.drawable.GradientDrawable round(int color) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(8));
        drawable.setStroke(dp(1), Color.rgb(46, 59, 77));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            goBack();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_INFO) {
            if (fullscreenView == null) toggleToolbar();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_F5) {
            webView.reload();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.clearHistory();
            webView.removeAllViews();
            webView.destroy();
        }
        super.onDestroy();
    }
}
