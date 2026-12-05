package com.niq.controltrabajadores;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.util.Locale;
import java.util.Set;

final class SupervisorVoice {
    private final Context context;
    private TextToSpeech tts;
    private boolean ready = false;
    private String pendingText = null;

    SupervisorVoice(Context context) {
        this.context = context.getApplicationContext();
        try {
            // Preferir el motor Google del teléfono; si no está instalado, usar el motor predeterminado.
            tts = new TextToSpeech(this.context, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    int language = tts.setLanguage(new Locale("es", "PE"));
                    if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                        language = tts.setLanguage(new Locale("es", "ES"));
                    }
                    if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                        language = tts.setLanguage(new Locale("es", "MX"));
                    }
                    ready = language != TextToSpeech.LANG_MISSING_DATA &&
                            language != TextToSpeech.LANG_NOT_SUPPORTED;
                    if (ready && pendingText != null) {
                        String message = pendingText;
                        pendingText = null;
                        speak(message);
                    } else if (!ready) {
                        showError("El motor de voz del teléfono no tiene español instalado");
                    }
                } else {
                    showError("No se pudo iniciar el motor de voz del teléfono");
                }
            }, "com.google.android.tts");
        } catch (Exception googleError) {
            // En teléfonos sin Google TTS, Android selecciona su motor de voz disponible.
            try {
                tts = new TextToSpeech(this.context, status -> {
                    if (status == TextToSpeech.SUCCESS) {
                        int result = tts.setLanguage(new Locale("es", "ES"));
                        ready = result != TextToSpeech.LANG_MISSING_DATA &&
                                result != TextToSpeech.LANG_NOT_SUPPORTED;
                        if (ready && pendingText != null) {
                            String message = pendingText;
                            pendingText = null;
                            speak(message);
                        }
                    } else showError("No hay un motor de voz disponible en el teléfono");
                });
            } catch (Exception e) {
                showError("No hay un motor de voz disponible en el teléfono");
            }
        }
    }

    void speak(String message) {
        if (message == null || message.trim().isEmpty()) return;
        if (!ready || tts == null) {
            pendingText = message;
            return;
        }
        try {
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "control_trabajadores_voice");
        } catch (Exception e) {
            showError("No se pudo reproducir la voz del teléfono");
        }
    }

    void stop() {
        if (tts != null) tts.stop();
        pendingText = null;
    }

    void release() {
        stop();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
        ready = false;
    }

    private void showError(String message) {
        new Handler(Looper.getMainLooper()).post(() ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show());
    }
}