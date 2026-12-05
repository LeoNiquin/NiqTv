package com.niq.controltrabajadores.consulta;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.util.Base64;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.Locale;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity {
  private WebView web;
  private TextToSpeech tts;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
    tts = new TextToSpeech(this, status -> {
      if (status == TextToSpeech.SUCCESS) {
        tts.setLanguage(new Locale("es", "PE"));
        tts.setSpeechRate(0.94f);
        if (Build.VERSION.SDK_INT >= 21 && tts.getVoices() != null) {
          for (Voice voice : tts.getVoices()) {
            String n = voice.getName().toLowerCase(Locale.ROOT);
            if (voice.getLocale().getLanguage().equals("es") && (n.contains("male") || n.contains("mascul") || n.contains("jorge") || n.contains("pablo") || n.contains("miguel") || n.contains("diego") || n.contains("raul") || n.contains("enrique"))) {
              tts.setVoice(voice);
              break;
            }
          }
        }
      }
    });
    web = new WebView(this);
    web.setBackgroundColor(Color.rgb(18,18,18));
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(true);
    web.addJavascriptInterface(new Bridge(), "Android");
    web.setWebViewClient(new WebViewClient());
    setContentView(web);
    web.loadUrl("file:///android_asset/index.html");
  }
  private class Bridge {
    @JavascriptInterface public void speak(String text) {
      if (tts == null || text == null) return;
      if (Build.VERSION.SDK_INT >= 21) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "worker_readout");
      else tts.speak(text, TextToSpeech.QUEUE_FLUSH, null);
    }
    @JavascriptInterface public void stopSpeech() { if (tts != null) tts.stop(); }
    @JavascriptInterface public void saveFile(String name, String mime, String encoded) {
      try {
        byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
        String safe = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues v = new ContentValues();
          v.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
          v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
          v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ConsultaTareos");
          v.put(MediaStore.MediaColumns.IS_PENDING, 1);
          Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
          if (uri == null) throw new Exception("No se pudo crear el archivo");
          try (OutputStream out = getContentResolver().openOutputStream(uri)) { out.write(bytes); }
          ContentValues done = new ContentValues(); done.put(MediaStore.MediaColumns.IS_PENDING, 0);
          getContentResolver().update(uri, done, null, null);
        } else {
          File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ConsultaTareos");
          dir.mkdirs();
          try (FileOutputStream out = new FileOutputStream(new File(dir, safe))) { out.write(bytes); }
        }
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "Archivo guardado en Descargas/ConsultaTareos", Toast.LENGTH_LONG).show());
      } catch (Exception e) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "Error al guardar: " + e.getMessage(), Toast.LENGTH_LONG).show());
      }
    }
  }
  @Override public void onBackPressed() {
    if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
  }
  @Override protected void onDestroy() {
    if (web != null) web.destroy();
    if (tts != null) { tts.stop(); tts.shutdown(); }
    super.onDestroy();
  }
}
