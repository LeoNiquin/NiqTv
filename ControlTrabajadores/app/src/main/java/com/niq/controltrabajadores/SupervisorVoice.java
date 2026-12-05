package com.niq.controltrabajadores;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class SupervisorVoice {
    private final Context context;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private volatile AudioTrack audioTrack;
    private volatile OfflineTts tts;
    private volatile boolean ready = false;
    private volatile boolean failed = false;

    SupervisorVoice(Context context) { this.context = context.getApplicationContext(); }

    void speak(String text) {
        if (text == null || text.trim().isEmpty()) return;
        stopped.set(false);
        worker.execute(() -> {
            try {
                if (failed || stopped.get()) return;
                if (!ready) initialize();
                if (stopped.get()) return;
                Object phonemes = phonemize(text, tts.lang());
                try {
                    int count = (Integer) phonemes.getClass().getMethod("getNumSentences").invoke(phonemes);
                    int[][] codes = new int[count][];
                    java.lang.reflect.Method getPhonemes = phonemes.getClass().getMethod("getPhonemes", int.class);
                    for (int i = 0; i < count; i++) codes[i] = (int[]) getPhonemes.invoke(phonemes, i);
                    GenerationConfig generation = new GenerationConfig();
                    generation.setSid(0);
                    generation.setSpeed(0.94f);
                    generation.setPhonemeCodepoints(codes);
                    GeneratedAudio audio = tts.generateWithConfig("", generation);
                    if (!stopped.get()) play(audio);
                } finally {
                    try { phonemes.getClass().getMethod("close").invoke(phonemes); } catch (Exception ignored) {}
                }
                if (!stopped.get()) play(audio);
            } catch (Throwable error) {
                failed = true;
                new Handler(Looper.getMainLooper()).post(() ->
                    Toast.makeText(context, "No se pudo iniciar la voz integrada. Reinstala la versión actualizada.", Toast.LENGTH_LONG).show());
                android.util.Log.e("SupervisorVoice", "TTS local error", error);
            }
        });
    }

    private synchronized void initialize() throws Exception {
        if (ready) return;
        File dir = new File(context.getFilesDir(), "supervisor_voice");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("No se pudo crear la carpeta de voz");
        copyAssetIfMissing("supervisor_voice/es_ES-davefx-medium.onnx", new File(dir, "es_ES-davefx-medium.onnx"));
        copyAssetIfMissing("supervisor_voice/tokens.txt", new File(dir, "tokens.txt"));
        Class<?> api = Class.forName("com.github.csukuangfj.piper.phonemize.PiperPhonemizeKt");
        api.getMethod("piperPhonemizeInitialize", Context.class).invoke(null, context);
        OfflineTtsVitsModelConfig vits = new OfflineTtsVitsModelConfig();
        vits.setModel(new File(dir, "es_ES-davefx-medium.onnx").getAbsolutePath());
        vits.setTokens(new File(dir, "tokens.txt").getAbsolutePath());
        OfflineTtsModelConfig model = new OfflineTtsModelConfig();
        model.setVits(vits);
        model.setNumThreads(2);
        model.setDebug(false);
        model.setProvider("cpu");
        OfflineTtsConfig config = new OfflineTtsConfig();
        config.setModel(model);
        tts = new OfflineTts(context.getAssets(), config);
        ready = true;
    }

    private Object phonemize(String text, String language) throws Exception {
        Class<?> api = Class.forName("com.github.csukuangfj.piper.phonemize.PiperPhonemizeKt");
        java.lang.reflect.Method method = api.getMethod("piperPhonemizeText", String.class, String.class);
        Object result = method.invoke(null, text, language == null || language.isEmpty() ? "es" : language);
        if (result == null) throw new Exception("No se pudo convertir el texto a fonemas");
        return result;
    }

    private void copyAssetIfMissing(String asset, File destination) throws Exception {
        if (destination.exists() && destination.length() > 0) return;
        try (InputStream in = context.getAssets().open(asset);
             FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[1024 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        }
    }

    private void play(GeneratedAudio audio) throws Exception {
        float[] samples = audio.getSamples();
        if (samples == null || samples.length == 0) return;
        int rate = audio.getSampleRate();
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(Math.max(min, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM).build();
        audioTrack = track;
        track.play();
        short[] chunk = new short[4096];
        int offset = 0;
        while (offset < samples.length && !stopped.get()) {
            int size = Math.min(chunk.length, samples.length - offset);
            for (int i = 0; i < size; i++) {
                float value = Math.max(-1f, Math.min(1f, samples[offset + i]));
                chunk[i] = (short) (value * 32767f);
            }
            track.write(chunk, 0, size);
            offset += size;
        }
        try { track.stop(); } catch (Exception ignored) {}
        track.release();
        audioTrack = null;
    }

    void stop() {
        stopped.set(true);
        AudioTrack track = audioTrack;
        if (track != null) {
            try { track.pause(); track.flush(); track.stop(); } catch (Exception ignored) {}
        }
    }

    void release() {
        stop();
        worker.shutdownNow();
        if (tts != null) { tts.release(); tts = null; }
    }
}
