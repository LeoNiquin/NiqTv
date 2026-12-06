package com.niq.controltrabajadores;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

final class SupervisorVoice {
    private final Context context;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile String pendingText = null;

    SupervisorVoice(Context context) {
        this.context = context.getApplicationContext();
    }

    // Recrea el motor al regresar a la app para recoger los ajustes de voz de Android.
    void refresh() {
        stop();
        if (tts != null) { tts.shutdown(); tts = null; }
        ready = false;
        tts = new TextToSpeech(context, status -> {
            if (status == TextToSpeech.SUCCESS) {
                // Aplicar explícitamente la voz que Android tiene seleccionada como predeterminada.
                if (android.os.Build.VERSION.SDK_INT >= 21) {
                    android.speech.tts.Voice defaultVoice = tts.getDefaultVoice();
                    if (defaultVoice != null) tts.setVoice(defaultVoice);
                }
                ready = true;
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