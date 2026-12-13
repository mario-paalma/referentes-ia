package com.mario.referentes;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Contenedor de la app: muestra index.html (descargado del repositorio y guardado en caché)
 * y ofrece al JavaScript un puente de red (Nativo.get) para leer feeds y JSON sin CORS.
 */
public class MainActivity extends Activity {
    private static final String RAW = "https://raw.githubusercontent.com/mario-paalma/referentes-ia/main/";
    private static final String BASE = "https://referentes.app/";
    private static final String MARK = "<!--referentes-app-->";

    private WebView web;
    private final ExecutorService pool = Executors.newFixedThreadPool(6);
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean started = false;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFFF6F6FB);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        web.addJavascriptInterface(new Puente(), "Nativo");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                abrirFuera(r.getUrl());
                return true;
            }
        });
        setContentView(web);

        String html = leerCache();
        if (html == null) html = leerAsset();
        mostrar(html);

        // Descarga la última interfaz; si cambió, se guarda y se aplica.
        pool.execute(() -> {
            try {
                String nuevo = descargar(RAW + "index.html?t=" + System.currentTimeMillis());
                if (nuevo.contains(MARK) && !nuevo.equals(leerCache())) {
                    guardarCache(nuevo);
                    main.post(() -> mostrar(nuevo));
                }
            } catch (Exception ignored) { }
        });
    }

    private void mostrar(String html) {
        web.loadDataWithBaseURL(BASE, html, "text/html", "utf-8", null);
        started = true;
    }

    private void abrirFuera(Uri u) {
        String sc = u.getScheme();
        if (!"https".equals(sc) && !"http".equals(sc)) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (started && web != null)
            web.evaluateJavascript("window.onResumeApp&&window.onResumeApp()", null);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        super.onDestroy();
    }

    class Puente {
        @JavascriptInterface
        public void get(final String url, final int id) {
            pool.execute(() -> {
                boolean ok;
                String body;
                try {
                    if (!url.startsWith("https://")) throw new Exception("solo https");
                    body = descargar(url);
                    ok = true;
                } catch (Exception e) {
                    body = "";
                    ok = false;
                }
                final String js = "window.onNativo&&window.onNativo(" + id + "," + ok + "," + JSONObject.quote(body) + ")";
                main.post(() -> web.evaluateJavascript(js, null));
            });
        }
    }

    private static String descargar(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "ReferentesIA/1.0 (Android)");
        c.setRequestProperty("Cache-Control", "no-cache");
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            return leer(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private static String leer(InputStream in) throws Exception {
        try (InputStream i = in; ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString(StandardCharsets.UTF_8.name());
        }
    }

    private File cache() { return new File(getFilesDir(), "index.html"); }

    private String leerCache() {
        try {
            String h = leer(new FileInputStream(cache()));
            return h.contains(MARK) ? h : null;
        } catch (Exception e) { return null; }
    }

    private void guardarCache(String h) {
        try (FileOutputStream o = new FileOutputStream(cache())) {
            o.write(h.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    private String leerAsset() {
        try { return leer(getAssets().open("index.html")); }
        catch (Exception e) { return "<html><body style='font-family:sans-serif;padding:24px'>Sin conexión. Abre la app de nuevo con internet.</body></html>"; }
    }
}
