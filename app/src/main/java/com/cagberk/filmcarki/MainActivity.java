package com.cagberk.filmcarki;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.JSONObject;
import org.json.JSONTokener;

/** ui: arayüz. web: Letterboxd sayfalarını okuyan görünmez tarayıcı. */
public class MainActivity extends Activity {
    private static final String BASE = "https://letterboxd.com";
    private WebView ui, web;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int job = 0;

    private static final String LIST_JS =
        "(function(n){var f=[],s={};document.querySelectorAll('[data-item-slug],[data-film-slug]').forEach(function(e){"
      + "var g=e.getAttribute('data-item-slug')||e.getAttribute('data-film-slug');if(!g||s[g])return;s[g]=1;"
      + "var i=e.querySelector('img');f.push({slug:g,name:e.getAttribute('data-item-name')||(i&&i.alt)||g});});"
      + "if(!f.length)return null;return JSON.stringify({films:f,next:!!document.querySelector('a[href$=\"/watchlist/page/'+(n+1)+'/\"]')});})";

    private static final String FILM_JS =
        "(function(){var e=document.querySelector('script[type=\"application/ld+json\"]');if(!e)return null;"
      + "var d=JSON.parse(e.textContent.match(/\\{[\\s\\S]*\\}/)[0]);"
      + "function names(a){return [].concat(a||[]).map(function(x){return x.name||x}).join(', ')}"
      + "var m=function(q){var x=document.querySelector(q);return x?x.content:''};"
      + "return JSON.stringify({poster:d.image||'',rating:d.aggregateRating?d.aggregateRating.ratingValue:null,"
      + "votes:d.aggregateRating?d.aggregateRating.ratingCount:0,director:names(d.director),genre:names(d.genre),"
      + "cast:[].concat(d.actors||[]).slice(0,4).map(function(x){return x.name}).join(', '),"
      + "year:((d.releasedEvent||[])[0]||{}).startDate||'',about:m('meta[property=\"og:description\"]')});})()";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new WebView(this);
        web = new WebView(this);
        for (WebView w : new WebView[]{ui, web}) {
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setDomStorageEnabled(true);
        }
        web.getSettings().setBlockNetworkImage(true);
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("about:blank");
        web.setVisibility(View.INVISIBLE);
        ui.addJavascriptInterface(new Bridge(), "Android");

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.addView(web);
        root.addView(ui);
        setContentView(root);
        ui.loadUrl("file:///android_asset/index.html");
    }

    /** Sayfayı açar, veri görünene kadar saniyede bir dener (en fazla 20 sn). */
    private void read(String url, String js, String callback, String key) {
        final int id = ++job;
        web.stopLoading();
        // Eski sayfa işaretlenir ki yenisi gelmeden onun verisi okunmasın.
        web.evaluateJavascript("window.__eski=1", v -> {
            if (id != job) return;
            web.loadUrl(url);
            poll(id, "(window.__eski||document.readyState==='loading')?null:" + js, callback, key, 0);
        });
    }

    private void poll(int id, String js, String callback, String key, int tries) {
        handler.postDelayed(() -> {
            if (id != job) return;
            web.evaluateJavascript(js, value -> {
                if (id != job) return;
                String result = null;
                try {
                    Object o = new JSONTokener(value).nextValue();
                    if (o instanceof String) result = (String) o;
                } catch (Exception ignored) { }
                if (result == null && tries < 20) { poll(id, js, callback, key, tries + 1); return; }
                ui.evaluateJavascript(callback + "(" + JSONObject.quote(key) + ","
                        + (result == null ? "null" : result) + ")", null);
            });
        }, 1000);
    }

    private class Bridge {
        @JavascriptInterface public void page(int n) {
            runOnUiThread(() -> read(BASE + "/cagberkk/watchlist/page/" + n + "/",
                    LIST_JS + "(" + n + ")", "onPage", String.valueOf(n)));
        }
        @JavascriptInterface public void film(String slug) {
            runOnUiThread(() -> read(BASE + "/film/" + slug + "/", FILM_JS, "onFilm", slug));
        }
        @JavascriptInterface public void open(String slug) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BASE + "/film/" + slug + "/")));
        }
    }

    @Override protected void onDestroy() {
        job++;
        ui.destroy();
        web.destroy();
        super.onDestroy();
    }
}
