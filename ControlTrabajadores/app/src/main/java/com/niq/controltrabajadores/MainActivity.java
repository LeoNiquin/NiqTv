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
import android.media.MediaPlayer;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.Locale;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.content.SharedPreferences;

public class MainActivity extends Activity {
  private WebView webView;
  private ValueCallback<Uri[]> filePathCallback;
  private static final int FILE_CHOOSER_REQUEST = 4102;
  private TextToSpeech textToSpeech;
  private boolean ttsReady = false;
  private String pendingSpeech = null;
  private MediaPlayer fishPlayer;

  @Override public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().setStatusBarColor(Color.rgb(18,18,18));
    getWindow().setNavigationBarColor(Color.rgb(18,18,18));
    textToSpeech = new TextToSpeech(this, status -> {
      if (status == TextToSpeech.SUCCESS) {
        int result = textToSpeech.setLanguage(new Locale("es", "PE"));
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) result = textToSpeech.setLanguage(new Locale("es", "ES"));
        if (Build.VERSION.SDK_INT >= 21 && textToSpeech.getVoices() != null) {
          Voice preferred = null; int bestScore = -1;
          for (Voice voice : textToSpeech.getVoices()) {
            if (!"es".equals(voice.getLocale().getLanguage())) continue;
            String name = voice.getName().toLowerCase(Locale.ROOT); int score = voice.getQuality();
            if (!voice.isNetworkConnectionRequired()) score += 10;
            if ("PE".equalsIgnoreCase(voice.getLocale().getCountry())) score += 4;
            if (name.contains("male") || name.contains("mascul") || name.contains("_m1")) score += 2;
            if (name.contains("neural") || name.contains("premium") || name.contains("enhanced")) score += 3;
            if (score > bestScore) { bestScore = score; preferred = voice; }
          }
          if (preferred != null) textToSpeech.setVoice(preferred);
        }
        textToSpeech.setSpeechRate(0.88f); textToSpeech.setPitch(0.96f); ttsReady = true;
        if (pendingSpeech != null) { String queued = pendingSpeech; pendingSpeech = null; textToSpeech.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice"); }
      }
    });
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
    webView.loadUrl("file:///android_asset/index.html"); setContentView(webView);
  }

  private SecretKey fishEncryptionKey() throws Exception {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
    if (ks.containsAlias("ct_fish_api_key")) return ((KeyStore.SecretKeyEntry)ks.getEntry("ct_fish_api_key", null)).getSecretKey();
    KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    kg.init(new KeyGenParameterSpec.Builder("ct_fish_api_key", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
    return kg.generateKey();
  }
  private boolean storeFishKey(String key) {
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, fishEncryptionKey());
      byte[] encrypted = c.doFinal(key.getBytes(StandardCharsets.UTF_8));
      String iv = Base64.encodeToString(c.getIV(), Base64.NO_WRAP), data = Base64.encodeToString(encrypted, Base64.NO_WRAP);
      getSharedPreferences("fish_secure", MODE_PRIVATE).edit().putString("iv", iv).putString("data", data).apply(); return true;
    } catch (Exception e) { return false; }
  }
  private String readFishKey() {
    try {
      SharedPreferences p = getSharedPreferences("fish_secure", MODE_PRIVATE); String iv=p.getString("iv", null), data=p.getString("data", null);
      if (iv==null || data==null) return null;
      Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, fishEncryptionKey(), new GCMParameterSpec(128, Base64.decode(iv, Base64.DEFAULT)));
      return new String(c.doFinal(Base64.decode(data, Base64.DEFAULT)), StandardCharsets.UTF_8);
    } catch (Exception e) { return null; }
  }
  private void jsCallback(String fn, String value) {
    if (webView == null) return;
    String quoted=JSONObject.quote(value == null ? "" : value);
    runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(fn+"("+quoted+")", null); });
  }
  private String apiRequest(String method, String path, JSONObject body) throws Exception {
    String key=readFishKey(); if (key==null || key.isEmpty()) throw new Exception("Guarda primero tu API Key.");
    HttpURLConnection c=(HttpURLConnection)new URL("https://api.fish.audio"+path).openConnection();
    c.setRequestMethod(method); c.setConnectTimeout(20000); c.setReadTimeout(90000);
    c.setRequestProperty("Authorization","Bearer "+key); c.setRequestProperty("Accept","application/json");
    if (body!=null) { c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json"); c.setRequestProperty("model","s2.1-pro-free"); try(OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(StandardCharsets.UTF_8));} }
    int code=c.getResponseCode(); InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
    ByteArrayOutputStream out=new ByteArrayOutputStream(); if(in!=null){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);in.close();}
    byte[] response=out.toByteArray(); if(code<200||code>=300){String message=new String(response,StandardCharsets.UTF_8);try{message=new JSONObject(message).optString("message",message);}catch(Exception ignored){}throw new Exception("HTTP "+code+": "+message);}
    c.disconnect(); return new String(response,StandardCharsets.UTF_8);
  }

  private class PhoneFiles {
    @JavascriptInterface public void speakText(String message) {
      if (message == null || message.trim().isEmpty()) return;
      runOnUiThread(() -> { if (ttsReady && textToSpeech != null) { if (Build.VERSION.SDK_INT >= 21) textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice"); else textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null); } else pendingSpeech = message; });
    }
    @JavascriptInterface public void stopSpeech() {
      runOnUiThread(() -> { pendingSpeech=null; if(textToSpeech!=null)textToSpeech.stop(); if(fishPlayer!=null){fishPlayer.stop();fishPlayer.release();fishPlayer=null;} });
    }
    @JavascriptInterface public boolean saveFishApiKey(String key) { return key!=null && key.trim().length()>12 && storeFishKey(key.trim()); }
    @JavascriptInterface public void clearFishApiKey() { getSharedPreferences("fish_secure",MODE_PRIVATE).edit().clear().apply(); runOnUiThread(()->{if(fishPlayer!=null){fishPlayer.release();fishPlayer=null;}}); }
    @JavascriptInterface public void listFishVoices() {
      new Thread(() -> { try { String json=apiRequest("GET","/model?page_size=100&page_number=1&self=true",null); jsCallback("onFishVoices",json); } catch(Exception e){jsCallback("onFishError",e.getMessage());} }).start();
    }
    @JavascriptInterface public void fishSpeakText(String message) {
      if(message==null||message.trim().isEmpty())return;
      new Thread(() -> {
        try {
          String voiceId=getSharedPreferences("fish_secure",MODE_PRIVATE).getString("selected_voice","");
          if(voiceId.isEmpty()) throw new Exception("Selecciona una voz de Fish Audio.");
          JSONObject payload=new JSONObject(); payload.put("text",message); payload.put("reference_id",voiceId); payload.put("format","mp3"); payload.put("prosody",new JSONObject().put("speed",0.96)); payload.put("language","es");
          String key=readFishKey(); if(key==null)throw new Exception("API Key no disponible.");
          HttpURLConnection c=(HttpURLConnection)new URL("https://api.fish.audio/v1/tts").openConnection();
          c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(90000); c.setDoOutput(true);
          c.setRequestProperty("Authorization","Bearer "+key); c.setRequestProperty("Content-Type","application/json"); c.setRequestProperty("model","s2.1-pro-free");
          try(OutputStream o=c.getOutputStream()){o.write(payload.toString().getBytes(StandardCharsets.UTF_8));}
          int code=c.getResponseCode(); if(code<200||code>=300){InputStream err=c.getErrorStream();ByteArrayOutputStream b=new ByteArrayOutputStream();if(err!=null){byte[] buf=new byte[4096];int n;while((n=err.read(buf))!=-1)b.write(buf,0,n);}String msg=b.toString("UTF-8");try{msg=new JSONObject(msg).optString("message",msg);}catch(Exception ignored){}throw new Exception("Fish Audio HTTP "+code+": "+msg);}
          File audio=File.createTempFile("fish_voice_",".mp3",getCacheDir());
          try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(audio)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
          c.disconnect();
          runOnUiThread(() -> { try { if(fishPlayer!=null){fishPlayer.release();fishPlayer=null;} fishPlayer=new MediaPlayer(); fishPlayer.setDataSource(audio.getAbsolutePath()); fishPlayer.setOnCompletionListener(mp->{mp.release();fishPlayer=null;audio.delete();}); fishPlayer.setOnErrorListener((mp,what,extra)->{mp.release();fishPlayer=null;audio.delete();return true;}); fishPlayer.prepare(); fishPlayer.start(); } catch(Exception e){audio.delete();speakText(message);} });
        } catch(Exception e) { runOnUiThread(() -> { Toast.makeText(MainActivity.this,"Fish Audio no disponible; se usará la voz del teléfono.",Toast.LENGTH_SHORT).show(); speakText(message); }); }
      }).start();
    }
    @JavascriptInterface public void saveFishVoice(String voiceId) { if(voiceId!=null)getSharedPreferences("fish_secure",MODE_PRIVATE).edit().putString("selected_voice",voiceId).apply(); }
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
  @Override protected void onDestroy(){if(textToSpeech!=null){textToSpeech.stop();textToSpeech.shutdown();}if(fishPlayer!=null){fishPlayer.release();fishPlayer=null;}if(webView!=null)webView.destroy();super.onDestroy();}
  @Override public void onBackPressed(){if(webView!=null&&webView.canGoBack())webView.goBack();else super.onBackPressed();}
}