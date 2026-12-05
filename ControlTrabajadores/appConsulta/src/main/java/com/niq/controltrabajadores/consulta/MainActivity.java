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
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity {
  private WebView web;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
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
    super.onDestroy();
  }
}
