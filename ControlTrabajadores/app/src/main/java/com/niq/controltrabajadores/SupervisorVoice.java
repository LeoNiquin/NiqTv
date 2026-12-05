package com.niq.controltrabajadores;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.util.Locale;

final class SupervisorVoice {
    private final Context context;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile String pendingText = null;

    SupervisorVoice(Context context) {
        this.context = context.getApplicationContext();
        // Usa el motor configurado en Android; normalmente es Speech Services by Google.
        tts = new TextToSpeech(this.context, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("es", "PE"));
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED)
                    result = tts.setLanguage(new Locale("es", "ES"));
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED)
                    result = tts.setLanguage(new Locale("es", "MX"));
                ready = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED;
                String queued = pendingText;
                pendingText = null;
                if (ready && queued != null) speak(queued);
                else if (!ready) showError("Instala los datos de voz en español desde los ajustes de texto a voz del teléfono");
            } else showError("No se pudo iniciar el motor de voz de Android");
        });
    }

    void speak(String message) {
        if (message == null || message.trim().isEmpty()) return;
        if (!ready || tts == null) { pendingText = message; return; }
        try { tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice"); }
        catch (Exception e) { showError("No se pudo reproducir la voz del teléfono"); }
    }

    void stop() {
        pendingText = null;
        if (tts != null) tts.stop();
    }

    void release() {
        stop();
        if (tts != null) { tts.shutdown(); tts = null; }
        ready = false;
    }

    private void showError(String message) {
        new Handler(Looper.getMainLooper()).post(() ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show());
    }
}