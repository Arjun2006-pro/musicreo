package com.reomusic.rust;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.LruCache;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/**
 * Platform transport and rendering surface. Only the bundled document receives a private message
 * channel. Frames have no Android JavaScript interface.
 */
public final class DiscoverActivity extends Activity {
  private static final String BASE = "https://com.reomusic.rust/";
  private static final String HOST = "https://music.youtube.com";
  private static final ExecutorService STATE = Executors.newSingleThreadExecutor();
  private final ExecutorService requests = Executors.newFixedThreadPool(3);
  private WebView view;
  private WebMessagePort channel;
  private boolean active;
  private final LruCache<String, String> pages =
      new LruCache<>(3 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, String value) {
          return value.length() * 2;
        }
      };

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    FrameLayout root = new FrameLayout(this);
    view = new WebView(this);
    root.addView(view);
    view.setBackgroundColor(0xff140f0d);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      root.setOnApplyWindowInsetsListener(
          (v, insets) -> {
            var i =
                insets.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
          });
    }
    setContentView(root);
    WebSettings config = view.getSettings();
    config.setAllowContentAccess(false);
    config.setAllowFileAccess(false);
    config.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    config.setJavaScriptEnabled(true);
    config.setDomStorageEnabled(true);
    // The player is created only by a user selecting a track.
    config.setMediaPlaybackRequiresUserGesture(false);
    view.setWebChromeClient(new WebChromeClient());
    view.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
            if (!request.isForMainFrame()) return !"https".equals(request.getUrl().getScheme());
            if (request.hasGesture()) external(request.getUrl());
            return true;
          }

          @Override
          public void onPageFinished(WebView w, String url) {
            if (!BASE.equals(url) || channel != null || isDestroyed()) return;
            WebMessagePort[] pair = w.createWebMessageChannel();
            channel = pair[0];
            channel.setWebMessageCallback(
                new WebMessagePort.WebMessageCallback() {
                  @Override
                  public void onMessage(WebMessagePort p, WebMessage m) {
                    receive(m.getData());
                  }
                });
            w.postWebMessage(
                new WebMessage("ready", new WebMessagePort[] {pair[1]}), Uri.parse(BASE));
          }
        });
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack);
    try {
      String doc =
          asset("index.html")
              .replace("/*THEME*/", asset("theme.css"))
              .replace("/*CLIENT*/", asset("client.js"));
      view.loadDataWithBaseURL(BASE, doc, "text/html", "UTF-8", BASE);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private String asset(String file) throws IOException {
    try (InputStream in = getAssets().open(file)) {
      return read(in, 512 * 1024);
    }
  }

  private static String read(InputStream stream, int max) throws IOException {
    byte[] buf = new byte[16384];
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int n;
    while ((n = stream.read(buf)) != -1) {
      if (out.size() + n > max) throw new IOException("Response too large");
      out.write(buf, 0, n);
    }
    return out.toString("UTF-8");
  }

  private void external(Uri u) {
    if (!"https".equals(u.getScheme())) return;
    String h = u.getHost();
    if (!"www.youtube.com".equals(h) && !"music.youtube.com".equals(h) && !"youtube.com".equals(h))
      return;
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, u));
    } catch (android.content.ActivityNotFoundException ignored) {
    }
  }

  private void receive(String data) {
    if (data == null || data.length() > 2 * 1024 * 1024) return;
    try {
      JSONObject msg = new JSONObject(data);
      int seq = msg.getInt("seq");
      JSONObject arg = msg.getJSONObject("arg");
      String op = msg.getString("method");
      switch (op) {
        case "page":
          requests.execute(
              () -> {
                try {
                  reply(seq, page(arg));
                } catch (Exception ex) {
                  reply(seq, "{\"error\":\"network\"}");
                }
              });
          return;
        case "state":
          if ("init".equals(arg.optString("op")))
            arg.put("file", new File(getFilesDir(), "online.json").getPath());
          STATE.execute(() -> reply(seq, Core.call("online", arg.toString())));
          return;
        case "local":
          if (active) startActivity(new Intent(this, MainActivity.class));
          break;
        case "external":
          if (active) external(Uri.parse(arg.getString("url")));
          break;
        case "share":
          {
            String id = arg.getString("id");
            if (active && id.matches("[A-Za-z0-9_-]{11}")) {
              Intent i =
                  new Intent(Intent.ACTION_SEND)
                      .setType("text/plain")
                      .putExtra(Intent.EXTRA_TEXT, HOST + "/watch?v=" + id);
              startActivity(Intent.createChooser(i, null));
            }
            break;
          }
        default:
          return;
      }
      reply(seq, "{}");
    } catch (Exception ignored) {
      /* Reject malformed envelopes. */
    }
  }

  private void reply(int seq, String payload) {
    runOnUiThread(
        () -> {
          if (channel != null)
            channel.postMessage(new WebMessage("{\"seq\":" + seq + ",\"data\":" + payload + "}"));
        });
  }

  private String page(JSONObject args) throws Exception {
    Locale locale = getResources().getConfiguration().getLocales().get(0);
    JSONObject plan =
        Core.event(
            "catalog.plan",
            new JSONObject()
                .put("date", LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE))
                .put("hl", locale.getLanguage())
                .put("gl", locale.getCountry())
                .put("route", args.getJSONObject("route"))
                .toString());
    String endpoint = plan.getString("endpoint");
    if (!endpoint.equals("browse") && !endpoint.equals("search") && !endpoint.equals("next"))
      throw new IOException();
    String body = plan.getJSONObject("body").toString(), key = endpoint + body;
    if (!args.optBoolean("refresh")) {
      String hit = pages.get(key);
      if (hit != null) return hit;
    }
    HttpsURLConnection c =
        (HttpsURLConnection)
            new URL(HOST + "/youtubei/v1/" + endpoint + "?prettyPrint=false").openConnection();
    try {
      c.setInstanceFollowRedirects(false);
      c.setRequestMethod("POST");
      c.setDoOutput(true);
      c.setConnectTimeout(9000);
      c.setReadTimeout(14500);
      c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
      c.setRequestProperty("Origin", HOST);
      c.setRequestProperty("Accept-Language", locale.toLanguageTag());
      try (OutputStream os = c.getOutputStream()) {
        os.write(body.getBytes(StandardCharsets.UTF_8));
      }
      if (c.getResponseCode() != 200) throw new IOException();
      String result;
      try (InputStream in = c.getInputStream()) {
        result = Core.call("catalog.parse", read(in, 10 * 1024 * 1024));
      }
      if (result == null) throw new IOException();
      if (!result.startsWith("{\"error\"")) pages.put(key, result);
      return result;
    } finally {
      c.disconnect();
    }
  }

  private void goBack() {
    view.evaluateJavascript(
        "window.reoBack ? window.reoBack() : false",
        s -> {
          if (!"true".equals(s)) moveTaskToBack(true);
        });
  }

  @Override
  public void onBackPressed() {
    goBack();
  }

  @Override
  protected void onResume() {
    super.onResume();
    active = true;
    view.onResume();
    view.evaluateJavascript("window.reoResume && window.reoResume()", null);
  }

  @Override
  protected void onPause() {
    active = false;
    view.evaluateJavascript("window.reoPause && window.reoPause()", null);
    view.onPause();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    if (channel != null) channel.close();
    channel = null;
    requests.shutdownNow();
    view.destroy();
    super.onDestroy();
  }
}
