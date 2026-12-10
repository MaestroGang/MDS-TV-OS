package it.mds.tvos;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.DownloadManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.DownloadListener;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLConnection;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLSocket;
import java.net.Socket;
import java.net.UnknownHostException;
import java.io.IOException;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * MDS TV OS 3.3.0 - remote-first Android launcher.
 * API 19 compatible; no third-party runtime dependencies.
 */
public class MainActivity extends Activity {
    private static final String TAG = "MDSTVOS";
    private static final String VENDOR_LAUNCHER = "com.assem.launcher";
    private static final int PAGE_HOME = 0;
    private static final int PAGE_APPS = 1;
    private static final int PAGE_MEDIA = 2;
    private static final int PAGE_BROWSER = 3;
    private static final int PAGE_SETTINGS = 4;
    private static final int PAGE_UPDATES = 5;
    private static final int PAGE_MIRROR = 6;
    private static final String UPDATE_API = "https://api.github.com/repos/" +
            BuildConfig.GITHUB_OWNER + "/" + BuildConfig.GITHUB_REPOSITORY + "/releases/latest";
    private static final String UPDATE_APK_NAME = "MDS-TV-OS-update.apk";

    private static final int BG = Color.rgb(4, 10, 22);
    private static final int PANEL = Color.rgb(13, 25, 43);
    private static final int PANEL_ALT = Color.rgb(17, 33, 55);
    private static final int PANEL_FOCUS = Color.rgb(18, 55, 91);
    private static final int WHITE = Color.rgb(243, 247, 255);
    private static final int MUTED = Color.rgb(143, 162, 188);
    private static final int BLUE = Color.rgb(0, 174, 239);
    private static final int BLUE_LIGHT = Color.rgb(81, 194, 255);
    private static final int PURPLE = Color.rgb(142, 106, 255);
    private static final int TEAL = Color.rgb(0, 207, 183);
    private static final int GREEN = Color.rgb(90, 211, 151);
    private static final int AMBER = Color.rgb(255, 184, 77);
    private final String[] pageNames = {"HOME", "APP", "MEDIA", "WEB", "SISTEMA", "UPDATE", "MIRROR"};
    private final String[] pageIcons = {"⌂", "▦", "▶", "◉", "⚙", "↓", "⇄"};
    private final List<ResolveInfo> apps = new ArrayList<ResolveInfo>();
    private final List<ResolveInfo> mediaApps = new ArrayList<ResolveInfo>();
    private final Handler statusHandler = new Handler();
    private final Runnable statusUpdater = new Runnable() {
        @Override public void run() {
            refreshHeaderStatus();
            statusHandler.postDelayed(this, 15000L);
        }
    };

    private LinearLayout root;
    private LinearLayout body;
    private TextView statusText;
    private IconView networkStatusIcon;
    private TextView updateStatusText;
    private TextView updateVersionText;
    private EditText browserAddress;
    private WebView browserView;
    private String latestApkUrl;
    private String latestReleaseVersion;
    private String latestReleaseNotes = "";
    private String latestDigest = "";
    private String latestUpdateMessage = "Premi VERIFICA per cercare una nuova versione.";
    private DownloadManager downloadManager;
    private boolean updateCheckRunning;
    private boolean updateDownloadRunning;
    private int page = PAGE_HOME;
    private int columns = 5;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        Log.i(TAG, "MDS TV OS 3.3.0 start; SDK=" + Build.VERSION.SDK_INT + ", model=" + Build.MODEL);
        getWindow().getDecorView().setBackgroundColor(BG);
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels /
                getResources().getDisplayMetrics().density);
        columns = widthDp >= 1200 ? 5 : (widthDp >= 900 ? 4 : (widthDp >= 620 ? 3 : 2));
        try {
            loadApps();
            showPage(PAGE_HOME);
            maybeCheckForUpdates();
        } catch (Throwable error) {
            Log.e(TAG, "Launcher startup failed", error);
            showFallback(error);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        } catch (Exception error) {
            Log.w(TAG, "Unable to reset system UI flags", error);
        }
        statusHandler.removeCallbacks(statusUpdater);
        statusHandler.post(statusUpdater);
    }

    @Override
    protected void onPause() {
        statusHandler.removeCallbacks(statusUpdater);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (browserView != null) {
            try { browserView.stopLoading(); browserView.destroy(); } catch (Exception ignored) { }
            browserView = null;
        }
        super.onDestroy();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable gradient(int start, int end, int stroke) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        shape.setCornerRadius(dp(18));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private GradientDrawable solid(int color, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(15));
        if (stroke != 0) shape.setStroke(dp(2), stroke);
        return shape;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setIncludeFontPadding(true);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private LinearLayout vertical() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout horizontal() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private void showPage(int selected) {
        if (selected < PAGE_HOME || selected > PAGE_MIRROR) selected = PAGE_HOME;
        page = selected;
        try {
            root = vertical();
            root.setBackgroundColor(BG);
            root.setPadding(dp(28), dp(12), dp(28), dp(7));
            buildHeader();
            buildNavigation();

            if (page == PAGE_BROWSER) {
                buildBrowserPage();
            } else {
                ScrollView scroll = new ScrollView(this);
                scroll.setFillViewport(true);
                scroll.setVerticalScrollBarEnabled(false);
                scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
                body = vertical();
                body.setPadding(0, dp(12), 0, dp(14));
                scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
                LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1f);
                scrollParams.topMargin = dp(8);
                root.addView(scroll, scrollParams);

                if (page == PAGE_HOME) buildHome();
                else if (page == PAGE_APPS) buildApplications();
                else if (page == PAGE_MEDIA) buildMedia();
                else if (page == PAGE_SETTINGS) buildSettings();
                else if (page == PAGE_MIRROR) buildMirrorPage();
                else buildUpdatesPage();
            }

            TextView footer = text("MDS TV OS 3.3.0     •     FRECCE PER NAVIGARE     •     OK PER APRIRE",
                    9, MUTED, false);
            footer.setGravity(Gravity.CENTER);
            root.addView(footer, new LinearLayout.LayoutParams(-1, dp(22)));
            setContentView(root);
            final View focus = navigationFocus;
            if (focus != null) focus.post(new Runnable() {
                @Override public void run() { focus.requestFocus(); }
            });
            root.requestLayout();
            Log.i(TAG, "Page rendered=" + page + "; apps=" + apps.size());
        } catch (Throwable error) {
            Log.e(TAG, "Page rendering failed: " + page, error);
            showFallback(error);
        }
    }

    private View navigationFocus;

    private void buildHeader() {
        LinearLayout header = horizontal();
        LinearLayout logo = horizontal();
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(gradient(Color.rgb(0, 147, 220), Color.rgb(18, 62, 139), BLUE));
        TextView logoText = text("MDS", 21, Color.WHITE, true);
        logoText.setGravity(Gravity.CENTER);
        logo.addView(logoText, new LinearLayout.LayoutParams(dp(69), dp(43)));
        header.addView(logo, new LinearLayout.LayoutParams(dp(71), dp(45)));

        LinearLayout brand = vertical();
        brand.setPadding(dp(12), 0, 0, 0);
        brand.addView(text("TV OS", 16, WHITE, true));
        brand.addView(text("SMART ENTERTAINMENT", 8, MUTED, true));
        header.addView(brand, new LinearLayout.LayoutParams(0, dp(46), 1f));

        LinearLayout status = horizontal();
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(13), 0, dp(13), 0);
        status.setBackground(solid(PANEL, 0));
        boolean connected = isNetworkConnected();
        networkStatusIcon = new IconView(this, "⌁", connected ? TEAL : MUTED);
        status.addView(networkStatusIcon, new LinearLayout.LayoutParams(dp(23), dp(23)));
        statusText = text(networkStatusLabel() + "     •     " + currentTime(),
                10, connected ? TEAL : MUTED, true);
        statusText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusTextParams = new LinearLayout.LayoutParams(-2, -1);
        statusTextParams.leftMargin = dp(7);
        status.addView(statusText, statusTextParams);
        header.addView(status, new LinearLayout.LayoutParams(-2, dp(38)));
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private String networkStatusLabel() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo info = manager == null ? null : manager.getActiveNetworkInfo();
            if (info == null || !info.isConnected()) return "RETE OFFLINE";
            if (info.getType() == ConnectivityManager.TYPE_WIFI) return "WIFI CONNESSO";
            if (info.getType() == ConnectivityManager.TYPE_ETHERNET) return "ETHERNET CONNESSO";
            return "RETE CONNESSA";
        } catch (Exception error) { return "RETE NON DISPONIBILE"; }
    }

    private String currentTime() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    private void refreshHeaderStatus() {
        if (statusText == null) return;
        boolean connected = isNetworkConnected();
        statusText.setText(networkStatusLabel() + "     •     " + currentTime());
        statusText.setTextColor(connected ? TEAL : MUTED);
        if (networkStatusIcon != null) networkStatusIcon.setIconColor(connected ? TEAL : MUTED);
    }

    private void buildNavigation() {
        LinearLayout nav = horizontal();
        nav.setPadding(dp(5), dp(5), dp(5), dp(5));
        nav.setBackground(solid(Color.rgb(8, 19, 34), Color.rgb(24, 43, 68)));
        LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(-1, dp(52));
        navParams.topMargin = dp(11);
        root.addView(nav, navParams);
        navigationFocus = null;
        for (int i = 0; i < pageNames.length; i++) {
            final int destination = i;
            final boolean active = i == page;
            LinearLayout tab = horizontal();
            tab.setGravity(Gravity.CENTER);
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setPadding(dp(8), 0, dp(8), 0);
            tab.setBackground(active ? gradient(Color.rgb(0, 92, 176), Color.rgb(0, 50, 105), BLUE)
                    : solid(Color.TRANSPARENT, 0));
            IconView glyph = new IconView(this, pageIcons[i], active ? WHITE : MUTED);
            tab.addView(glyph, new LinearLayout.LayoutParams(dp(27), dp(27)));
            TextView title = text(pageNames[i], 10, active ? WHITE : MUTED, true);
            title.setGravity(Gravity.CENTER);
            tab.addView(title);
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(0, -1, 1f);
            tabParams.rightMargin = dp(4);
            nav.addView(tab, tabParams);
            if (active) navigationFocus = tab;
            tab.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { showPage(destination); }
            });
            tab.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View view, boolean focused) {
                    view.setBackground(focused || destination == page
                            ? gradient(Color.rgb(0, 92, 176), Color.rgb(0, 50, 105), BLUE)
                            : solid(Color.TRANSPARENT, 0));
                }
            });
        }
    }

    private void sectionTitle(String title, String detail) {
        LinearLayout row = horizontal();
        View marker = new View(this);
        marker.setBackground(solid(BLUE, 0));
        row.addView(marker, new LinearLayout.LayoutParams(dp(4), dp(23)));
        TextView heading = text(title, 14, WHITE, true);
        heading.setPadding(dp(10), 0, 0, 0);
        row.addView(heading, new LinearLayout.LayoutParams(0, dp(30), 1f));
        if (detail != null && detail.length() > 0) {
            TextView note = text(detail, 9, MUTED, true);
            note.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            row.addView(note, new LinearLayout.LayoutParams(-2, dp(30)));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(30));
        params.topMargin = dp(13);
        params.bottomMargin = dp(7);
        body.addView(row, params);
    }

    private View actionCard(LinearLayout parent, String glyph, String title, String detail,
                            final int accent, int height, final Runnable action) {
        LinearLayout card = horizontal();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(8), dp(9), dp(8));
        card.setBackground(gradient(PANEL_ALT, PANEL, 0));
        card.setFocusable(true);
        card.setClickable(true);

        IconView icon = new IconView(this, glyph, accent);
        icon.setBackground(solid(Color.rgb(21, 43, 70), 0));
        card.addView(icon, new LinearLayout.LayoutParams(dp(49), dp(49)));

        LinearLayout copy = vertical();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(11), 0, 0, 0);
        TextView titleView = text(title, 12, WHITE, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(titleView, new LinearLayout.LayoutParams(-1, dp(22)));
        if (detail != null && detail.length() > 0) {
            TextView detailView = text(detail, 9, MUTED, false);
            detailView.setSingleLine(true);
            detailView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(detailView, new LinearLayout.LayoutParams(-1, dp(18)));
        }
        card.addView(copy, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(height), 1f);
        params.rightMargin = dp(8);
        params.bottomMargin = dp(8);
        parent.addView(card, params);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { if (action != null) action.run(); }
        });
        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean focused) {
                view.setBackground(focused
                        ? gradient(PANEL_FOCUS, Color.rgb(11, 39, 67), accent)
                        : gradient(PANEL_ALT, PANEL, 0));
            }
        });
        return card;
    }

    private void addActionRow(String[][] entries, final Runnable[] actions, int height) {
        LinearLayout row = horizontal();
        body.addView(row, new LinearLayout.LayoutParams(-1, dp(height + 8)));
        for (int i = 0; i < entries.length; i++) {
            final Runnable action = actions[i];
            int accent = i % 3 == 0 ? BLUE : (i % 3 == 1 ? PURPLE : TEAL);
            actionCard(row, entries[i][0], entries[i][1], entries[i][2], accent, height, action);
        }
    }

    private void buildHome() {
        LinearLayout heroRow = horizontal();
        body.addView(heroRow, new LinearLayout.LayoutParams(-1, dp(142)));

        LinearLayout hero = vertical();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(24), dp(14), dp(24), dp(14));
        hero.setBackground(gradient(Color.rgb(5, 65, 123), Color.rgb(10, 22, 52), BLUE));
        hero.addView(text("MDS TV OS 3.3", 10, BLUE_LIGHT, true));
        TextView headline = text("La tua TV.\nIn modo semplice.", 25, WHITE, true);
        headline.setLineSpacing(0, 0.94f);
        hero.addView(headline, new LinearLayout.LayoutParams(-1, dp(72)));
        hero.addView(text("App, streaming, web e impostazioni in un unico ambiente.", 10,
                Color.rgb(202, 220, 244), false));
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(0, -1, 1.65f);
        heroParams.rightMargin = dp(10);
        heroRow.addView(hero, heroParams);

        LinearLayout side = vertical();
        side.setPadding(dp(15), dp(10), dp(15), dp(10));
        side.setGravity(Gravity.CENTER_VERTICAL);
        side.setBackground(gradient(Color.rgb(37, 37, 103), Color.rgb(13, 23, 50), PURPLE));
        side.addView(text("STATO TV", 9, PURPLE, true));
        side.addView(text(apps.size() + " APP", 22, WHITE, true));
        side.addView(text(isNetworkConnected() ? "Connessa alla rete" : "Nessuna rete attiva",
                9, isNetworkConnected() ? TEAL : MUTED, false));
        side.addView(text("Android " + Build.VERSION.RELEASE, 9, MUTED, false));
        LinearLayout.LayoutParams sideParams = new LinearLayout.LayoutParams(0, -1, 0.78f);
        heroRow.addView(side, sideParams);

        sectionTitle("ACCESSO RAPIDO", "LE FUNZIONI PRINCIPALI");
        LinearLayout quick = horizontal();
        body.addView(quick, new LinearLayout.LayoutParams(-1, dp(87)));
        actionCard(quick, "▦", "Applicazioni", "Tutte le tue app", BLUE, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_APPS); } });
        actionCard(quick, "▶", "Media", "Video, musica e foto", PURPLE, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_MEDIA); } });
        actionCard(quick, "◉", "Browser", "Naviga sul web", TEAL, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_BROWSER); } });

        sectionTitle("APP PREFERITE", apps.size() + " APP DISPONIBILI");
        renderAppGrid(body, Math.min(apps.size(), columns), true);

        sectionTitle("CENTRO TV", "CONNESSIONI E SISTEMA");
        LinearLayout tools = horizontal();
        body.addView(tools, new LinearLayout.LayoutParams(-1, dp(87)));
        actionCard(tools, "⌁", "Schermo wireless", "Centro mirroring MDS", BLUE, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_MIRROR); } });
        actionCard(tools, "◎", "Mirroring iPhone", "Trova AirPlay integrato", TEAL, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_MIRROR); } });
        actionCard(tools, "⚙", "Impostazioni", "Controlli del televisore", PURPLE, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_SETTINGS); } });
        actionCard(tools, "↓", "Aggiornamenti", "Controlla nuova versione", BLUE_LIGHT, 79,
                new Runnable() { @Override public void run() { showPage(PAGE_UPDATES); checkForUpdates(false); } });
    }

    private void buildBrowserPage() {
        LinearLayout toolbar = horizontal();
        toolbar.setPadding(dp(8), dp(6), dp(8), dp(6));
        toolbar.setBackground(solid(PANEL_ALT, Color.rgb(30, 55, 85)));
        LinearLayout.LayoutParams toolbarParams = new LinearLayout.LayoutParams(-1, dp(54));
        toolbarParams.topMargin = dp(9);
        root.addView(toolbar, toolbarParams);

        TextView back = browserToolButton("‹", "Indietro");
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(42), -1));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { if (browserView != null && browserView.canGoBack()) browserView.goBack(); }
        });
        TextView forward = browserToolButton("›", "Avanti");
        toolbar.addView(forward, new LinearLayout.LayoutParams(dp(42), -1));
        forward.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { if (browserView != null && browserView.canGoForward()) browserView.goForward(); }
        });
        TextView reload = browserToolButton("↻", "Ricarica");
        toolbar.addView(reload, new LinearLayout.LayoutParams(dp(42), -1));
        reload.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { if (browserView != null) browserView.reload(); }
        });

        browserAddress = new EditText(this);
        browserAddress.setSingleLine(true);
        browserAddress.setTextSize(13);
        browserAddress.setTextColor(WHITE);
        browserAddress.setHintTextColor(MUTED);
        browserAddress.setHint("Cerca o inserisci un indirizzo web");
        browserAddress.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        browserAddress.setImeOptions(EditorInfo.IME_ACTION_GO);
        browserAddress.setPadding(dp(12), 0, dp(12), 0);
        browserAddress.setBackground(solid(Color.rgb(5, 14, 27), BLUE));
        toolbar.addView(browserAddress, new LinearLayout.LayoutParams(0, dp(40), 1f));

        TextView go = browserToolButton("VAI", "Apri indirizzo");
        go.setTextSize(11);
        toolbar.addView(go, new LinearLayout.LayoutParams(dp(52), -1));
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { browserGo(); }
        });
        browserAddress.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView view, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    browserGo(); return true;
                }
                return false;
            }
        });

        LinearLayout favorites = horizontal();
        favorites.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams favoritesParams = new LinearLayout.LayoutParams(-1, dp(42));
        favoritesParams.topMargin = dp(5);
        root.addView(favorites, favoritesParams);
        addBrowserFavorite(favorites, "Google", "https://www.google.com");
        addBrowserFavorite(favorites, "Wikipedia", "https://it.wikipedia.org");
        addBrowserFavorite(favorites, "DuckDuckGo", "https://duckduckgo.com");
        addBrowserFavorite(favorites, "ANSA", "https://www.ansa.it");

        if (browserView == null) {
            browserView = new WebView(this);
            WebSettings settings = browserView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            settings.setSupportZoom(true);
            settings.setBuiltInZoomControls(true);
            settings.setDisplayZoomControls(false);
            settings.setJavaScriptCanOpenWindowsAutomatically(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            if (Build.VERSION.SDK_INT >= 21) {
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            }
            settings.setLoadsImagesAutomatically(true);
            settings.setCacheMode(WebSettings.LOAD_DEFAULT);
            browserView.setBackgroundColor(Color.WHITE);
            browserView.setFocusable(true);
            browserView.setFocusableInTouchMode(true);
            browserView.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    if (url == null) return true;
                    if (url.startsWith("http://") || url.startsWith("https://")) return false;
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                    catch (Exception error) { Log.w(TAG, "External browser scheme unavailable", error); }
                    return true;
                }
                @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    if (browserAddress != null) browserAddress.setText(url);
                }
            });
            browserView.setWebChromeClient(new WebChromeClient() {
                @Override public void onReceivedTitle(WebView view, String title) {
                    if (title != null && title.length() > 0) setTitle("MDS Web • " + title);
                }
            });
            browserView.setDownloadListener(new DownloadListener() {
                @Override public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                                     String mimetype, long contentLength) {
                    enqueueBrowserDownload(url, userAgent, contentDisposition, mimetype);
                }
            });
        } else if (browserView.getParent() != null) {
            ((ViewGroup) browserView.getParent()).removeView(browserView);
        }
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        webParams.topMargin = dp(8);
        root.addView(browserView, webParams);
        if (browserView.getUrl() == null) {
            browserAddress.setText("https://www.google.com");
            browserView.loadUrl("https://www.google.com");
        } else {
            browserAddress.setText(browserView.getUrl());
        }
    }

    private void addBrowserFavorite(LinearLayout row, String label, final String url) {
        TextView item = browserToolButton(label, "Apri " + label);
        item.setTextSize(10);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(34), 1f);
        params.rightMargin = dp(6);
        row.addView(item, params);
        item.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                if (browserView != null) browserView.loadUrl(url);
                if (browserAddress != null) browserAddress.setText(url);
            }
        });
    }

    private TextView browserToolButton(String label, String description) {
        TextView button = text(label, 18, WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setFocusable(true);
        button.setClickable(true);
        button.setContentDescription(description);
        button.setBackground(solid(Color.rgb(16, 36, 61), 0));
        button.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean focused) {
                view.setBackground(solid(focused ? PANEL_FOCUS : Color.rgb(16, 36, 61), focused ? BLUE : 0));
            }
        });
        return button;
    }

    private void browserGo() {
        if (browserAddress == null || browserView == null) return;
        String value = browserAddress.getText().toString().trim();
        if (value.length() == 0) return;
        String url = value;
        if (!url.matches("(?i)^https?://.*")) {
            if (url.matches("(?i)^[a-z0-9.-]+\\.[a-z]{2,}([/:?#].*)?$")) url = "https://" + url;
            else {
                try { url = "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8"); }
                catch (Exception ignored) { url = "https://www.google.com"; }
            }
        }
        browserView.loadUrl(url);
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(browserAddress.getWindowToken(), 0);
        } catch (Exception ignored) { }
        browserView.requestFocus();
    }

    private void enqueueBrowserDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) return;
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle("Download MDS Web");
            request.setDescription(contentDisposition == null ? "Download in corso" : contentDisposition);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
            if (mimeType != null) request.setMimeType(mimeType);
            request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS,
                    "MDS-Web-" + System.currentTimeMillis() + ".download");
            manager.enqueue(request);
        } catch (Exception error) {
            Log.e(TAG, "Browser download failed", error);
        }
    }

    private void buildUpdatesPage() {
        sectionTitle("AGGIORNAMENTI MDS", "CANALE UFFICIALE GITHUB");
        infoCard("Aggiornamenti via Wi-Fi", "MDS TV OS controlla le release GitHub, scarica l'APK firmato e verifica il pacchetto prima di aprire l'installatore Android. La prima versione OTA va installata da USB; dopo, gli aggiornamenti arrivano da qui.");
        updateVersionText = text("INSTALLATA: " + BuildConfig.VERSION_NAME, 13, WHITE, true);
        updateVersionText.setPadding(dp(15), dp(6), 0, dp(6));
        body.addView(updateVersionText, new LinearLayout.LayoutParams(-1, dp(34)));
        updateStatusText = text(latestUpdateMessage, 11, MUTED, false);
        updateStatusText.setGravity(Gravity.TOP | Gravity.LEFT);
        updateStatusText.setPadding(dp(15), dp(8), dp(15), dp(10));
        body.addView(updateStatusText, new LinearLayout.LayoutParams(-1, dp(54)));

        LinearLayout actions = horizontal();
        body.addView(actions, new LinearLayout.LayoutParams(-1, dp(88)));
        actionCard(actions, "↻", "Verifica aggiornamenti", "Controlla GitHub Releases", BLUE, 78,
                new Runnable() { @Override public void run() { checkForUpdates(false); } });
        actionCard(actions, "↓", "Scarica e installa", "Installa una release più recente", TEAL, 78,
                new Runnable() { @Override public void run() { downloadLatestRelease(); } });
        sectionTitle("NOTE DI VERSIONE", "ULTIMA RELEASE");
        infoCard("Release", latestReleaseVersion == null ? "Nessuna release caricata in questa sessione." : latestReleaseVersion + "\n" + latestReleaseNotes);
        infoCard("Firma e sicurezza", "Gli aggiornamenti Android devono essere firmati sempre con la stessa chiave della prima installazione OTA. Se la firma cambia, Android rifiuta l'aggiornamento: non disinstallare l'app per aggirare il controllo.");
    }

    private void maybeCheckForUpdates() {
        if (!BuildConfig.OTA_ENABLED) return;
        android.content.SharedPreferences prefs = getSharedPreferences("mds_updates", MODE_PRIVATE);
        long last = prefs.getLong("last_check", 0L);
        if (System.currentTimeMillis() - last > 12L * 60L * 60L * 1000L) {
            statusHandler.postDelayed(new Runnable() {
                @Override public void run() { checkForUpdates(true); }
            }, 12000L);
        }
    }

    private String networkErrorMessage(Throwable error) {
        StringBuilder detail = new StringBuilder();
        Throwable current = error;
        boolean ssl = false;
        boolean certificate = false;
        boolean protocol = false;
        boolean dns = false;
        boolean timeout = false;
        int depth = 0;
        while (current != null && depth < 5) {
            String type = current.getClass().getName();
            String message = current.getMessage();
            if (type.indexOf("ssl") >= 0 || type.indexOf("SSL") >= 0) ssl = true;
            if (type.indexOf("Certificate") >= 0 || type.indexOf("CertPath") >= 0
                    || (message != null && (message.toLowerCase(Locale.US).contains("trust anchor")
                    || message.toLowerCase(Locale.US).contains("certpath")))) certificate = true;
            if (type.indexOf("SSLProtocolException") >= 0) protocol = true;
            if (type.indexOf("UnknownHostException") >= 0) dns = true;
            if (type.indexOf("SocketTimeoutException") >= 0) timeout = true;
            if (depth > 0) detail.append(" <- ");
            detail.append(current.getClass().getSimpleName());
            if (message != null && message.length() > 0) {
                detail.append(": ").append(message.replace('\n', ' ').replace('\r', ' '));
            }
            current = current.getCause();
            depth++;
        }

        if (certificate) {
            return "Certificato HTTPS non riconosciuto o non valido. Controlla DATA E ORA della TV (meglio automatiche) e riprova. Se sono corrette, i certificati CA di Android 4.4 potrebbero essere obsoleti: non disattivare la verifica SSL. Dettaglio: " + detail.toString();
        }
        if (ssl && protocol) {
            return "Connessione HTTPS incompatibile con il vecchio TLS della TV. Controlla data/ora e Wi-Fi. Dettaglio: " + detail.toString();
        }
        if (ssl) {
            return "Connessione HTTPS/TLS a GitHub non riuscita. Controlla data/ora della TV e Wi-Fi; la verifica dei certificati resta attiva. Dettaglio: " + detail.toString();
        }
        if (dns) return "La TV non riesce a risolvere GitHub (DNS). Verifica la connessione Wi-Fi. Dettaglio: " + detail.toString();
        if (timeout) return "Connessione scaduta. Verifica Wi-Fi e accesso Internet della TV. Dettaglio: " + detail.toString();
        return "Aggiornamento non riuscito. Dettaglio: " + detail.toString();
    }

    private void checkForUpdates(final boolean silent) {
        if (!BuildConfig.OTA_ENABLED) {
            setUpdateStatus("Questa è una build Debug: installa la Release firmata per usare gli aggiornamenti OTA.", AMBER);
            return;
        }
        if (updateCheckRunning) return;
        updateCheckRunning = true;
        setUpdateStatus("Connessione a GitHub…", MUTED);
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                try {
                    URL url = new URL(UPDATE_API);
                    connection = openConnection(url);
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setRequestProperty("Accept", "application/vnd.github+json");
                    connection.setRequestProperty("User-Agent", "MDS-TV-OS/3.3.0");
                    int code = connection.getResponseCode();
                    if (code == 404) throw new Exception("Repository o release non ancora pubblicati su GitHub.");
                    if (code < 200 || code >= 300) throw new Exception("GitHub ha risposto HTTP " + code + ".");
                    JSONObject release = new JSONObject(readAll(connection.getInputStream()));
                    String tag = release.optString("tag_name", "");
                    String releaseName = release.optString("name", tag);
                    String notes = release.optString("body", "");
                    JSONArray assets = release.optJSONArray("assets");
                    String apkUrl = null;
                    String checksumUrl = null;
                    String digest = "";
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset == null) continue;
                            String name = asset.optString("name", "").toLowerCase(Locale.US);
                            if (name.startsWith("mds-tv-os-") && name.endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url", null);
                                String rawDigest = asset.optString("digest", "");
                                if (rawDigest.startsWith("sha256:")) digest = rawDigest.substring(7);
                            } else if (name.endsWith(".apk.sha256") || name.endsWith(".sha256")) {
                                checksumUrl = asset.optString("browser_download_url", null);
                            }
                        }
                    }
                    if (apkUrl == null || apkUrl.length() == 0) throw new Exception("La release non contiene un APK installabile.");
                    if (!isAllowedReleaseAssetUrl(apkUrl)) throw new Exception("URL APK non attendibile: sono accettati soltanto asset HTTPS di GitHub Releases.");
                    if (checksumUrl != null && !isAllowedReleaseAssetUrl(checksumUrl)) throw new Exception("URL checksum non attendibile: asset HTTPS GitHub richiesto.");
                    if (digest.length() != 64 && checksumUrl != null) {
                        String checksumText = readUrlText(checksumUrl);
                        Matcher checksumMatcher = Pattern.compile("([a-fA-F0-9]{64})").matcher(checksumText);
                        if (checksumMatcher.find()) digest = checksumMatcher.group(1).toLowerCase(Locale.US);
                    }
                    if (!digest.matches("(?i)[a-f0-9]{64}")) throw new Exception("La release non contiene un checksum SHA-256 valido; download bloccato per sicurezza.");
                    getSharedPreferences("mds_updates", MODE_PRIVATE).edit().putLong("last_check", System.currentTimeMillis()).apply();
                    final String finalTag = tag.length() == 0 ? releaseName : tag;
                    final String finalUrl = apkUrl;
                    final String finalDigest = digest;
                    final String finalNotes = notes;
                    final boolean newer = compareVersions(finalTag, BuildConfig.VERSION_NAME) > 0;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            latestReleaseVersion = finalTag;
                            latestApkUrl = finalUrl;
                            latestDigest = finalDigest;
                            latestReleaseNotes = finalNotes;
                            setUpdateStatus(newer ? "È disponibile " + finalTag + ". Puoi scaricare l'aggiornamento." :
                                    "MDS TV OS è aggiornato (release " + finalTag + ").", newer ? TEAL : GREEN);
                            if (updateVersionText != null) updateVersionText.setText("INSTALLATA: " + BuildConfig.VERSION_NAME + "     •     DISPONIBILE: " + finalTag);
                            updateCheckRunning = false;
                        }
                    });
                } catch (final Exception error) {
                    Log.w(TAG, "Update check failed", error);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setUpdateStatus(networkErrorMessage(error), AMBER);
                            updateCheckRunning = false;
                        }
                    });
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
        }, "MDS-Update-Check").start();
    }

    private void setUpdateStatus(final String value, final int color) {
        latestUpdateMessage = value;
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (updateStatusText != null) {
                    updateStatusText.setText(value);
                    updateStatusText.setTextColor(color);
                }
            }
        });
    }

    private void downloadLatestRelease() {
        if (latestApkUrl == null || latestApkUrl.length() == 0 || !isNewerRelease(latestReleaseVersion)) {
            setUpdateStatus("Prima verifica se è disponibile una nuova release.", AMBER);
            return;
        }
        if (latestDigest == null || !latestDigest.matches("(?i)[a-f0-9]{64}")) {
            setUpdateStatus("Checksum SHA-256 mancante: aggiornamento non avviato.", AMBER);
            return;
        }
        if (updateDownloadRunning) {
            setUpdateStatus("Download già in corso. Attendi il completamento.", TEAL);
            return;
        }
        updateDownloadRunning = true;
        final String apkUrl = latestApkUrl;
        if (!isAllowedReleaseAssetUrl(apkUrl)) {
            setUpdateStatus("URL APK non attendibile: download consentiti solo da GitHub Releases HTTPS.", AMBER);
            return;
        }
        final String expected = latestDigest;
        final String releaseVersion = latestReleaseVersion;
        setUpdateStatus("Download di " + releaseVersion + " in avvio…", TEAL);
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                File temporary = null;
                try {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (dir == null) dir = getFilesDir();
                    if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cartella download non disponibile.");
                    final File target = new File(dir, UPDATE_APK_NAME);
                    temporary = new File(dir, UPDATE_APK_NAME + ".part");
                    connection = openConnection(new URL(apkUrl));
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(30000);
                    connection.setRequestProperty("Accept", "application/octet-stream");
                    connection.setRequestProperty("User-Agent", "MDS-TV-OS/3.3.0");
                    int response = connection.getResponseCode();
                    if (response < 200 || response >= 300) throw new IOException("Download HTTP " + response);
                    int total = connection.getContentLength();
                    if (total > 64L * 1024L * 1024L) throw new IOException("APK troppo grande: limite di sicurezza 64 MB.");
                    InputStream input = connection.getInputStream();
                    java.io.FileOutputStream output = new java.io.FileOutputStream(temporary, false);
                    byte[] buffer = new byte[16384];
                    long received = 0L;
                    long lastUiUpdate = 0L;
                    int count;
                    try {
                        while ((count = input.read(buffer)) != -1) {
                            if (received + count > 64L * 1024L * 1024L) throw new IOException("Download interrotto: superato il limite di sicurezza 64 MB.");
                            output.write(buffer, 0, count);
                            received += count;
                            if (System.currentTimeMillis() - lastUiUpdate > 700L) {
                                final long current = received;
                                final int percent = total > 0 ? (int) Math.min(100L, current * 100L / total) : -1;
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        setUpdateStatus(percent >= 0 ? "Download " + percent + "%" :
                                                "Scaricati " + (current / 1024L) + " KB…", TEAL);
                                    }
                                });
                                lastUiUpdate = System.currentTimeMillis();
                            }
                        }
                        output.flush();
                    } finally {
                        try { input.close(); } catch (Exception ignored) { }
                        try { output.close(); } catch (Exception ignored) { }
                    }
                    if (received < 1024L || (total > 0 && received != total)) throw new IOException("Download incompleto: dimensione non coerente.");
                    String actual = sha256(temporary);
                    if (!actual.equalsIgnoreCase(expected)) throw new IOException("Checksum SHA-256 non valido. APK rifiutato.");
                    verifyUpdatePackage(temporary);
                    commitVerifiedDownload(temporary, target);
                    getSharedPreferences("mds_updates", MODE_PRIVATE).edit().putString("last_downloaded_version", releaseVersion).apply();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateDownloadRunning = false;
                            setUpdateStatus("Download verificato. Apro l'installatore Android…", GREEN);
                            launchApkInstaller(target);
                        }
                    });
                } catch (final Exception error) {
                    Log.e(TAG, "OTA download/verification failed", error);
                    if (temporary != null && temporary.exists()) temporary.delete();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateDownloadRunning = false;
                            setUpdateStatus(networkErrorMessage(error), AMBER);
                        }
                    });
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
        }, "MDS-OTA-Download").start();
    }

    private boolean isNewerRelease(String version) {
        return version != null && compareVersions(version, BuildConfig.VERSION_NAME) > 0;
    }

    private void launchApkInstaller(File apk) {
        try {
            Uri contentUri = Uri.parse("content://" + getPackageName() + ".updateprovider/" + Uri.encode(apk.getName()));
            Intent installer = new Intent(Intent.ACTION_VIEW);
            installer.setDataAndType(contentUri, "application/vnd.android.package-archive");
            installer.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(installer);
            setUpdateStatus("Apri l'installatore Android e conferma l'aggiornamento.", TEAL);
        } catch (Exception error) {
            Log.e(TAG, "Unable to open Android package installer", error);
            setUpdateStatus("Non è stato possibile aprire l'installatore Android.", AMBER);
        }
    }

    private HttpURLConnection openConnection(URL url) throws Exception {
        URLConnection raw = url.openConnection();
        if (!(raw instanceof HttpURLConnection)) throw new IOException("Protocollo di rete non supportato.");
        HttpURLConnection connection = (HttpURLConnection) raw;
        if (Build.VERSION.SDK_INT <= 20 && connection instanceof HttpsURLConnection) {
            SSLContext tls12 = SSLContext.getInstance("TLSv1.2");
            tls12.init(null, null, null);
            ((HttpsURLConnection) connection).setSSLSocketFactory(new Tls12SocketFactory(tls12.getSocketFactory()));
        }
        return connection;
    }

    /** Enable TLS 1.2 on legacy KitKat SSL sockets without disabling certificate validation. */
    private static final class Tls12SocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate;
        Tls12SocketFactory(SSLSocketFactory delegate) { this.delegate = delegate; }
        private Socket enable(Socket socket) {
            if (socket instanceof SSLSocket) {
                SSLSocket ssl = (SSLSocket) socket;
                try {
                    String[] supported = ssl.getSupportedProtocols();
                    for (String protocol : supported) {
                        if ("TLSv1.2".equals(protocol)) {
                            ssl.setEnabledProtocols(new String[]{"TLSv1.2"});
                            return socket;
                        }
                    }
                    Log.w(TAG, "TLS 1.2 non disponibile dal provider SSL della TV; protocolli predefiniti mantenuti.");
                } catch (Exception error) {
                    Log.w(TAG, "Impossibile configurare TLS 1.2 sul socket legacy.", error);
                }
            }
            return socket;
        }
        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException { return enable(delegate.createSocket(s, host, port, autoClose)); }
        @Override public Socket createSocket(String host, int port) throws IOException, UnknownHostException { return enable(delegate.createSocket(host, port)); }
        @Override public Socket createSocket(String host, int port, java.net.InetAddress local, int localPort) throws IOException, UnknownHostException { return enable(delegate.createSocket(host, port, local, localPort)); }
        @Override public Socket createSocket(java.net.InetAddress host, int port) throws IOException { return enable(delegate.createSocket(host, port)); }
        @Override public Socket createSocket(java.net.InetAddress host, int port, java.net.InetAddress local, int localPort) throws IOException { return enable(delegate.createSocket(host, port, local, localPort)); }
        @Override public Socket createSocket() throws IOException { return enable(delegate.createSocket()); }
    }

    private String readUrlText(String address) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = openConnection(new URL(address));
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "MDS-TV-OS/3.3.0");
            return readAll(connection.getInputStream());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readAll(InputStream input) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
        StringBuilder result = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) result.append(line);
        reader.close();
        return result.toString();
    }

    private boolean isAllowedReleaseAssetUrl(String address) {
        try {
            URL url = new URL(address);
            String path = url.getPath();
            return "https".equalsIgnoreCase(url.getProtocol())
                    && "github.com".equalsIgnoreCase(url.getHost())
                    && path != null && path.contains("/releases/download/");
        } catch (Exception error) {
            return false;
        }
    }

    private void verifyUpdatePackage(File apk) throws Exception {
        PackageInfo archive = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
        if (archive == null || archive.packageName == null) {
            throw new IOException("APK non leggibile o metadati Android mancanti.");
        }
        if (!getPackageName().equals(archive.packageName)) {
            throw new IOException("Pacchetto APK inatteso: " + archive.packageName);
        }
        PackageInfo installed = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES);
        if (archive.versionCode <= installed.versionCode) {
            throw new IOException("La versione APK non è più recente di quella installata.");
        }
        Set<String> downloadedSignatures = signatureFingerprints(archive.signatures);
        Set<String> installedSignatures = signatureFingerprints(installed.signatures);
        if (!downloadedSignatures.equals(installedSignatures)) {
            throw new IOException("Firma APK diversa da quella installata: aggiornamento bloccato per sicurezza.");
        }
    }

    private Set<String> signatureFingerprints(Signature[] signatures) throws Exception {
        if (signatures == null || signatures.length == 0) throw new IOException("Firma APK assente.");
        Set<String> fingerprints = new HashSet<String>();
        for (Signature signature : signatures) {
            if (signature == null) throw new IOException("Firma APK non valida.");
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray());
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) hex.append(String.format(Locale.US, "%02x", value & 0xff));
            fingerprints.add(hex.toString());
        }
        return fingerprints;
    }

    private void commitVerifiedDownload(File temporary, File target) throws IOException {
        File backup = new File(target.getParentFile(), target.getName() + ".bak");
        if (backup.exists() && !backup.delete()) throw new IOException("Backup APK precedente non eliminabile.");
        boolean hadTarget = target.exists();
        if (hadTarget && !target.renameTo(backup)) throw new IOException("Impossibile conservare il pacchetto precedente.");
        if (!temporary.renameTo(target)) {
            if (hadTarget) backup.renameTo(target);
            throw new IOException("Impossibile finalizzare l'APK; il file precedente è stato ripristinato.");
        }
        if (backup.exists() && !backup.delete()) Log.w(TAG, "Backup APK temporaneo non rimosso.");
    }

    private String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        InputStream input = new java.io.FileInputStream(file);
        byte[] buffer = new byte[8192];
        int read;
        try { while ((read = input.read(buffer)) > 0) digest.update(buffer, 0, read); }
        finally { input.close(); }
        StringBuilder hex = new StringBuilder();
        for (byte value : digest.digest()) hex.append(String.format(Locale.US, "%02x", value & 0xff));
        return hex.toString();
    }

    private int compareVersions(String first, String second) {
        int[] a = parseVersion(first);
        int[] b = parseVersion(second);
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return a[i] > b[i] ? 1 : -1;
        return 0;
    }

    private int[] parseVersion(String value) {
                Matcher matcher = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)").matcher(value == null ? "" : value);
        if (!matcher.find()) return new int[]{0, 0, 0};
        try { return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3))}; }
        catch (Exception error) { return new int[]{0, 0, 0}; }
    }

    private void openAirPlayReceiver() {
        List<MirrorApp> matches = findMirrorApps(true);
        if (!matches.isEmpty()) {
            launchMirrorApp(matches.get(0));
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Ricevitore AirPlay non trovato")
                .setMessage("MDS non ha rilevato un ricevitore AirPlay avviabile sulla TV. Il ricevitore MCAST / Miracast integrato non è compatibile con la duplicazione nativa dell'iPhone. Se la TV dispone di un'app iMirror o AirPlay con un altro nome, aprila dalla Home originale e segnalami il nome: la aggiungerò al rilevamento.")
                .setPositiveButton("Pannello wireless", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) { openWirelessSettings(); }
                })
                .setNegativeButton("Chiudi", null)
                .show();
    }

    private void openWirelessSettings() {
        String[] actions = {"android.settings.CAST_SETTINGS", "android.settings.WIFI_DISPLAY_SETTINGS",
                Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS};
        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
                return;
            } catch (Exception error) {
                Log.d(TAG, "Wireless settings action unavailable: " + action, error);
            }
        }
    }

    private void buildApplications() {
        sectionTitle("TUTTE LE APPLICAZIONI", apps.size() + " APP INSTALLATE E AVVIABILI");
        LinearLayout tools = horizontal();
        body.addView(tools, new LinearLayout.LayoutParams(-1, dp(80)));
        actionCard(tools, "↻", "Aggiorna elenco", "Rileva di nuovo le app", BLUE, 72,
                new Runnable() { @Override public void run() { loadApps(); showPage(PAGE_APPS); } });
        actionCard(tools, "⚙", "Gestione applicazioni", "Gestisci app installate", PURPLE, 72,
                new Runnable() { @Override public void run() { openIfAvailable(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)); } });
        actionCard(tools, "⌂", "Torna alla Home", "Schermata principale MDS", TEAL, 72,
                new Runnable() { @Override public void run() { showPage(PAGE_HOME); } });
        renderAppGrid(body, apps.size(), false);
        if (apps.isEmpty()) emptyState("Nessuna applicazione avviabile trovata",
                "Installa un'app compatibile o aggiorna l'elenco delle applicazioni.");
    }

    private void buildMedia() {
        sectionTitle("MEDIA CENTER", "CONTENUTI E LETTORI DISPONIBILI");
        LinearLayout row = horizontal();
        body.addView(row, new LinearLayout.LayoutParams(-1, dp(86)));
        addMediaPicker(row, "▶", "Video", "Apri un video", "video/*", BLUE);
        addMediaPicker(row, "♫", "Musica", "Apri un brano", "audio/*", PURPLE);
        addMediaPicker(row, "▧", "Immagini", "Apri una foto", "image/*", TEAL);
        addMediaPicker(row, "▣", "File / USB", "Sfoglia i file", "*/*", AMBER);

        sectionTitle("APP MULTIMEDIALI", mediaApps.size() + " LETTORI RILEVATI");
        renderAppGridFromList(body, mediaApps, false);
        if (mediaApps.isEmpty()) emptyState("Nessun lettore multimediale rilevato",
                "Le app compatibili verranno mostrate qui quando saranno installate sulla TV.");
    }

    private void buildSettings() {
        sectionTitle("IMPOSTAZIONI TV", "PANNELLI DI SISTEMA E FUNZIONI DISPONIBILI");
        LinearLayout wireless = horizontal();
        body.addView(wireless, new LinearLayout.LayoutParams(-1, dp(88)));
        actionCard(wireless, "⌁", "Schermo wireless", "Centro mirroring MDS", BLUE, 80,
                new Runnable() { @Override public void run() { showPage(PAGE_MIRROR); } });
        actionCard(wireless, "◎", "Mirroring iPhone", "Trova AirPlay integrato", TEAL, 80,
                new Runnable() { @Override public void run() { showPage(PAGE_MIRROR); } });
        actionCard(wireless, "◉", "Browser", "Apri il browser integrato MDS", PURPLE, 80,
                new Runnable() { @Override public void run() { showPage(PAGE_BROWSER); } });
        actionCard(wireless, "↓", "Aggiornamenti", "Versioni e aggiornamenti via Internet", BLUE_LIGHT, 80,
                new Runnable() { @Override public void run() { showPage(PAGE_UPDATES); checkForUpdates(false); } });

        sectionTitle("RETE E CONNESSIONI", "IMPOSTAZIONI ANDROID DISPONIBILI");
        addSettingsGroup("PANNELLI DI SISTEMA", new SettingAction[]{
                setting("⌁", "Wi-Fi", "Reti wireless", Settings.ACTION_WIFI_SETTINGS, BLUE),
                setting("⇄", "Reti e connessioni", "Altre opzioni di rete", Settings.ACTION_WIRELESS_SETTINGS, TEAL),
                setting("▣", "Display", "Schermo e visualizzazione", Settings.ACTION_DISPLAY_SETTINGS, PURPLE),
                setting("♫", "Audio", "Volume e impostazioni audio", Settings.ACTION_SOUND_SETTINGS, BLUE),
                setting("◷", "Data e ora", "Orologio e fuso orario", Settings.ACTION_DATE_SETTINGS, TEAL),
                setting("▦", "Applicazioni", "Gestione app e spazio", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, PURPLE),
                setting("ⓘ", "Info dispositivo", "Modello e versione Android", Settings.ACTION_DEVICE_INFO_SETTINGS, BLUE),
                setting("⚙", "Impostazioni Android", "Pannello completo del sistema", Settings.ACTION_SETTINGS, TEAL)
        });

        sectionTitle("IPHONE E AIRPLAY", "COMPATIBILITÀ WIRELESS");
        infoCard("Collegamento iPhone", "iPhone usa AirPlay, non Miracast. Apri AirPlay iPhone nel Centro TV. Se il ricevitore AirScreen è installato, MDS lo apre direttamente. In caso contrario puoi cercare l'app compatibile su Google Play. Il pannello Schermo wireless separato usa Miracast e non viene rilevato nativamente da iPhone.");
        sectionTitle("STATO DEL DISPOSITIVO", "DIAGNOSTICA LOCALE");
        diagnosticsCard();
    }


    private void buildMirrorPage() {
        sectionTitle("MDS MIRROR", "RICEVITORI DISPONIBILI SULLA TV");
        infoCard("Mirroring senza complicazioni",
                "MDS cerca le app ricevitore gia presenti nel firmware o installate sulla TV e le apre direttamente. Per iPhone serve AirPlay (ad esempio iMirror); per Android e Windows serve Miracast / Wi-Fi Display.");

        LinearLayout controls = horizontal();
        body.addView(controls, new LinearLayout.LayoutParams(-1, dp(88)));
        actionCard(controls, "◎", "iPhone / AirPlay", "Avvia il ricevitore Apple", TEAL, 80,
                new Runnable() { @Override public void run() { openAirPlayReceiver(); } });
        actionCard(controls, "▣", "Android / Windows", "Avvia Miracast / MCAST", BLUE, 80,
                new Runnable() { @Override public void run() { openMiracastReceiver(); } });
        actionCard(controls, "⚙", "Pannello wireless", "Apri le impostazioni TV", PURPLE, 80,
                new Runnable() { @Override public void run() { openWirelessSettings(); } });

        List<MirrorApp> airplay = findMirrorApps(true);
        sectionTitle("RICEVITORI AIRPLAY", airplay.size() + " TROVATI");
        if (airplay.isEmpty()) {
            emptyState("Nessuna app AirPlay avviabile rilevata",
                    "MDS non ha trovato iMirror, AirScreen o un ricevitore AirPlay con un pulsante di avvio. Il ricevitore Miracast della TV, da solo, non compare su iPhone.");
        } else {
            addMirrorAppRows(airplay, TEAL);
        }

        List<MirrorApp> miracast = findMirrorApps(false);
        sectionTitle("RICEVITORI MIRACAST", miracast.size() + " TROVATI");
        if (miracast.isEmpty()) {
            emptyState("Nessuna app Miracast avviabile rilevata",
                    "Provo comunque ad aprire il pannello wireless del firmware quando premi Android / Windows.");
        } else {
            addMirrorAppRows(miracast, BLUE);
        }

        infoCard("Come collegarsi",
                "1. Accendi il ricevitore dalla TV. 2. Collega i dispositivi alla stessa rete Wi-Fi quando richiesto. 3. Su iPhone apri Centro di Controllo > Duplica schermo e scegli la TV AirPlay. Su Android o Windows usa Trasmetti / Schermo wireless.");
        infoCard("Compatibilita",
                "AirPlay e Miracast sono protocolli diversi. Se il firmware espone soltanto MCAST / Miracast, iPhone non lo vedra: in quel caso serve che la TV abbia anche un ricevitore AirPlay integrato.");
    }

    private void addMirrorAppRows(List<MirrorApp> matches, int accent) {
        for (int i = 0; i < matches.size(); i += 2) {
            LinearLayout row = horizontal();
            body.addView(row, new LinearLayout.LayoutParams(-1, dp(82)));
            for (int j = i; j < Math.min(i + 2, matches.size()); j++) {
                final MirrorApp candidate = matches.get(j);
                actionCard(row, "◎", candidate.label,
                        candidate.systemApp ? "App di sistema · " + candidate.packageName : candidate.packageName,
                        accent, 74,
                        new Runnable() { @Override public void run() { launchMirrorApp(candidate); } });
            }
            if (matches.size() - i == 1) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }

    private List<MirrorApp> findMirrorApps(boolean airPlay) {
        List<MirrorApp> matches = new ArrayList<MirrorApp>();
        PackageManager manager = getPackageManager();
        try {
            List<ApplicationInfo> installed = manager.getInstalledApplications(0);
            for (ApplicationInfo app : installed) {
                if (app == null || app.packageName == null || getPackageName().equals(app.packageName)) continue;
                String label;
                try {
                    CharSequence loaded = app.loadLabel(manager);
                    label = loaded == null ? app.packageName : loaded.toString();
                } catch (Exception error) {
                    label = app.packageName;
                }
                String key = (label + " " + app.packageName).toLowerCase(Locale.US);
                int score = 0;
                if (airPlay) {
                    if (key.contains("com.ionitech.airscreen")) score = 400;
                    else if (key.contains("imirror") || key.contains("airplay") || key.contains("airscreen")
                            || key.contains("air mirror") || key.contains("airserver") || key.contains("airpin")
                            || key.contains("air receiver") || key.contains("airreceiver")
                            || key.contains("apowermirror") || key.contains("letsview")
                            || key.contains("reflector")) score = 300;
                } else {
                    if (key.contains("mcast")) score = 400;
                    else if (key.contains("miracast") || key.contains("wfd") || key.contains("wifi display")
                            || key.contains("wi-fi display") || key.contains("wireless display")
                            || key.contains("display sink") || key.contains("screen mirroring")
                            || key.contains("screen mirror") || key.contains("screen share")) score = 300;
                }
                if (score == 0) continue;
                Intent launch = manager.getLaunchIntentForPackage(app.packageName);
                if (launch == null) continue;
                matches.add(new MirrorApp(app.packageName, label,
                        (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0, score));
            }
        } catch (Exception error) {
            Log.e(TAG, "Mirror receiver discovery failed", error);
        }
        Collections.sort(matches, new Comparator<MirrorApp>() {
            @Override public int compare(MirrorApp first, MirrorApp second) {
                if (first.score != second.score) return second.score - first.score;
                if (first.systemApp != second.systemApp) return first.systemApp ? -1 : 1;
                return first.label.compareToIgnoreCase(second.label);
            }
        });
        return matches;
    }

    private void launchMirrorApp(MirrorApp candidate) {
        if (candidate == null) return;
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(candidate.packageName);
            if (launch == null) throw new Exception("Nessuna schermata di avvio disponibile.");
            launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(launch);
            Log.i(TAG, "Native mirror receiver launched: " + candidate.packageName);
        } catch (Exception error) {
            Log.e(TAG, "Unable to launch mirror receiver: " + candidate.packageName, error);
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Impossibile avviare il ricevitore")
                    .setMessage("La TV rileva " + candidate.label + ", ma Android non consente di aprirlo. Prova il pannello wireless del televisore.")
                    .setPositiveButton("Pannello TV", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface dialog, int which) { openWirelessSettings(); }
                    })
                    .setNegativeButton("Chiudi", null)
                    .show();
        }
    }

    private void openMiracastReceiver() {
        List<MirrorApp> matches = findMirrorApps(false);
        if (!matches.isEmpty()) {
            launchMirrorApp(matches.get(0));
            return;
        }
        openWirelessSettings();
    }

    private void infoCard(String title, String detail) {
        LinearLayout card = vertical();
        card.setPadding(dp(15), dp(12), dp(15), dp(12));
        card.setBackground(gradient(PANEL_ALT, PANEL, 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(9);
        body.addView(card, params);
        card.addView(text(title, 12, WHITE, true));
        TextView description = text(detail, 10, MUTED, false);
        description.setGravity(Gravity.TOP | Gravity.LEFT);
        description.setPadding(0, dp(5), 0, 0);
        card.addView(description);
    }

    private void addSettingsGroup(String title, SettingAction[] options) {
        List<SettingAction> available = new ArrayList<SettingAction>();
        for (SettingAction option : options) {
            if (canResolve(option.intent)) available.add(option);
        }
        if (available.isEmpty()) return;
        sectionTitle(title, available.size() + " VOCI");
        int i = 0;
        while (i < available.size()) {
            LinearLayout row = horizontal();
            body.addView(row, new LinearLayout.LayoutParams(-1, dp(82)));
            for (int j = 0; j < columns && i < available.size(); j++, i++) {
                final SettingAction option = available.get(i);
                actionCard(row, option.glyph, option.title, option.detail, option.accent, 74,
                        new Runnable() { @Override public void run() { openIfAvailable(option.intent); } });
            }
            while (row.getChildCount() < columns) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }

    private SettingAction setting(String glyph, String title, String detail, String action, int accent) {
        return new SettingAction(glyph, title, detail, new Intent(action), accent);
    }

    private void addOptionalSettingCard(LinearLayout row, String glyph, String title, String detail,
                                        String action, int accent) {
        Intent intent = new Intent(action);
        if (!canResolve(intent)) return;
        actionCard(row, glyph, title, detail, accent, 76,
                new Runnable() { @Override public void run() { openIfAvailable(intent); } });
    }

    private void addMediaPicker(LinearLayout row, String glyph, String title, String detail,
                                String mimeType, int accent) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType);
        if (!canResolve(intent)) return;
        actionCard(row, glyph, title, detail, accent, 78,
                new Runnable() { @Override public void run() { openIfAvailable(intent); } });
    }

    private void diagnosticsCard() {
        LinearLayout card = vertical();
        card.setPadding(dp(17), dp(13), dp(17), dp(13));
        card.setBackground(gradient(PANEL_ALT, PANEL, 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        body.addView(card, params);
        addDiagnosticLine(card, "MODELLO", Build.MANUFACTURER + "  •  " + Build.MODEL);
        addDiagnosticLine(card, "ANDROID", Build.VERSION.RELEASE + "  •  API " + Build.VERSION.SDK_INT);
        addDiagnosticLine(card, "CPU", Build.CPU_ABI);
        addDiagnosticLine(card, "MEMORIA", memoryInfo());
        addDiagnosticLine(card, "ARCHIVIAZIONE", freeStorage());
        addDiagnosticLine(card, "RETE", networkDetails());
        addDiagnosticLine(card, "APP", String.valueOf(apps.size()) + " applicazioni avviabili");
        addDiagnosticLine(card, "LAUNCHER ORIGINALE", "Conservato: " + VENDOR_LAUNCHER);
    }

    private void addDiagnosticLine(LinearLayout parent, String key, String value) {
        LinearLayout row = horizontal();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(27));
        parent.addView(row, params);
        TextView k = text(key, 9, BLUE_LIGHT, true);
        row.addView(k, new LinearLayout.LayoutParams(dp(135), -1));
        TextView v = text(value, 10, WHITE, false);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(v, new LinearLayout.LayoutParams(0, -1, 1f));
    }

    private void emptyState(String title, String detail) {
        LinearLayout card = vertical();
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.setBackground(gradient(PANEL_ALT, PANEL, 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        body.addView(card, params);
        card.addView(text(title, 13, WHITE, true));
        TextView description = text(detail, 10, MUTED, false);
        description.setGravity(Gravity.TOP | Gravity.LEFT);
        description.setPadding(0, dp(5), 0, 0);
        card.addView(description);
    }

    private void renderAppGrid(LinearLayout target, int limit, boolean compact) {
        renderAppGridFromList(target, apps, compact, limit);
    }

    private void renderAppGridFromList(LinearLayout target, List<ResolveInfo> source, boolean compact) {
        renderAppGridFromList(target, source, compact, source.size());
    }

    private void renderAppGridFromList(LinearLayout target, List<ResolveInfo> source, boolean compact, int limit) {
        if (limit <= 0) return;
        int count = Math.min(limit, source.size());
        int gridColumns = compact ? Math.min(columns, 5) : columns;
        for (int i = 0; i < count; i += gridColumns) {
            LinearLayout row = horizontal();
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(compact ? 90 : 96));
            rowParams.bottomMargin = dp(8);
            target.addView(row, rowParams);
            int end = Math.min(i + gridColumns, count);
            for (int j = i; j < end; j++) {
                final ResolveInfo info = source.get(j);
                LinearLayout card = vertical();
                card.setGravity(Gravity.CENTER);
                card.setPadding(dp(5), dp(5), dp(5), dp(5));
                card.setBackground(gradient(PANEL_ALT, PANEL, 0));
                card.setFocusable(true);
                card.setClickable(true);
                try {
                    ImageView icon = new ImageView(this);
                    icon.setImageDrawable(info.loadIcon(getPackageManager()));
                    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    card.addView(icon, new LinearLayout.LayoutParams(dp(compact ? 42 : 46), dp(compact ? 42 : 46)));
                } catch (Exception error) {
                    Log.w(TAG, "App icon could not be loaded", error);
                    IconView fallback = new IconView(this, "▦", BLUE);
                    card.addView(fallback, new LinearLayout.LayoutParams(dp(46), dp(46)));
                }
                TextView name = text(safeLabel(info), compact ? 9 : 10, WHITE, true);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(name, new LinearLayout.LayoutParams(-1, dp(25)));
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, -1, 1f);
                cardParams.rightMargin = dp(8);
                row.addView(card, cardParams);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) { launch(info); }
                });
                card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View view, boolean focused) {
                        view.setBackground(focused
                                ? gradient(PANEL_FOCUS, Color.rgb(9, 36, 62), BLUE)
                                : gradient(PANEL_ALT, PANEL, 0));
                    }
                });
            }
            for (int pad = end - i; pad < gridColumns; pad++) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }

    private void loadApps() {
        apps.clear();
        mediaApps.clear();
        PackageManager manager = getPackageManager();
        Set<String> seen = new HashSet<String>();
        queryApps(manager, Intent.CATEGORY_LAUNCHER, seen);
        queryApps(manager, "android.intent.category.LEANBACK_LAUNCHER", seen);
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo first, ResolveInfo second) {
                return safeLabel(first).compareToIgnoreCase(safeLabel(second));
            }
        });
        for (ResolveInfo app : apps) {
            String label = safeLabel(app).toLowerCase(Locale.US);
            String packageName = app.activityInfo.packageName.toLowerCase(Locale.US);
            if (containsAny(label, "video", "youtube", "netflix", "movie", "film", "media",
                    "music", "musica", "audio", "gallery", "galleria", "photo", "foto", "file")
                    || containsAny(packageName, "video", "youtube", "netflix", "media", "music",
                    "gallery", "photo", "file", "player")) {
                mediaApps.add(app);
            }
        }
        Log.i(TAG, "App scan: " + apps.size() + " apps; media=" + mediaApps.size());
    }

    private void queryApps(PackageManager manager, String category, Set<String> seen) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(category);
        List<ResolveInfo> found;
        try { found = manager.queryIntentActivities(query, 0); }
        catch (Exception error) {
            Log.w(TAG, "Unable to query launcher category " + category, error);
            return;
        }
        if (found == null) return;
        for (ResolveInfo item : found) {
            if (item == null || item.activityInfo == null) continue;
            String packageName = item.activityInfo.packageName;
            String activityName = item.activityInfo.name;
            if (packageName == null || activityName == null) continue;
            if (getPackageName().equals(packageName) || VENDOR_LAUNCHER.equals(packageName)) continue;
            String key = packageName + "/" + activityName;
            if (!seen.add(key)) continue;
            try {
                ApplicationInfo appInfo = manager.getApplicationInfo(packageName, 0);
                // Show all launcher-visible applications; vendor/system services without a launcher
                // activity are not enumerated and are never modified by this launcher.
                if (appInfo != null) apps.add(item);
            } catch (Exception error) {
                Log.w(TAG, "Skipping unresolved app " + packageName, error);
            }
        }
    }

    private boolean containsAny(String value, String... fragments) {
        for (String fragment : fragments) if (value.contains(fragment)) return true;
        return false;
    }

    private String safeLabel(ResolveInfo info) {
        try { return info.loadLabel(getPackageManager()).toString(); }
        catch (Exception error) {
            return info.activityInfo != null ? info.activityInfo.packageName : "Applicazione";
        }
    }

    private void launch(ResolveInfo info) {
        if (info == null || info.activityInfo == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.setComponent(new ComponentName(info.activityInfo.packageName, info.activityInfo.name));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception error) {
            Log.w(TAG, "Launch failed for " + info.activityInfo.packageName, error);
            // Deliberately no repeated unsupported-function toast; unavailable entries are skipped at scan time.
        }
    }

    private boolean canResolve(Intent intent) {
        try { return intent != null && intent.resolveActivity(getPackageManager()) != null; }
        catch (Exception error) {
            Log.d(TAG, "Intent resolution failed", error);
            return false;
        }
    }

    private void openIfAvailable(Intent intent) {
        if (!canResolve(intent)) return;
        try { startActivity(intent); }
        catch (Exception error) { Log.w(TAG, "System activity launch failed: " + intent.getAction(), error); }
    }

    private boolean isNetworkConnected() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            NetworkInfo info = manager.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception error) {
            Log.w(TAG, "Network status unavailable", error);
            return false;
        }
    }

    private String networkDetails() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo info = manager == null ? null : manager.getActiveNetworkInfo();
            if (info == null || !info.isConnected()) return "Nessuna rete attiva rilevata";
            String type = info.getTypeName() == null ? "Rete" : info.getTypeName();
            String subtype = info.getSubtypeName();
            return "Connessa tramite " + type + (subtype != null && subtype.length() > 0 ? " (" + subtype + ")" : "");
        } catch (Exception error) {
            return "Stato rete non disponibile";
        }
    }

    private String memoryInfo() {
        try {
            ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (manager == null) return "Non disponibile";
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            long total = Build.VERSION.SDK_INT >= 16 ? info.totalMem : -1;
            String totalText = total > 0 ? (total / 1024 / 1024) + " MB" : "non rilevata";
            return "Libera " + (info.availMem / 1024 / 1024) + " MB  /  Totale " + totalText;
        } catch (Exception error) {
            Log.w(TAG, "Memory read failed", error);
            return "Non disponibile";
        }
    }

    private String freeStorage() {
        try {
            File data = Environment.getDataDirectory();
            return (data.getUsableSpace() / 1024 / 1024) + " MB disponibili";
        } catch (Exception error) {
            Log.w(TAG, "Storage read failed", error);
            return "Non disponibile";
        }
    }

    private void showFallback(Throwable error) {
        try {
            LinearLayout fallback = vertical();
            fallback.setPadding(dp(28), dp(28), dp(28), dp(28));
            fallback.setBackgroundColor(BG);
            fallback.addView(text("MDS TV OS", 26, WHITE, true), new LinearLayout.LayoutParams(-1, dp(48)));
            fallback.addView(text("AVVIO NON RIUSCITO", 15, AMBER, true), new LinearLayout.LayoutParams(-1, dp(35)));
            TextView details = text(error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage()) +
                    "\n\nLogcat: MDSTVOS", 12, MUTED, false);
            details.setGravity(Gravity.TOP | Gravity.LEFT);
            fallback.addView(details, new LinearLayout.LayoutParams(-1, dp(95)));
            TextView androidSettings = text("APRI IMPOSTAZIONI ANDROID", 13, BLUE_LIGHT, true);
            androidSettings.setFocusable(true);
            androidSettings.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { openIfAvailable(new Intent(Settings.ACTION_SETTINGS)); }
            });
            fallback.addView(androidSettings, new LinearLayout.LayoutParams(-1, dp(55)));
            setContentView(fallback);
            androidSettings.requestFocus();
        } catch (Throwable fallbackError) {
            Log.e(TAG, "Fallback screen failed", fallbackError);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (page == PAGE_BROWSER && browserView != null && browserView.canGoBack()) {
                browserView.goBack();
                return true;
            }
            if (page != PAGE_HOME) {
                showPage(PAGE_HOME);
                return true;
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_INFO) {
            final String[] options = {"Home", "Applicazioni", "Media", "Browser", "Impostazioni", "Aggiornamenti", "Mirroring"};
            new android.app.AlertDialog.Builder(this)
                    .setTitle("MDS TV OS")
                    .setItems(options, new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface dialog, int which) {
                            showPage(which);
                        }
                    })
                    .setNegativeButton("Chiudi", null)
                    .show();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private class IconView extends View {
        private final String kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int iconColor;
        IconView(Context context, String glyph, int color) {
            super(context);
            kind = glyph == null ? "" : glyph;
            iconColor = color;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        void setIconColor(int color) { iconColor = color; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float unit = Math.min(w, h);
            float cx = w / 2f, cy = h / 2f, r = unit * 0.29f;
            paint.setColor(iconColor);
            paint.setStrokeWidth(Math.max(dp(1.7f), unit * 0.055f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            if ("⌂".equals(kind)) {
                Path path = new Path();
                path.moveTo(cx - r, cy); path.lineTo(cx, cy - r * 0.85f);
                path.lineTo(cx + r, cy); path.lineTo(cx + r * 0.78f, cy);
                path.lineTo(cx + r * 0.78f, cy + r * 0.78f);
                path.lineTo(cx + r * 0.22f, cy + r * 0.78f);
                path.lineTo(cx + r * 0.22f, cy + r * 0.18f);
                path.lineTo(cx - r * 0.22f, cy + r * 0.18f);
                path.lineTo(cx - r * 0.22f, cy + r * 0.78f);
                path.lineTo(cx - r * 0.78f, cy + r * 0.78f);
                path.lineTo(cx - r * 0.78f, cy); canvas.drawPath(path, paint);
            } else if ("▦".equals(kind)) {
                float d = r * 0.70f, gap = r * 0.30f;
                for (int row = -1; row <= 1; row += 2) for (int col = -1; col <= 1; col += 2) {
                    RectF box = new RectF(cx + col * (d / 2 + gap / 2) - d / 2,
                            cy + row * (d / 2 + gap / 2) - d / 2,
                            cx + col * (d / 2 + gap / 2) + d / 2,
                            cy + row * (d / 2 + gap / 2) + d / 2);
                    canvas.drawRoundRect(box, dp(3), dp(3), paint);
                }
            } else if ("▶".equals(kind)) {
                Path path = new Path(); path.moveTo(cx - r * 0.55f, cy - r);
                path.lineTo(cx + r, cy); path.lineTo(cx - r * 0.55f, cy + r); path.close();
                paint.setStyle(Paint.Style.FILL); canvas.drawPath(path, paint);
            } else if ("⚙".equals(kind)) {
                canvas.drawCircle(cx, cy, r * 0.75f, paint);
                canvas.drawCircle(cx, cy, r * 0.27f, paint);
                for (int i=0;i<8;i++) { double a=Math.PI*i/4; float x1=(float)(cx+Math.cos(a)*r*.82f), y1=(float)(cy+Math.sin(a)*r*.82f); float x2=(float)(cx+Math.cos(a)*r*1.12f), y2=(float)(cy+Math.sin(a)*r*1.12f); canvas.drawLine(x1,y1,x2,y2,paint); }
            } else if ("⌁".equals(kind)) {
                RectF arc = new RectF(cx-r, cy-r*.95f, cx+r, cy+r*.95f);
                canvas.drawArc(arc, 225, 90, false, paint);
                RectF arc2 = new RectF(cx-r*.62f, cy-r*.56f, cx+r*.62f, cy+r*.68f);
                canvas.drawArc(arc2, 225, 90, false, paint);
                paint.setStyle(Paint.Style.FILL); canvas.drawCircle(cx, cy+r*.52f, unit*.055f, paint);
            } else if ("◉".equals(kind)) {
                canvas.drawCircle(cx, cy, r, paint);
                RectF globe = new RectF(cx-r*.46f, cy-r, cx+r*.46f, cy+r);
                canvas.drawOval(globe, paint);
                canvas.drawLine(cx-r*.9f, cy, cx+r*.9f, cy, paint);
                canvas.drawArc(new RectF(cx-r, cy-r*.48f, cx+r, cy+r*.48f), 0, 360, false, paint);
            } else if ("◎".equals(kind)) {
                RectF screen = new RectF(cx-r, cy-r*.72f, cx+r, cy+r*.52f);
                canvas.drawRoundRect(screen, dp(4), dp(4), paint);
                canvas.drawLine(cx, cy+r*.52f, cx, cy+r*.88f, paint);
                canvas.drawLine(cx-r*.5f, cy+r*.88f, cx+r*.5f, cy+r*.88f, paint);
            } else if ("♫".equals(kind)) {
                Path path = new Path(); path.moveTo(cx+r*.2f,cy-r*.78f); path.lineTo(cx+r*.72f,cy-r*.92f); path.lineTo(cx+r*.72f,cy+r*.32f); canvas.drawPath(path,paint);
                canvas.drawLine(cx+r*.2f,cy-r*.78f,cx+r*.2f,cy+r*.15f,paint);
                canvas.drawCircle(cx-r*.14f,cy+r*.38f,r*.35f,paint); canvas.drawCircle(cx+r*.38f,cy+r*.18f,r*.35f,paint);
            } else if ("◷".equals(kind)) {
                canvas.drawCircle(cx,cy,r,paint); canvas.drawLine(cx,cy,cx,cy-r*.55f,paint); canvas.drawLine(cx,cy,cx+r*.5f,cy+r*.18f,paint);
            } else if ("▧".equals(kind)) {
                RectF frame = new RectF(cx-r, cy-r*.78f, cx+r, cy+r*.78f);
                canvas.drawRoundRect(frame, dp(4), dp(4), paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx+r*.45f, cy-r*.38f, r*.13f, paint);
                Path landscape = new Path();
                landscape.moveTo(cx-r*.78f, cy+r*.48f);
                landscape.lineTo(cx-r*.20f, cy-r*.10f);
                landscape.lineTo(cx+r*.12f, cy+r*.20f);
                landscape.lineTo(cx+r*.38f, cy-r*.04f);
                landscape.lineTo(cx+r*.82f, cy+r*.48f);
                landscape.close(); canvas.drawPath(landscape, paint);
            } else if ("▣".equals(kind)) {
                RectF screen = new RectF(cx-r, cy-r*.72f, cx+r, cy+r*.56f);
                canvas.drawRoundRect(screen, dp(3), dp(3), paint);
                canvas.drawLine(cx-r*.52f, cy+r*.88f, cx+r*.52f, cy+r*.88f, paint);
                canvas.drawLine(cx, cy+r*.56f, cx, cy+r*.88f, paint);
            } else if ("ⓘ".equals(kind)) {
                canvas.drawCircle(cx,cy,r,paint); canvas.drawCircle(cx,cy-r*.45f,unit*.035f,paint); canvas.drawLine(cx,cy-r*.18f,cx,cy+r*.55f,paint);
            } else if ("↓".equals(kind)) {
                canvas.drawLine(cx,cy-r,cx,cy+r*.42f,paint); canvas.drawLine(cx-r*.45f,cy,cx,cy+r*.48f,paint); canvas.drawLine(cx+r*.45f,cy,cx,cy+r*.48f,paint); canvas.drawLine(cx-r*.75f,cy+r*.86f,cx+r*.75f,cy+r*.86f,paint);
            } else if ("↻".equals(kind)) {
                RectF arc = new RectF(cx-r,cy-r,cx+r,cy+r); canvas.drawArc(arc,35,280,false,paint);
                canvas.drawLine(cx+r*.5f,cy-r*.92f,cx+r,cy-r*.92f,paint); canvas.drawLine(cx+r*.98f,cy-r*.92f,cx+r*.83f,cy-r*.4f,paint);
            } else if ("⇄".equals(kind)) {
                canvas.drawLine(cx-r,cy-r*.35f,cx+r,cy-r*.35f,paint); canvas.drawLine(cx+r*.6f,cy-r*.7f,cx+r,cy-r*.35f,paint); canvas.drawLine(cx+r*.6f,cy,cx+r,cy-r*.35f,paint);
                canvas.drawLine(cx+r,cy+r*.35f,cx-r,cy+r*.35f,paint); canvas.drawLine(cx-r*.6f,cy,cx-r,cy+r*.35f,paint); canvas.drawLine(cx-r*.6f,cy+r*.7f,cx-r,cy+r*.35f,paint);
            } else {
                canvas.drawCircle(cx,cy,r,paint);
            }
        }
    }

    private static class MirrorApp {
        final String packageName;
        final String label;
        final boolean systemApp;
        final int score;
        MirrorApp(String packageName, String label, boolean systemApp, int score) {
            this.packageName = packageName;
            this.label = label;
            this.systemApp = systemApp;
            this.score = score;
        }
    }

    private static class SettingAction {
        final String glyph;
        final String title;
        final String detail;
        final Intent intent;
        final int accent;
        SettingAction(String glyph, String title, String detail, Intent intent, int accent) {
            this.glyph = glyph;
            this.title = title;
            this.detail = detail;
            this.intent = intent;
            this.accent = accent;
        }
    }
}
