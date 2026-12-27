package com.kalan.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String START_URL = "https://kalanbf.pages.dev/?v=22";
    private static final int REQ_FILE = 4101;
    private static final int REQ_PERMS = 4102;
    private static final int REQ_STARTUP_PERMS = 4103;
    private static final long LOAD_TIMEOUT_MS = 25000L;
    private static final int CREAM = Color.rgb(250, 249, 243);
    private static final int GREEN = Color.rgb(11, 107, 58);
    private static final int INK = Color.rgb(17, 34, 51);

    private WebView web;
    private ProgressBar progress;
    private View errorView;
    private TextView errorTitle;
    private TextView errorText;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingPermissionRequest;
    private boolean pageFinished = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable loadTimeout = new Runnable() {
        @Override
        public void run() {
            if (!pageFinished) {
                logError("delai de chargement depasse");
                showError("Le chargement prend trop de temps",
                        "La connexion est lente ou interrompue. Vérifiez votre réseau puis réessayez.");
            }
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(CREAM);

        web = new WebView(this);
        web.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(web);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)));
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        root.addView(progress);

        errorView = buildErrorView();
        root.addView(errorView);

        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                pageFinished = false;
                showLoading();
                handler.removeCallbacks(loadTimeout);
                handler.postDelayed(loadTimeout, LOAD_TIMEOUT_MS);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageFinished = true;
                handler.removeCallbacks(loadTimeout);
                hideLoading();
                hideError();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    pageFinished = true;
                    handler.removeCallbacks(loadTimeout);
                    hideLoading();
                    logError("erreur reseau");
                    showError("Pas de connexion",
                            "Kalan a besoin d'Internet pour lire vos cours et répondre. Vérifiez votre connexion puis réessayez.");
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                if (request != null && request.isForMainFrame() && errorResponse != null
                        && errorResponse.getStatusCode() >= 400) {
                    pageFinished = true;
                    handler.removeCallbacks(loadTimeout);
                    hideLoading();
                    logError("erreur http " + errorResponse.getStatusCode());
                    showError("Le service ne répond pas",
                            "Le serveur de Kalan a renvoyé une erreur (" + errorResponse.getStatusCode()
                                    + "). Réessayez dans un instant.");
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Le moteur d'affichage s'est arrêté (manque de mémoire le plus souvent).
                // On évite le plantage de l'application et on propose de recharger.
                if (view != null) {
                    ViewGroup parent = (ViewGroup) view.getParent();
                    if (parent != null) parent.removeView(view);
                    view.destroy();
                }
                web = null;
                pageFinished = true;
                handler.removeCallbacks(loadTimeout);
                hideLoading();
                logError("moteur d affichage arrete");
                showError("L'affichage s'est arrêté",
                        "Par manque de mémoire, l'écran de Kalan s'est arrêté. Touchez Réessayer pour le relancer.");
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                if (newProgress < 100) progress.setVisibility(View.VISIBLE);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                if (params != null) {
                    String[] accept = params.getAcceptTypes();
                    if (accept != null && accept.length > 0) {
                        List<String> types = new ArrayList<>();
                        for (String a : accept) {
                            if (a == null || a.trim().isEmpty()) continue;
                            String t = a.trim().toLowerCase();
                            if (t.startsWith(".")) {
                                if (t.equals(".pdf")) types.add("application/pdf");
                                else if (t.equals(".txt") || t.equals(".md") || t.equals(".csv")) types.add("text/*");
                                else if (t.equals(".mp3") || t.equals(".m4a") || t.equals(".wav") || t.equals(".ogg")) types.add("audio/*");
                                else if (t.equals(".jpg") || t.equals(".jpeg") || t.equals(".png") || t.equals(".webp")) types.add("image/*");
                                else types.add("*/*");
                            } else {
                                types.add(t);
                            }
                        }
                        if (!types.isEmpty()) {
                            if (types.size() == 1) intent.setType(types.get(0));
                            intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
                        }
                    }
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                }
                try {
                    startActivityForResult(Intent.createChooser(intent, "Choisir un fichier"), REQ_FILE);
                    return true;
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        grantWebPermission(request);
                    }
                });
            }
        });

        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        });

        web.clearCache(true);
        pageFinished = false;
        showLoading();
        handler.postDelayed(loadTimeout, LOAD_TIMEOUT_MS);
        web.loadUrl(START_URL);

        askStartupPermissions();
    }

    private int dp(int value) {
        float d = getResources().getDisplayMetrics().density;
        return Math.round(value * d);
    }

    private View buildErrorView() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(CREAM);
        int pad = dp(24);
        box.setPadding(pad, pad, pad, pad);
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        errorTitle = new TextView(this);
        errorTitle.setTextColor(GREEN);
        errorTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        errorTitle.setTypeface(Typeface.DEFAULT_BOLD);
        errorTitle.setGravity(Gravity.CENTER);
        box.addView(errorTitle);

        errorText = new TextView(this);
        errorText.setTextColor(INK);
        errorText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        errorText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(10);
        tp.bottomMargin = dp(22);
        errorText.setLayoutParams(tp);
        box.addView(errorText);

        Button retry = new Button(this);
        retry.setText("Réessayer");
        retry.setAllCaps(false);
        retry.setTextColor(Color.WHITE);
        retry.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        retry.setBackgroundColor(GREEN);
        retry.setPadding(dp(28), dp(14), dp(28), dp(14));
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                retryLoad();
            }
        });
        box.addView(retry);

        box.setVisibility(View.GONE);
        return box;
    }

    private void showLoading() {
        if (progress != null) {
            progress.setProgress(0);
            progress.setVisibility(View.VISIBLE);
        }
    }

    private void hideLoading() {
        if (progress != null) progress.setVisibility(View.GONE);
    }

    private void showError(String title, String message) {
        errorTitle.setText(title);
        errorText.setText(message);
        errorView.setVisibility(View.VISIBLE);
        if (web != null) web.setVisibility(View.GONE);
    }

    private void hideError() {
        if (errorView != null) errorView.setVisibility(View.GONE);
        if (web != null) web.setVisibility(View.VISIBLE);
    }

    private void retryLoad() {
        hideError();
        pageFinished = false;
        showLoading();
        handler.removeCallbacks(loadTimeout);
        handler.postDelayed(loadTimeout, LOAD_TIMEOUT_MS);
        if (web == null) {
            recreate();
            return;
        }
        web.loadUrl(START_URL);
    }

    private void logError(String context) {
        boolean debuggable = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debuggable) {
            // Aucune donnee personnelle dans ce journal, et rien du tout en version diffuse.
            Log.e("Kalan", "Erreur de chargement : " + context);
        }
    }

    private boolean handleUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null) return false;
        if (scheme.equals("http") || scheme.equals("https")) {
            if (host != null && (host.endsWith("pages.dev") || host.endsWith("workers.dev"))) {
                return false;
            }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception ignored) {
            }
            return true;
        }
        if (scheme.equals("tel")) {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL, uri));
            } catch (Exception ignored) {
            }
            return true;
        }
        if (scheme.equals("mailto") || scheme.equals("sms") || scheme.equals("whatsapp")) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception ignored) {
            }
            return true;
        }
        return false;
    }

    private void grantWebPermission(PermissionRequest request) {
        String[] resources = request.getResources();
        boolean needsCamera = false;
        boolean needsMic = false;
        for (String r : resources) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) needsCamera = true;
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) needsMic = true;
        }
        if (!needsCamera && !needsMic) {
            request.deny();
            return;
        }
        if (hasPerm(Manifest.permission.CAMERA) && hasPerm(Manifest.permission.RECORD_AUDIO)) {
            request.grant(resources);
        } else {
            pendingPermissionRequest = request;
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_PERMS);
        }
    }

    private boolean hasPerm(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void askStartupPermissions() {
        List<String> ask = new ArrayList<>();
        if (!hasPerm(Manifest.permission.CAMERA)) ask.add(Manifest.permission.CAMERA);
        if (!hasPerm(Manifest.permission.RECORD_AUDIO)) ask.add(Manifest.permission.RECORD_AUDIO);
        if (!ask.isEmpty()) {
            requestPermissions(ask.toArray(new String[0]), REQ_STARTUP_PERMS);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback == null) {
                super.onActivityResult(requestCode, resultCode, data);
                return;
            }
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    results = new Uri[n];
                    for (int i = 0; i < n; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS && pendingPermissionRequest != null) {
            boolean ok = true;
            for (int g : grantResults) {
                if (g != PackageManager.PERMISSION_GRANTED) ok = false;
            }
            try {
                if (ok) pendingPermissionRequest.grant(pendingPermissionRequest.getResources());
                else pendingPermissionRequest.deny();
            } catch (Exception ignored) {
            }
            pendingPermissionRequest = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) web.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(loadTimeout);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        if (errorView != null && errorView.getVisibility() != View.VISIBLE && web != null) {
            // un appui arrière sur l'accueil ne doit pas fermer l'application par erreur de chargement
        }
        super.onBackPressed();
    }
}
