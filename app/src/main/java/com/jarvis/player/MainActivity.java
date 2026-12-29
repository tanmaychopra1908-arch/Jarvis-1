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
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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

    private View orbView;
    private TextView voiceStatus;
    private TextView miniTrackText;
    private Button miniPlayPauseBtn;

    private FrameLayout contentContainer;
    private LinearLayout homeView, searchView, libraryView;
    private LinearLayout recentRow;
    private ListView searchResultsList, playlistView;

    private ArrayList<String> recentSongs = new ArrayList<>();
    private ArrayList<String> searchResults = new ArrayList<>();
    private ArrayList<String> playlistSongs = new ArrayList<>();
    private ArrayAdapter<String> searchAdapter, playlistAdapter;

    private TextView navHome, navSearch, navLibrary;
    private boolean isAwake = false;
    private boolean isListening = false;
    private boolean isPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildSpotifyStyleUI();
        tts = new TextToSpeech(this, this);

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST_CODE);
        } else {
            initSpeechRecognizer();
        }
    }

    private void buildSpotifyStyleUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        // TOP HEADER
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(40, 50, 40, 25);
        header.setBackgroundColor(Color.parseColor("#0A0A0A"));

        TextView brand = new TextView(this);
        brand.setText("JARVIS");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(22);
        brand.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        brand.setLetterSpacing(0.15f);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(brand);

        voiceStatus = new TextView(this);
        voiceStatus.setText("Listening...");
        voiceStatus.setTextColor(Color.parseColor("#1DB954"));
        voiceStatus.setTextSize(12);
        voiceStatus.setPadding(0, 0, 20, 0);
        header.addView(voiceStatus);

        orbView = new View(this);
        GradientDrawable orbDrawable = new GradientDrawable();
        orbDrawable.setShape(GradientDrawable.OVAL);
        orbDrawable.setColor(Color.parseColor("#1DB954"));
        orbDrawable.setStroke(4, Color.parseColor("#00E5FF"));
        orbView.setBackground(orbDrawable);
        orbView.setLayoutParams(new LinearLayout.LayoutParams(42, 42));
        header.addView(orbView);

        root.addView(header);

        // CONTENT CONTAINER
        contentContainer = new FrameLayout(this);
        contentContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

        homeView = buildHomeView();
        searchView = buildSearchView();
        libraryView = buildLibraryView();

        contentContainer.addView(homeView);
        contentContainer.addView(searchView);
        contentContainer.addView(libraryView);
        root.addView(contentContainer);

        // STICKY MINI PLAYER
        LinearLayout miniPlayer = new LinearLayout(this);
        miniPlayer.setOrientation(LinearLayout.HORIZONTAL);
        miniPlayer.setGravity(Gravity.CENTER_VERTICAL);
        miniPlayer.setPadding(35, 18, 25, 18);
        GradientDrawable mpBg = new GradientDrawable();
        mpBg.setColor(Color.parseColor("#242424"));
        mpBg.setCornerRadius(16);
        miniPlayer.setBackground(mpBg);
        LinearLayout.LayoutParams mpParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mpParams.setMargins(20, 8, 20, 8);
        miniPlayer.setLayoutParams(mpParams);

        miniTrackText = new TextView(this);
        miniTrackText.setText("Say \"Hey Jarvis, play...\"");
        miniTrackText.setTextColor(Color.WHITE);
        miniTrackText.setTextSize(14);
        miniTrackText.setSingleLine(true);
        miniTrackText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        miniPlayer.addView(miniTrackText);

        miniPlayPauseBtn = new Button(this);
        miniPlayPauseBtn.setText("PLAY");
        miniPlayPauseBtn.setTextColor(Color.BLACK);
        miniPlayPauseBtn.setTextSize(11);
        miniPlayPauseBtn.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable ppBg = new GradientDrawable();
        ppBg.setColor(Color.parseColor("#1DB954"));
        ppBg.setCornerRadius(30);
        miniPlayPauseBtn.setBackground(ppBg);
        miniPlayPauseBtn.setOnClickListener(v -> togglePlayPause());
        miniPlayer.addView(miniPlayPauseBtn);

        root.addView(miniPlayer);

        // BOTTOM NAVIGATION
        LinearLayout bottomNav = new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setBackgroundColor(Color.parseColor("#0A0A0A"));
        bottomNav.setPadding(0, 24, 0, 28);

        navHome = createNavItem("HOME");
        navSearch = createNavItem("SEARCH");
        navLibrary = createNavItem("LIBRARY");

        navHome.setOnClickListener(v -> switchTab(0));
        navSearch.setOnClickListener(v -> switchTab(1));
        navLibrary.setOnClickListener(v -> switchTab(2));

        bottomNav.addView(navHome);
        bottomNav.addView(navSearch);
        bottomNav.addView(navLibrary);
        root.addView(bottomNav);

        setContentView(root);
        switchTab(0);
    }

    private LinearLayout buildHomeView() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 35, 40, 20);

        TextView greet = new TextView(this);
        greet.setText("Recently Played");
        greet.setTextColor(Color.WHITE);
        greet.setTextSize(20);
        greet.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        greet.setPadding(0, 0, 0, 20);
        layout.addView(greet);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        recentRow = new LinearLayout(this);
        recentRow.setOrientation(LinearLayout.HORIZONTAL);
        scroll.addView(recentRow);
        layout.addView(scroll);

        addRecentCard("Karan Aujla - Softly");
        addRecentCard("Arijit Singh - Chaleya");

        TextView hint = new TextView(this);
        hint.setText("Quick Voice Commands");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(18);
        hint.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        hint.setPadding(0, 50, 0, 20);
        layout.addView(hint);

        TextView tips = new TextView(this);
        tips.setText("• \"Hey Jarvis, play [song name]\"\n• \"Hey Jarvis, pause\"\n• \"Hey Jarvis, resume\"\n• Open LIBRARY tab to import Spotify playlist");
        tips.setTextColor(Color.parseColor("#B3B3B3"));
        tips.setTextSize(14);
        tips.setLineSpacing(12, 1.0f);
        layout.addView(tips);

        return layout;
    }

    private void addRecentCard(String songTitle) {
        if (recentSongs.contains(songTitle)) return;
        recentSongs.add(0, songTitle);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(24, 24, 24, 24);
        card.setGravity(Gravity.BOTTOM);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#282828"));
        cardBg.setCornerRadius(20);
        card.setBackground(cardBg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(300, 240);
        params.setMargins(0, 0, 20, 0);
        card.setLayoutParams(params);

        TextView label = new TextView(this);
        label.setText(songTitle);
        label.setTextColor(Color.WHITE);
        label.setTextSize(13);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setMaxLines(2);
        card.addView(label);

        card.setOnClickListener(v -> playTrackByQuery(songTitle));
        recentRow.addView(card, 0);
    }

    private LinearLayout buildSearchView() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 35, 40, 20);

        TextView heading = new TextView(this);
        heading.setText("Search");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        heading.setPadding(0, 0, 0, 20);
        layout.addView(heading);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);

        EditText searchInput = new EditText(this);
        searchInput.setHint("What do you want to listen to?");
        searchInput.setHintTextColor(Color.parseColor("#999999"));
        searchInput.setTextColor(Color.BLACK);
        GradientDrawable sbBg = new GradientDrawable();
        sbBg.setColor(Color.WHITE);
        sbBg.setCornerRadius(14);
        searchInput.setBackground(sbBg);
        searchInput.setPadding(28, 22, 28, 22);
        searchInput.setSingleLine(true);
        searchInput.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        searchRow.addView(searchInput);

        Button goBtn = createGreenButton("GO");
        goBtn.setOnClickListener(v -> {
            String q = searchInput.getText().toString().trim();
            if (!q.isEmpty()) performSearchList(q);
        });
        searchRow.addView(goBtn);
        layout.addView(searchRow);

        searchResultsList = new ListView(this);
        searchResultsList.setPadding(0, 20, 0, 0);
        searchAdapter = createDarkAdapter(searchResults);
        searchResultsList.setAdapter(searchAdapter);
        searchResultsList.setOnItemClickListener((p, v, pos, id) -> playTrackByQuery(searchResults.get(pos)));
        layout.addView(searchResultsList);

        return layout;
    }

    private LinearLayout buildLibraryView() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 35, 40, 20);

        TextView heading = new TextView(this);
        heading.setText("Your Library");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        heading.setPadding(0, 0, 0, 20);
        layout.addView(heading);

        EditText linkInput = new EditText(this);
        linkInput.setHint("Paste Spotify Playlist link");
        linkInput.setHintTextColor(Color.parseColor("#888888"));
        linkInput.setTextColor(Color.WHITE);
        linkInput.setBackgroundColor(Color.parseColor("#242424"));
        linkInput.setPadding(25, 22, 25, 22);
        linkInput.setSingleLine(true);
        layout.addView(linkInput);

        Button importBtn = createGreenButton("IMPORT SPOTIFY PLAYLIST");
        LinearLayout.LayoutParams impParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        impParams.setMargins(0, 15, 0, 20);
        importBtn.setLayoutParams(impParams);
        importBtn.setOnClickListener(v -> {
            String link = linkInput.getText().toString().trim();
            if (link.contains("spotify.com/playlist/")) {
                importSpotifyPlaylist(link);
            } else {
                Toast.makeText(this, "Valid Spotify playlist link paste karo", Toast.LENGTH_SHORT).show();
            }
        });
        layout.addView(importBtn);

        playlistView = new ListView(this);
        playlistAdapter = createDarkAdapter(playlistSongs);
        playlistView.setAdapter(playlistAdapter);
        playlistView.setOnItemClickListener((p, v, pos, id) -> playTrackByQuery(playlistSongs.get(pos)));
        layout.addView(playlistView);

        return layout;
    }

    private Button createGreenButton(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.BLACK);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextSize(12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1DB954"));
        bg.setCornerRadius(28);
        btn.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.setMargins(12, 0, 0, 0);
        btn.setLayoutParams(params);
        btn.setPadding(28, 16, 28, 16);
        return btn;
    }

    private ArrayAdapter<String> createDarkAdapter(ArrayList<String> items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView tv = v.findViewById(android.R.id.text1);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(14);
                return v;
            }
        };
    }

    private TextView createNavItem(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        return tv;
    }

    private void switchTab(int index) {
        homeView.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        searchView.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        libraryView.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        navHome.setTextColor(index == 0 ? Color.parseColor("#1DB954") : Color.parseColor("#888888"));
        navSearch.setTextColor(index == 1 ? Color.parseColor("#1DB954") : Color.parseColor("#888888"));
        navLibrary.setTextColor(index == 2 ? Color.parseColor("#1DB954") : Color.parseColor("#888888"));
    }

    private void performSearchList(String query) {
        executor.execute(() -> {
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                URL url = new URL("https://itunes.apple.com/search?term=" + encoded + "&media=music&entity=song&limit=10");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                reader.close();
                JSONArray results = new JSONObject(sb.toString()).getJSONArray("results");
                ArrayList<String> found = new ArrayList<>();
                for (int i = 0; i < results.length(); i++) {
                    JSONObject item = results.getJSONObject(i);
                    String t = item.optString("trackName", "");
                    String a = item.optString("artistName", "");
                    if (!t.isEmpty()) found.add(t + " - " + a);
                }
                handler.post(() -> {
                    searchResults.clear();
                    searchResults.addAll(found);
                    searchAdapter.notifyDataSetChanged();
                });
            } catch (Exception e) {
                handler.post(() -> Toast.makeText(this, "Search error", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void importSpotifyPlaylist(String rawUrl) {
        voiceStatus.setText("Importing...");
        executor.execute(() -> {
            try {
                Matcher m = Pattern.compile("playlist/([a-zA-Z0-9]+)").matcher(rawUrl);
                if (!m.find()) return;
                URL url = new URL("https://open.spotify.com/embed/playlist/" + m.group(1));
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder html = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) html.append(line);
                reader.close();
                ArrayList<String> extracted = new ArrayList<>();
                Matcher jm = Pattern.compile("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>").matcher(html.toString());
                if (jm.find()) {
                    JSONArray trackList = new JSONObject(jm.group(1))
                            .getJSONObject("props").getJSONObject("pageProps")
                            .getJSONObject("state").getJSONObject("data")
                            .getJSONObject("entity").getJSONArray("trackList");
                    for (int i = 0; i < trackList.length(); i++) {
                        JSONObject t = trackList.getJSONObject(i);
                        String title = t.optString("title", "");
                        String sub = t.optString("subtitle", "");
                        if (!title.isEmpty()) extracted.add(sub.isEmpty() ? title : title + " - " + sub);
                    }
                }
                handler.post(() -> {
                    playlistSongs.clear();
                    playlistSongs.addAll(extracted);
                    playlistAdapter.notifyDataSetChanged();
                    voiceStatus.setText(extracted.size() + " tracks");
                    speak("Imported " + extracted.size() + " songs.");
                });
            } catch (Exception e) {
                handler.post(() -> voiceStatus.setText("Import failed"));
            }
        });
    }

    private void playTrackByQuery(String query) {
        addRecentCard(query);
        miniTrackText.setText(query);
        voiceStatus.setText("Playing...");
        executor.execute(() -> {
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                URL url = new URL("https://itunes.apple.com/search?term=" + encoded + "&media=music&entity=song&limit=1");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                reader.close();
                JSONArray results = new JSONObject(sb.toString()).getJSONArray("results");
                if (results.length() > 0) {
                    String preview = results.getJSONObject(0).optString("previewUrl", "");
                    if (!preview.isEmpty()) {
                        handler.post(() -> playStreamUrl(preview));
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
        } catch (Exception ignored) {}
    }

    private void playStreamUrl(String streamUrl) {
        try {
            if (mediaPlayer != null) mediaPlayer.release();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build());
            mediaPlayer.setDataSource(streamUrl);
            mediaPlayer.setOnPreparedListener(mp -> {
                mp.start();
                isPlaying = true;
                miniPlayPauseBtn.setText("PAUSE");
            });
            mediaPlayer.prepareAsync();
        } catch (Exception ignored) {}
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            isPlaying = false;
            miniPlayPauseBtn.setText("PLAY");
            voiceStatus.setText("Paused");
        } else {
            mediaPlayer.start();
            isPlaying = true;
            miniPlayPauseBtn.setText("PAUSE");
            voiceStatus.setText("Playing...");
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
                if (matches != null && !matches.isEmpty()) processVoiceCommand(matches.get(0).toLowerCase(Locale.ROOT).trim());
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
            orbView.animate().scaleX(1.3f).scaleY(1.3f).setDuration(200).start();
            String after = clean.replace("hey jarvis", "").replace("jarvis", "").replace("jarvish", "").trim();
            if (!after.isEmpty()) executeCommand(after);
            else { voiceStatus.setText("Yes sir?"); speak("Yes sir?"); }
            return;
        }
        if (isAwake) executeCommand(clean);
    }

    private void executeCommand(String cmd) {
        orbView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
        if (cmd.contains("pause") || cmd.contains("stop")) {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) togglePlayPause();
            isAwake = false; return;
        }
        if (cmd.contains("resume") || cmd.contains("continue")) {
            if (mediaPlayer != null && !mediaPlayer.isPlaying()) togglePlayPause();
            isAwake = false; return;
        }
        String song = cmd.replace("play full song", "").replace("play", "").replace("baja", "").replace("chala", "").trim();
        if (!song.isEmpty()) {
            speak("Playing " + song);
            playTrackByQuery(song);
            isAwake = false;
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
