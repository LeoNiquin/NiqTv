package com.niq.controltrabajadores;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.os.Environment;
import android.content.ContentValues;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.ValueCallback;
import android.content.Intent;
import android.graphics.Color;
import android.widget.Toast;
import android.util.Base64;
import android.print.PrintManager;
import android.print.PrintDocumentAdapter;
import android.print.PrintAttributes;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.Locale;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity {
  private WebView webView;
  private ValueCallback<Uri[]> filePathCallback;
  private static final int FILE_CHOOSER_REQUEST = 4102;
  private TextToSpeech textToSpeech;
  private boolean ttsReady = false;
  private String pendingSpeech = null;

  @Override public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
    textToSpeech = new TextToSpeech(this, status -> {
      if (status == TextToSpeech.SUCCESS) {
        int result = textToSpeech.setLanguage(new Locale("es", "PE"));
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
          result = textToSpeech.setLanguage(new Locale("es", "ES"));
        }
        // Prefer a high-quality Spanish voice, prioritizing local voices and Peru Spanish.
        if (Build.VERSION.SDK_INT >= 21 && textToSpeech.getVoices() != null) {
          Voice preferred = null;
          int bestScore = -1;
          for (Voice voice : textToSpeech.getVoices()) {
            if (!"es".equals(voice.getLocale().getLanguage())) continue;
            String name = voice.getName().toLowerCase(Locale.ROOT);
            int score = voice.getQuality();
            if (!voice.isNetworkConnectionRequired()) score += 10;
            if ("PE".equalsIgnoreCase(voice.getLocale().getCountry())) score += 4;
            if (name.contains("male") || name.contains("mascul") || name.contains("_m1")) score += 2;
            if (name.contains("neural") || name.contains("premium") || name.contains("enhanced")) score += 3;
            if (score > bestScore) { bestScore = score; preferred = voice; }
          }
          if (preferred != null) textToSpeech.setVoice(preferred);
        }
        // A slightly slower pace and natural pitch improve clarity for worksite announcements.
        textToSpeech.setSpeechRate(0.88f);
        textToSpeech.setPitch(0.96f);
        ttsReady = true;
        if (pendingSpeech != null) {
          String queued = pendingSpeech;
          pendingSpeech = null;
          textToSpeech.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice");
        }
      }
    });
    webView = new WebView(this);
    webView.setBackgroundColor(Color.rgb(18,18,18));
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(true);
    webView.addJavascriptInterface(new PhoneFiles(), "Android");
    webView.setWebViewClient(new WebViewClient());
    webView.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
        if (filePathCallback != null) filePathCallback.onReceiveValue(null);
        filePathCallback = callback;
        try {
          Intent intent = params.createIntent();
          startActivityForResult(intent, FILE_CHOOSER_REQUEST);
        } catch (Exception e) {
          filePathCallback = null;
          Toast.makeText(MainActivity.this, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show();
          return false;
        }
        return true;
      }
    });
    webView.loadUrl("file:///android_asset/index.html");
    setContentView(webView);
  }

  private class PhoneFiles {
    @JavascriptInterface
    public void speakText(String message) {
      if (message == null || message.trim().isEmpty()) return;
      runOnUiThread(() -> {
        if (ttsReady && textToSpeech != null) {
          if (Build.VERSION.SDK_INT >= 21) textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice");
          else textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null);
        } else {
          pendingSpeech = message;
        }
      });
    }

    @JavascriptInterface
    public void stopSpeech() {
      runOnUiThread(() -> {
        pendingSpeech = null;
        if (textToSpeech != null) textToSpeech.stop();
      });
    }

    @JavascriptInterface
    public void saveFile(String fileName, String mimeType, String encoded) {
      try {
        byte[] data = Base64.decode(encoded, Base64.DEFAULT);
        String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues values = new ContentValues();
          values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
          values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
          values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ControlTrabajadores");
          values.put(MediaStore.MediaColumns.IS_PENDING, 1);
          Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
          if (uri == null) throw new Exception("No se pudo crear el archivo");
          try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new Exception("No se pudo abrir el archivo");
            out.write(data);
          }
          ContentValues done = new ContentValues();
          done.put(MediaStore.MediaColumns.IS_PENDING, 0);
          getContentResolver().update(uri, done, null, null);
        } else {
          File folder = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ControlTrabajadores");
          if (!folder.exists()) folder.mkdirs();
          try (FileOutputStream out = new FileOutputStream(new File(folder, safeName))) { out.write(data); }
        }
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "Archivo guardado en Descargas/ControlTrabajadores", Toast.LENGTH_LONG).show());
      } catch (Exception e) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "No se pudo guardar el archivo: " + e.getMessage(), Toast.LENGTH_LONG).show());
      }
    }

    @JavascriptInterface
    public void printPdf() {
      runOnUiThread(() -> {
        try {
          PrintManager manager = (PrintManager) getSystemService(PRINT_SERVICE);
          PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter("Reporte-Control-Trabajadores");
          PrintAttributes attributes = new PrintAttributes.Builder()
              .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
              .setResolution(new PrintAttributes.Resolution("pdf", "PDF", 300, 300))
              .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
              .build();
          manager.print("Reporte-Control-Trabajadores", adapter, attributes);
        } catch (Exception e) {
          Toast.makeText(MainActivity.this, "No se pudo abrir la impresión PDF", Toast.LENGTH_LONG).show();
        }
      });
    }
  }


  @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
      Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
      filePathCallback.onReceiveValue(results);
      filePathCallback = null;
    }
  }

  @Override protected void onDestroy() {
    if (textToSpeech != null) { textToSpeech.stop(); textToSpeech.shutdown(); }
    if (webView != null) webView.destroy();
    super.onDestroy();
  }

  @Override public void onBackPressed() {
    if (webView != null && webView.canGoBack()) webView.goBack();
    else super.onBackPressed();
  }
}