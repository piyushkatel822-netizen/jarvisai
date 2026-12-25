package com.pbai.jarvis;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.Locale;

public class VoiceAssistant {

    public interface VoiceCallback {
        void onStatus(String status);
        void onText(String text);
        void onWakeWord();
        void onAssistantOff();
    }

    private final Context context;
    private final VoiceCallback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private SpeechRecognizer recognizer;
    private TextToSpeech tts;

    private boolean running = false;
    private boolean commandMode = false;
    private boolean listening = false;
    private boolean speaking = false;
    private boolean ttsReady = false;
    private String pendingSpeech = null;

    private int session = 0;
    private int utteranceNumber = 0;

    public VoiceAssistant(Context context, VoiceCallback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;

        tts = new TextToSpeech(this.context, result -> {
            if (result == TextToSpeech.SUCCESS && tts != null) {
                int languageResult = tts.setLanguage(Locale.getDefault());

                ttsReady = languageResult != TextToSpeech.LANG_MISSING_DATA
                        && languageResult != TextToSpeech.LANG_NOT_SUPPORTED;

                tts.setOnUtteranceProgressListener(
                        new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {}

                    @Override
                    public void onDone(String id) {
                        handler.post(() -> {
                            speaking = false;
                            if (running) scheduleListening(900);
                        });
                    }

                    @Override
                    public void onError(String id) {
                        handler.post(() -> {
                            speaking = false;
                            if (running) scheduleListening(1200);
                        });
                    }
                });

                if (ttsReady && pendingSpeech != null && running) {
                    String message = pendingSpeech;
                    pendingSpeech = null;
                    speak(message);
                } else if (!ttsReady) {
                    pendingSpeech = null;
                    speaking = false;
                    if (running) scheduleListening(1500);
                }
            } else {
                ttsReady = false;
                pendingSpeech = null;
                speaking = false;
                if (running) scheduleListening(1500);
            }
        });
    }

    public void start() {
        if (running) return;

        running = true;
        commandMode = false;

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callback.onStatus("Speech recognition unavailable");
            return;
        }

        callback.onStatus("JARVIS standby");
        scheduleListening(1000);
    }

    private void scheduleListening(long delay) {
        handler.removeCallbacksAndMessages(null);

        handler.postDelayed(() -> {
            if (running && !speaking && !listening) {
                startListening();
            }
        }, delay);
    }

    private void startListening() {
        if (!running || listening || speaking) return;

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callback.onStatus("Speech recognition unavailable");
            return;
        }

        try {
            destroyRecognizer();

            final int currentSession = ++session;

            recognizer = SpeechRecognizer.createSpeechRecognizer(context);

            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    if (currentSession == session && running) {
                        listening = true;
                        callback.onStatus(commandMode
                                ? "Listening for command"
                                : "Waiting for Jarvis");
                    }
                }

                @Override
                public void onBeginningOfSpeech() {}

                @Override
                public void onRmsChanged(float rmsdB) {}

                @Override
                public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {
                    if (currentSession == session) listening = false;
                }

                @Override
                public void onError(int error) {
                    if (currentSession != session || !running) return;

                    listening = false;
                    destroyRecognizer();
                    scheduleListening(commandMode ? 1200 : 1800);
                }

                @Override
                public void onResults(Bundle results) {
                    if (currentSession != session || !running) return;

                    listening = false;

                    ArrayList<String> matches =
                            results.getStringArrayList(
                                    SpeechRecognizer.RESULTS_RECOGNITION);

                    String heard = "";

                    if (matches != null && !matches.isEmpty()) {
                        heard = matches.get(0);
                    }

                    processRecognizedText(heard);
                }

                @Override
                public void onPartialResults(Bundle results) {}

                @Override
                public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(
                    RecognizerIntent.ACTION_RECOGNIZE_SPEECH);

            intent.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);

            intent.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    Locale.getDefault().toLanguageTag());

            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);

            recognizer.startListening(intent);

        } catch (Exception e) {
            listening = false;
            destroyRecognizer();
            callback.onStatus("Speech engine unavailable");
            scheduleListening(2500);
        }
    }

    private void processRecognizedText(String text) {
        String value = text == null
                ? ""
                : text.toLowerCase(Locale.ROOT).trim();

        destroyRecognizer();

        if (value.isEmpty()) {
            scheduleListening(1200);
            return;
        }

        if (!commandMode) {
            int wakeIndex = value.indexOf("jarvis");

            if (wakeIndex >= 0) {
                commandMode = true;
                callback.onWakeWord();

                String remaining = value.substring(
                        wakeIndex + "jarvis".length()).trim();

                if (!remaining.isEmpty()) {
                    processCommand(remaining, remaining);
                } else {
                    callback.onStatus("JARVIS activated");
                    scheduleListening(700);
                }
            } else {
                scheduleListening(1200);
            }

            return;
        }

        processCommand(value, text);
    }

    private void processCommand(String value, String originalText) {
        if (value.contains("jarvis off")
                || value.contains("assistant off")
                || value.contains("go to standby")
                || value.equals("off")) {

            commandMode = false;
            callback.onAssistantOff();
            speak("Returning to standby");
            return;
        }

        callback.onText(originalText);
        scheduleListening(700);
    }

    private void destroyRecognizer() {
        session++;
        listening = false;

        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (Exception ignored) {}

            recognizer = null;
        }
    }

    public void speak(String message) {
        if (!running || message == null || message.trim().isEmpty()) {
            return;
        }

        handler.removeCallbacksAndMessages(null);
        destroyRecognizer();

        if (!ttsReady || tts == null) {
            pendingSpeech = message;
            speaking = true;
            return;
        }

        try {
            speaking = true;

            String id = "JARVIS_" + (++utteranceNumber);

            int result = tts.speak(
                    message,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    id
            );

            if (result == TextToSpeech.ERROR) {
                speaking = false;
                scheduleListening(1200);
            }
        } catch (Exception e) {
            speaking = false;
            scheduleListening(1200);
        }
    }

    public void stop() {
        running = false;
        commandMode = false;
        speaking = false;
        pendingSpeech = null;

        handler.removeCallbacksAndMessages(null);
        destroyRecognizer();

        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {}

            tts = null;
            ttsReady = false;
        }
    }
}
