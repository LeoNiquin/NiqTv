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
import android.graphics.Color;
import android.widget.Toast;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import android.util.Base64;
import android.print.PrintManager;
import android.print.PrintDocumentAdapter;
import android.print.PrintAttributes;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
  private WebView webView;
  private TextToSpeech textToSpeech;
  private boolean pageLoaded = false;
  private boolean voiceReady = false;
  private boolean welcomeSpoken = false;

  @Override public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
    webView = new WebView(this);
    webView.setBackgroundColor(Color.rgb(18,18,18));
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(true);
    webView.addJavascriptInterface(new PhoneFiles(), "Android");
    textToSpeech = new TextToSpeech(this, this);
    webView.setWebViewClient(new WebViewClient() {
      @Override public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        pageLoaded = true;
        speakWelcomeIfReady();
      }
    });
    webView.loadUrl("file:///android_asset/index.html");
    setContentView(webView);
  }

  @Override public void onInit(int status) {
    if (status == TextToSpeech.SUCCESS && textToSpeech != null) {
      int result = textToSpeech.setLanguage(new Locale("es", "PE"));
      if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
        textToSpeech.setLanguage(new Locale("es", "ES"));
      }
      textToSpeech.setSpeechRate(0.92f);
      voiceReady = true;
      speakWelcomeIfReady();
    }
  }

  private void speakWelcomeIfReady() {
    if (!pageLoaded || !voiceReady || welcomeSpoken || isFinishing()) return;
    welcomeSpoken = true;
    if (Build.VERSION.SDK_INT >= 21) {
      textToSpeech.speak("Bienvenido a la aplicación de tu servidor Leo Niquin",
          TextToSpeech.QUEUE_FLUSH, null, "welcome_message");
    } else {
      textToSpeech.speak("Bienvenido a la aplicación de tu servidor Leo Niquin",
          TextToSpeech.QUEUE_FLUSH, null);
    }
  }

  private class PhoneFiles {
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

  @Override protected void onDestroy() {
    if (textToSpeech != null) {
      textToSpeech.stop();
      textToSpeech.shutdown();
      textToSpeech = null;
    }
    super.onDestroy();
  }

  @Override public void onBackPressed() {
    if (webView != null && webView.canGoBack()) webView.goBack();
    else super.onBackPressed();
  }
}