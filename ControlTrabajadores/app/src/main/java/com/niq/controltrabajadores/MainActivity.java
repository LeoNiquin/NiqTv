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
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.util.Base64;
import android.print.PrintManager;
import android.print.PrintDocumentAdapter;
import android.print.PrintAttributes;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.Locale;
import java.io.File;
import java.io.OutputStream;
import java.io.FileOutputStream;

import com.google.android.libraries.ads.mobile.sdk.MobileAds;
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig;
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize;
import com.google.android.libraries.ads.mobile.sdk.banner.AdView;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;

import androidx.annotation.NonNull;

public class MainActivity extends Activity {
  private WebView webView;
  private ValueCallback<Uri[]> filePathCallback;
  private static final int FILE_CHOOSER_REQUEST = 4102;
  private SupervisorVoice supervisorVoice;
  private AdView bannerAdView;

  // Google-provided demo banner ID. Replace with your own AdMob banner unit ID after approval.
  private static final String TEST_BANNER_ID = "ca-app-pub-3940256099942544/9214589741";
  private static final String TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713";

  @Override public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
    supervisorVoice = new SupervisorVoice(getApplicationContext());
    webView = new WebView(this); webView.setBackgroundColor(Color.rgb(18,18,18));
    WebSettings settings = webView.getSettings(); settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true); settings.setAllowFileAccess(true);
    webView.addJavascriptInterface(new PhoneFiles(), "Android");
    webView.setWebViewClient(new WebViewClient());
    webView.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
        if (filePathCallback != null) filePathCallback.onReceiveValue(null); filePathCallback = callback;
        try { startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST); }
        catch (Exception e) { filePathCallback = null; Toast.makeText(MainActivity.this, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show(); return false; }
        return true;
      }
    });

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Color.rgb(18,18,18));
    root.addView(webView, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

    FrameLayout adContainer = new FrameLayout(this);
    adContainer.setBackgroundColor(Color.rgb(18,18,18));
    adContainer.setVisibility(View.GONE);
    root.addView(adContainer, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

    webView.loadUrl("file:///android_asset/index.html");
    setContentView(root);
    initializeAdMob(adContainer);
  }

  private void initializeAdMob(FrameLayout adContainer) {
    new Thread(() -> MobileAds.initialize(
        this,
        new InitializationConfig.Builder(TEST_APP_ID).build(),
        initializationStatus -> runOnUiThread(() -> loadTestBanner(adContainer))
    )).start();
  }

  private void loadTestBanner(FrameLayout adContainer) {
    if (isFinishing() || isDestroyed()) return;
    bannerAdView = new AdView(this);
    int widthDp = (int) (getResources().getDisplayMetrics().widthPixels
        / getResources().getDisplayMetrics().density);
    AdSize adSize = AdSize.getLargeAnchoredAdaptiveBannerAdSize(this, widthDp);
    BannerAdRequest request = new BannerAdRequest.Builder(TEST_BANNER_ID, adSize).build();
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.CENTER);
    adContainer.addView(bannerAdView, params);
    bannerAdView.loadAd(request, new AdLoadCallback<BannerAd>() {
      @Override public void onAdLoaded(@NonNull BannerAd bannerAd) {
        if (!isFinishing() && !isDestroyed()) adContainer.setVisibility(View.VISIBLE);
      }
      @Override public void onAdFailedToLoad(@NonNull LoadAdError error) {
        android.util.Log.w("ControlTrabajadoresAds", "No se pudo cargar el banner de prueba: " + error);
        adContainer.setVisibility(View.GONE);
      }
    });
  }

  private class PhoneFiles {
    @JavascriptInterface public void speakText(String message) {
      if (message == null || message.trim().isEmpty()) return;
      supervisorVoice.speak(message);
    }
    @JavascriptInterface public void stopSpeech() {
      supervisorVoice.stop();
    }
    @JavascriptInterface public void saveFile(String fileName,String mimeType,String encoded) {
      try {
        byte[] data=Base64.decode(encoded,Base64.DEFAULT); String safeName=fileName.replaceAll("[^a-zA-Z0-9._-]","_");
        if(Build.VERSION.SDK_INT>=29){ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,safeName);values.put(MediaStore.MediaColumns.MIME_TYPE,mimeType);values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/ControlTrabajadores");values.put(MediaStore.MediaColumns.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new Exception("No se pudo crear el archivo");try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new Exception("No se pudo abrir el archivo");out.write(data);}ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);getContentResolver().update(uri,done,null,null);}
        else{File folder=new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"ControlTrabajadores");if(!folder.exists())folder.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(folder,safeName))){out.write(data);}}
        runOnUiThread(()->Toast.makeText(MainActivity.this,"Archivo guardado en Descargas/ControlTrabajadores",Toast.LENGTH_LONG).show());
      }catch(Exception e){runOnUiThread(()->Toast.makeText(MainActivity.this,"No se pudo guardar el archivo: "+e.getMessage(),Toast.LENGTH_LONG).show());}
    }
    @JavascriptInterface public void printPdf(){runOnUiThread(()->{try{PrintManager manager=(PrintManager)getSystemService(PRINT_SERVICE);PrintDocumentAdapter adapter=webView.createPrintDocumentAdapter("Reporte-Control-Trabajadores");PrintAttributes attributes=new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setResolution(new PrintAttributes.Resolution("pdf","PDF",300,300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build();manager.print("Reporte-Control-Trabajadores",adapter,attributes);}catch(Exception e){Toast.makeText(MainActivity.this,"No se pudo abrir la impresión PDF",Toast.LENGTH_LONG).show();}});}
  }

  @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode==FILE_CHOOSER_REQUEST&&filePathCallback!=null){Uri[] results=WebChromeClient.FileChooserParams.parseResult(resultCode,data);filePathCallback.onReceiveValue(results);filePathCallback=null;}}
  @Override protected void onResume(){super.onResume();if(supervisorVoice!=null)supervisorVoice.refresh();}
  @Override protected void onDestroy(){if(bannerAdView!=null){bannerAdView.destroy();bannerAdView=null;}if(supervisorVoice!=null){supervisorVoice.stop();supervisorVoice.release();}if(webView!=null)webView.destroy();super.onDestroy();}
  @Override public void onBackPressed(){if(webView!=null&&webView.canGoBack())webView.goBack();else super.onBackPressed();}
}
