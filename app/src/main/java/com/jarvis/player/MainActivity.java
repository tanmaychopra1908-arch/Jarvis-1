package com.jarvis.player;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int PERMISSION_REQUEST_CODE = 101;
    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private Handler handler = new Handler(Looper.getMainLooper());
    private ExecutorService executor = Executors.newSingleThreadExecutor();

    private TextView statusText;
    private TextView trackText;
    private TextView heardText;
    private View orbView;
    private EditText urlInput;

    private boolean isAwake = false;
    private boolean isListening = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildFuturisticUI();

        tts = new TextToSpeech(this, this);

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST_CODE);
        } else {
            initSpeechRecognizer();
        }
    }

    private void buildFuturisticUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.parseColor("#050A14"));
        root.setPadding(60, 100, 60, 60);

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S.");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(34);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setLetterSpacing(0.25f);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        orbView = new View(this);
        GradientDrawable orbDrawable = new GradientDrawable();
        orbDrawable.setShape(GradientDrawable.OVAL);
        orbDrawable.setColor(Color.parseColor("#0A2540"));
        orbDrawable.setStroke(8, Color.parseColor("#00E5FF"));
        orbView.setBackground(orbDrawable);
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(380, 380);
        orbParams.setMargins(0, 90, 0, 70);
        orbView.setLayoutParams(orbParams);
        root.addView(orbView);

        statusText = new TextView(this);
        statusText.setText("Say \"Hey Jarvis, play...\"");
        statusText.setTextColor(Color.parseColor("#80DEEA"));
        statusText.setTextSize(18);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setGravity(Gravity.CENTER);
        root.addView(statusText);

        trackText = new TextView(this);
        trackText.setText("No track playing");
        trackText.setTextColor(Color.parseColor("#FFFFFF"));
        trackText.setTextSize(16);
        trackText.setPadding(0, 20, 0, 0);
        trackText.setGravity(Gravity.CENTER);
        root.addView(trackText);

        heardText = new TextView(this);
        heardText.setText("Always listening active");
        heardText.setTextColor(Color.parseColor("#546E7A"));
        heardText.setTextSize(13);
        heardText.setPadding(0, 20, 0, 60);
        heardText.setGravity(Gravity.CENTER);
        root.addView(heardText);

        // Quick Media Controls
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);

        Button pauseBtn = createStyledButton("PAUSE");
        pauseBtn.setOnClickListener(v -> pauseMusic());
        Button resumeBtn = createStyledButton("RESUME");
        resumeBtn.setOnClickListener(v -> resumeMusic());
        controls.addView(pauseBtn);
        controls.addView(resumeBtn);
        root.addView(controls);

        // Direct MP3 URL Downloader
        urlInput = new EditText(this);
        urlInput.setHint("Paste direct MP3 URL to download");
        urlInput.setHintTextColor(Color.parseColor("#607D8B"));
        urlInput.setTextColor(Color.WHITE);
        urlInput.setBackgroundColor(Color.parseColor("#0D1B2A"));
        urlInput.setPadding(30, 24, 30, 24);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputParams.setMargins(0, 80, 0, 20);
        urlInput.setLayoutParams(inputParams);
        root.addView(urlInput);

        Button downloadBtn = createStyledButton("DOWNLOAD AUDIO");
        downloadBtn.setOnClickListener(v -> {
            String link = urlInput.getText().toString().trim();
            if (!link.isEmpty()) {
                downloadFromUrl(link);
            } else {
                Toast.makeText(this, "Paste a valid URL first", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(downloadBtn);

        setContentView(root);
    }

    private Button createStyledButton(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#050A14"));
        btn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#00E5FF"));
        bg.setCornerRadius(20);
        btn.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(20, 10, 20, 10);
        btn.setLayoutParams(params);
        btn.setPadding(40, 20, 40, 20);
        return btn;
    }

    private void setOrbActive(boolean active) {
        GradientDrawable orbDrawable = (GradientDrawable) orbView.getBackground();
        if (active) {
            orbDrawable.setColor(Color.parseColor("#006064"));
            orbDrawable.setStroke(14, Color.parseColor("#18FFFF"));
            orbView.animate().scaleX(1.15f).scaleY(1.15f).setDuration(200).start();
        } else {
            orbDrawable.setColor(Color.parseColor("#0A2540"));
            orbDrawable.setStroke(8, Color.parseColor("#00E5FF"));
            orbView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
        }
    }

    private void initSpeechRecognizer() {
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { isListening = true; }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { isListening = false; }
            @Override public void onError(int error) {
                isListening = false;
                restartListening();
            }
            @Override public void onResults(Bundle results) {
                isListening = false;
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    String spoken = matches.get(0).toLowerCase(Locale.ROOT).trim();
                    heardText.setText("Heard: \"" + spoken + "\"");
                    processVoiceCommand(spoken);
                }
                restartListening();
            }
            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        startListeningNow();
    }

    private void startListeningNow() {
        handler.post(() -> {
            if (!isListening && speechRecognizer != null) {
                try {
                    speechRecognizer.startListening(recognizerIntent);
                } catch (Exception e) {
                    restartListening();
                }
            }
        });
    }

    private void restartListening() {
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::startListeningNow, 600);
    }

    private void processVoiceCommand(String spoken) {
        if (spoken.contains("hey jarvis") || spoken.contains("jarvis")) {
            isAwake = true;
            setOrbActive(true);
            statusText.setText("Yes sir, listening...");
            speak("Yes sir?");

            String afterWake = spoken.replace("hey jarvis", "").replace("jarvis", "").trim();
            if (!afterWake.isEmpty()) {
                executeCommand(afterWake);
            }
            return;
        }
        if (isAwake) {
            executeCommand(spoken);
        }
    }

    private void executeCommand(String cmd) {
        if (cmd.startsWith("play ")) {
            String song = cmd.replace("play ", "").trim();
            statusText.setText("Searching: " + song);
            speak("Searching and playing " + song);
            searchAndPlayOnline(song);
            isAwake = false;
            setOrbActive(false);
        } else if (cmd.contains("pause") || cmd.contains("stop")) {
            pauseMusic();
            isAwake = false;
            setOrbActive(false);
        } else if (cmd.contains("resume")) {
            resumeMusic();
            isAwake = false;
            setOrbActive(false);
        }
    }

    private void searchAndPlayOnline(String query) {
        executor.execute(() -> {
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                URL url = new URL("https://itunes.apple.com/search?term=" + encoded + "&media=music&limit=1");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(response.toString());
                JSONArray results = json.getJSONArray("results");
                if (results.length() > 0) {
                    JSONObject track = results.getJSONObject(0);
                    String trackName = track.optString("trackName", query);
                    String artistName = track.optString("artistName", "");
                    String previewUrl = track.optString("previewUrl", "");

                    if (!previewUrl.isEmpty()) {
                        handler.post(() -> {
                            trackText.setText("Playing: " + trackName + " - " + artistName);
                            statusText.setText("Streaming in Jarvis");
                            playStreamUrl(previewUrl);
                        });
                        return;
                    }
                }
                handler.post(() -> {
                    statusText.setText("Track not found");
                    speak("Sorry sir, I could not find that track.");
                });
            } catch (Exception e) {
                handler.post(() -> statusText.setText("Search error: check internet"));
            }
        });
    }

    private void playStreamUrl(String streamUrl) {
        try {
            if (mediaPlayer != null) {
                mediaPlayer.release();
            }
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            mediaPlayer.setDataSource(streamUrl);
            mediaPlayer.setOnPreparedListener(MediaPlayer::start);
            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, "Playback error", Toast.LENGTH_SHORT).show();
        }
    }

    private void pauseMusic() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            statusText.setText("Paused");
        }
    }

    private void resumeMusic() {
        if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
            mediaPlayer.start();
            statusText.setText("Playing");
        }
    }

    private void downloadFromUrl(String fileUrl) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(fileUrl));
            request.setTitle("Jarvis Audio Download");
            request.setDescription("Downloading track...");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "jarvis_track_" + System.currentTimeMillis() + ".mp3");

            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                Toast.makeText(this, "Download started!", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Invalid URL", Toast.LENGTH_SHORT).show();
        }
    }

    private void speak(String text) {
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts");
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            tts.setLanguage(Locale.US);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == PERMISSION_REQUEST_CODE && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            initSpeechRecognizer();
        } else {
            statusText.setText("Mic permission required");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            restartListening();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) speechRecognizer.destroy();
        if (mediaPlayer != null) mediaPlayer.release();
        if (tts != null) { tts.stop(); tts.shutdown(); }
    }
}
