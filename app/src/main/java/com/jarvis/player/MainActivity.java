package com.jarvis.player;

import android.Manifest;
import android.app.Activity;
import android.app.SearchManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private View orbView;
    private EditText playlistInput;
    private ListView playlistView;

    private ArrayList<String> songList = new ArrayList<>();
    private ArrayAdapter<String> listAdapter;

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
        root.setPadding(45, 70, 45, 40);

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S.");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(28);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setLetterSpacing(0.2f);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        orbView = new View(this);
        GradientDrawable orbDrawable = new GradientDrawable();
        orbDrawable.setShape(GradientDrawable.OVAL);
        orbDrawable.setColor(Color.parseColor("#0A2540"));
        orbDrawable.setStroke(6, Color.parseColor("#00E5FF"));
        orbView.setBackground(orbDrawable);
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(180, 180);
        orbParams.setMargins(0, 30, 0, 20);
        orbView.setLayoutParams(orbParams);
        root.addView(orbView);

        statusText = new TextView(this);
        statusText.setText("Say \"Hey Jarvis, play...\"");
        statusText.setTextColor(Color.parseColor("#80DEEA"));
        statusText.setTextSize(15);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setGravity(Gravity.CENTER);
        root.addView(statusText);

        trackText = new TextView(this);
        trackText.setText("Paste Spotify playlist link below");
        trackText.setTextColor(Color.WHITE);
        trackText.setTextSize(13);
        trackText.setPadding(0, 10, 0, 25);
        trackText.setGravity(Gravity.CENTER);
        root.addView(trackText);

        // Spotify Playlist Importer Box
        playlistInput = new EditText(this);
        playlistInput.setHint("Paste Spotify Playlist Link here");
        playlistInput.setHintTextColor(Color.parseColor("#607D8B"));
        playlistInput.setTextColor(Color.WHITE);
        playlistInput.setBackgroundColor(Color.parseColor("#0D1B2A"));
        playlistInput.setPadding(28, 22, 28, 22);
        playlistInput.setSingleLine(true);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputParams.setMargins(0, 10, 0, 15);
        playlistInput.setLayoutParams(inputParams);
        root.addView(playlistInput);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);

        Button importBtn = createStyledButton("IMPORT PLAYLIST");
        importBtn.setOnClickListener(v -> {
            String link = playlistInput.getText().toString().trim();
            if (link.contains("spotify.com/playlist/")) {
                importSpotifyPlaylist(link);
            } else {
                Toast.makeText(this, "Valid Spotify playlist link paste karo", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(importBtn);

        Button pauseBtn = createStyledButton("PAUSE");
        pauseBtn.setOnClickListener(v -> pauseMusic());
        btnRow.addView(pauseBtn);
        root.addView(btnRow);

        // Playlist Songs List
        playlistView = new ListView(this);
        playlistView.setBackgroundColor(Color.parseColor("#081220"));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        listParams.setMargins(0, 25, 0, 0);
        playlistView.setLayoutParams(listParams);

        listAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, songList) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                TextView tv = view.findViewById(android.R.id.text1);
                tv.setTextColor(Color.parseColor("#E0F7FA"));
                tv.setTextSize(14);
                return view;
            }
        };
        playlistView.setAdapter(listAdapter);

        playlistView.setOnItemClickListener((parent, view, position, id) -> {
            String selectedSong = songList.get(position);
            trackText.setText("Playing: " + selectedSong);
            statusText.setText("Opening track...");
            searchAndPlayOnline(selectedSong);
        });

        root.addView(playlistView);
        setContentView(root);
    }

    private Button createStyledButton(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#050A14"));
        btn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        btn.setTextSize(12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#00E5FF"));
        bg.setCornerRadius(18);
        btn.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(12, 8, 12, 8);
        btn.setLayoutParams(params);
        btn.setPadding(30, 16, 30, 16);
        return btn;
    }

    private void importSpotifyPlaylist(String rawUrl) {
        statusText.setText("Importing playlist...");
        executor.execute(() -> {
            try {
                // Extract playlist ID from share link
                Matcher m = Pattern.compile("playlist/([a-zA-Z0-9]+)").matcher(rawUrl);
                if (!m.find()) {
                    handler.post(() -> statusText.setText("Playlist ID nahi mila"));
                    return;
                }
                String playlistId = m.group(1);
                String embedUrl = "https://open.spotify.com/embed/playlist/" + playlistId;

                URL url = new URL(embedUrl);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder html = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    html.append(line);
                }
                reader.close();

                String page = html.toString();
                ArrayList<String> extracted = new ArrayList<>();

                // Extract __NEXT_DATA__ JSON from Spotify Embed page
                Matcher jsonMatcher = Pattern.compile("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>").matcher(page);
                if (jsonMatcher.find()) {
                    JSONObject rootJson = new JSONObject(jsonMatcher.group(1));
                    JSONArray trackList = rootJson
                            .getJSONObject("props")
                            .getJSONObject("pageProps")
                            .getJSONObject("state")
                            .getJSONObject("data")
                            .getJSONObject("entity")
                            .getJSONArray("trackList");

                    for (int i = 0; i < trackList.length(); i++) {
                        JSONObject t = trackList.getJSONObject(i);
                        String title = t.optString("title", "");
                        String subtitle = t.optString("subtitle", "");
                        if (!title.isEmpty()) {
                            extracted.add(subtitle.isEmpty() ? title : title + " - " + subtitle);
                        }
                    }
                }

                handler.post(() -> {
                    if (!extracted.isEmpty()) {
                        songList.clear();
                        songList.addAll(extracted);
                        listAdapter.notifyDataSetChanged();
                        statusText.setText("Imported " + extracted.size() + " songs!");
                        speak("Playlist imported with " + extracted.size() + " songs.");
                    } else {
                        statusText.setText("Playlist private hai ya empty");
                    }
                });

            } catch (Exception e) {
                handler.post(() -> statusText.setText("Import error: " + e.getClass().getSimpleName()));
            }
        });
    }

    private void setOrbActive(boolean active) {
        GradientDrawable orbDrawable = (GradientDrawable) orbView.getBackground();
        if (active) {
            orbDrawable.setColor(Color.parseColor("#006064"));
            orbDrawable.setStroke(10, Color.parseColor("#18FFFF"));
            orbView.animate().scaleX(1.15f).scaleY(1.15f).setDuration(200).start();
        } else {
            orbDrawable.setColor(Color.parseColor("#0A2540"));
            orbDrawable.setStroke(6, Color.parseColor("#00E5FF"));
            orbView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
        }
    }

    private void initSpeechRecognizer() {
        if (speechRecognizer != null) speechRecognizer.destroy();
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { isListening = true; }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { isListening = false; }
            @Override public void onError(int error) { isListening = false; restartListening(); }
            @Override public void onResults(Bundle results) {
                isListening = false;
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    processVoiceCommand(matches.get(0).toLowerCase(Locale.ROOT).trim());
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
                try { speechRecognizer.startListening(recognizerIntent); }
                catch (Exception e) { restartListening(); }
            }
        });
    }

    private void restartListening() {
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::startListeningNow, 500);
    }

    private void processVoiceCommand(String clean) {
        if (clean.contains("jarvis") || clean.contains("jarvish")) {
            isAwake = true;
            setOrbActive(true);
            String afterWake = clean.replace("hey jarvis", "").replace("jarvis", "").replace("jarvish", "").trim();
            if (!afterWake.isEmpty()) executeCommand(afterWake);
            else { statusText.setText("Yes sir, bolo?"); speak("Yes sir?"); }
            return;
        }
        if (isAwake) executeCommand(clean);
    }

    private void executeCommand(String cmd) {
        if (cmd.contains("pause") || cmd.contains("stop")) {
            pauseMusic(); isAwake = false; setOrbActive(false); return;
        }
        String songQuery = cmd.replace("play full song", "").replace("play", "").replace("baja", "").replace("chala", "").trim();
        if (!songQuery.isEmpty()) {
            statusText.setText("Searching: " + songQuery);
            speak("Playing " + songQuery);
            searchAndPlayOnline(songQuery);
            isAwake = false;
            setOrbActive(false);
        }
    }

    private void searchAndPlayOnline(String query) {
        executor.execute(() -> {
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                URL url = new URL("https://itunes.apple.com/search?term=" + encoded + "&media=music&entity=song&limit=6");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                reader.close();

                JSONArray results = new JSONObject(response.toString()).getJSONArray("results");
                if (results.length() > 0) {
                    JSONObject track = results.getJSONObject(0);
                    String previewUrl = track.optString("previewUrl", "");
                    String name = track.optString("trackName", query);
                    if (!previewUrl.isEmpty()) {
                        handler.post(() -> {
                            trackText.setText("Playing: " + name);
                            playStreamUrl(previewUrl);
                        });
                        return;
                    }
                }
                handler.post(() -> openFullSong(query));
            } catch (Exception e) {
                handler.post(() -> openFullSong(query));
            }
        });
    }

    private void openFullSong(String query) {
        try {
            Intent intent = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
            intent.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
            intent.putExtra(SearchManager.QUERY, query);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No music app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void playStreamUrl(String streamUrl) {
        try {
            if (mediaPlayer != null) mediaPlayer.release();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build());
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

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts");
    }

    @Override public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("en", "IN"));
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == PERMISSION_REQUEST_CODE && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            initSpeechRecognizer();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) restartListening();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) speechRecognizer.destroy();
        if (mediaPlayer != null) mediaPlayer.release();
        if (tts != null) { tts.stop(); tts.shutdown(); }
    }
}
