package com.progmat.diana;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class GeminiClient {
    private static final String TAG = "DianaGemini";
    private static final String PREFS_NAME = "DianaPrefs";
    private static final String KEY_API_KEY_ENC = "gemini_api_key_enc";

    private static final String API_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String MODEL = "llama-3.1-8b-instant";
    private static final long COOLDOWN_MS = 120000;
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int READ_TIMEOUT = 30000;

    private static GeminiClient instance;
    private static long lastRequestTime = 0;
    private static boolean isRunning = false;
    private static boolean singleRequestRunning = false;
    private static boolean dynamicRequestRunning = false;
    private static long lastDynamicRequestTime = 0;

    private final Context context;
    private final Handler mainHandler;
    private final Random random = new Random();

    private static final String[] FORBIDDEN_PATTERNS = {
        "давай сделаем это", "сделаем это", "хочу тебя", "поцелуй", 
        "обними", "раздень", "грязн", "секс", "интим", "нравится когда трогаешь",
        "потрогай меня", "еще раз", "глубже", "сильнее", "мой милый", "мой дорогой",
        "ты мой", "продолжай", "не останавливайся", "горяч", "детка", "малыш"
    };

    public interface DebugLogger {
        void onLog(String message);
    }

    private DebugLogger debugLogger = null;

    public void setDebugLogger(DebugLogger logger) {
        this.debugLogger = logger;
    }

    private void log(String message) {
        Log.d(TAG, message);
        if (debugLogger != null) {
            final String msg = message;
            mainHandler.post(new Runnable() {
                public void run() {
                    if (debugLogger != null) debugLogger.onLog(msg);
                }
            });
        }
    }

    public interface GeminiCallback {
        void onResponse(String text);
        void onError(String error);
    }

    private GeminiClient(Context context) {
        this.context = context.getApplicationContext();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized GeminiClient getInstance(Context context) {
        if (instance == null) {
            instance = new GeminiClient(context);
        }
        return instance;
    }

    public String encryptKey(String key) {
        if (key == null) return "";
        byte[] bytes = key.getBytes();
        for (int i = 0; i < bytes.length; i++) bytes[i] ^= 0x5A;
        return Base64.encodeToString(bytes, Base64.DEFAULT).trim();
    }

    private String decryptKey(String encrypted) {
        if (encrypted == null || encrypted.isEmpty()) return "";
        try {
            byte[] bytes = Base64.decode(encrypted, Base64.DEFAULT);
            for (int i = 0; i < bytes.length; i++) bytes[i] ^= 0x5A;
            return new String(bytes);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    public String getApiKey() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String encryptedKey = prefs.getString(KEY_API_KEY_ENC, "");
        return decryptKey(encryptedKey);
    }

    private String sanitizeResponse(String text) {
        if (text == null) return "";
        text = text.trim().replaceAll("^\"|\"$", "");
        text = text.replaceAll("^[.,]+|[.,]+$", "").trim();
        text = text.replaceAll("\\s{2,}", " ");
        text = text.replace("я так сонная", "я такая сонная")
                   .replace("я так рада", "я такая рада")
                   .replace("я так счастлива", "я такая счастливая")
                   .replace("я так одинока", "я такая одинокая")
                   .replace("я так голодна", "я такая голодная")
                   .replace("я так напугана", "я такая напуганная")
                   .replace("я так спокойная", "я такая спокойная")
                   .replace("я так энергичная", "я такая энергичная");
        return text;
    }

    private boolean isSafePhrase(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase();
        for (String pattern : FORBIDDEN_PATTERNS) {
            if (lower.contains(pattern)) return false;
        }
        return true;
    }

    public void updateAllDynamicPhrases(String operatorContext, GeminiCallback callback) {
        generateDynamicPhrases(
            Arrays.asList("tap_phrases", "drag_phrases", "lonely_phrases", "idle_phrases", "boredom_phrases", "return_phrases", "app_reaction_phrases", "mood_happy"),
            operatorContext,
            callback
        );
    }

    public void generateDynamicPhrases(final List<String> categories, String operatorContext, final GeminiCallback callback) {
        synchronized (GeminiClient.class) {
            if (dynamicRequestRunning) {
                if (callback != null) callback.onError("busy");
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastDynamicRequestTime < 60000) {
                if (callback != null) callback.onError("cooldown");
                return;
            }
            dynamicRequestRunning = true;
        }

        final String apiKey = getApiKey();
        if (apiKey.isEmpty()) {
            synchronized (GeminiClient.class) { dynamicRequestRunning = false; }
            if (callback != null) callback.onError("no_key");
            return;
        }

        final StringBuilder catStr = new StringBuilder();
        for (String c : categories) catStr.append(c).append(", ");

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject json = new JSONObject();
                    json.put("model", MODEL);
                    json.put("max_tokens", 500);
                    json.put("temperature", 0.7);
                    
                    JSONArray messages = new JSONArray();
                    JSONObject sys = new JSONObject();
                    sys.put("role", "system");
                    sys.put("content", "Ты — Диана из Pragmata. Маленькая девочка-ИИ. Тон: тихий, застенчивый, искренний, немного печальный. " +
                        "Твоя речь полностью детская, невинная и живая. Короткие фразы (2-5 слов). Без точек. " +
                        "ЗАПРЕЩЕНО: любые романтические, интимные темы, а также официальные или роботоподобные слова. " +
                        "Никаких 'пожалуйста', 'коснитесь', 'сенсоры', 'установлено', 'активен'. Только простая речь.");
                    messages.put(sys);

                    JSONObject user = new JSONObject();
                    user.put("role", "user");
                    user.put("content", "Сгенерируй по 8 невинных живых детских фраз для категорий: " + catStr.toString() + ". Формат: {\"category\":[\"phrase\"]}");
                    messages.put(user);
                    json.put("messages", messages);

                    HttpURLConnection conn = (HttpURLConnection) new URL(API_URL).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setConnectTimeout(CONNECT_TIMEOUT);
                    conn.setReadTimeout(READ_TIMEOUT);
                    conn.setDoOutput(true);

                    OutputStream os = conn.getOutputStream();
                    os.write(json.toString().getBytes("UTF-8"));
                    os.flush(); os.close();

                    if (conn.getResponseCode() == 200) {
                        BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder response = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null) response.append(line);
                        in.close();

                        JSONObject respJson = new JSONObject(response.toString());
                        String content = respJson.getJSONArray("choices").getJSONObject(0)
                                .getJSONObject("message").getString("content").trim();
                        
                        if (content.startsWith("```json")) content = content.substring(7);
                        else if (content.startsWith("```")) content = content.substring(3);
                        if (content.endsWith("```")) content = content.substring(0, content.length() - 3);
                        content = content.trim();

                        final JSONObject result = new JSONObject(content);
                        lastDynamicRequestTime = System.currentTimeMillis();

                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                for (String cat : categories) {
                                    if (result.has(cat)) {
                                        try {
                                            JSONArray arr = result.getJSONArray(cat);
                                            java.util.ArrayList<String> list = new java.util.ArrayList<String>();
                                            for (int i=0; i<arr.length(); i++) list.add(arr.getString(i));
                                            PhraseManager.getInstance(context).updateCategory(cat, list);
                                        } catch (Exception ignored) {}
                                    }
                                }
                                if (callback != null) callback.onResponse("success");
                            }
                        });
                    } else {
                        final int code = conn.getResponseCode();
                        BufferedReader errReader = null;
                        try {
                            errReader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                            StringBuilder errBody = new StringBuilder();
                            String errLine;
                            while ((errLine = errReader.readLine()) != null) errBody.append(errLine);
                            Log.e(TAG, "HTTP " + code + ": " + errBody.toString());
                        } catch (Exception ignored) {} finally {
                            if (errReader != null) try { errReader.close(); } catch (Exception ignored) {}
                        }
                        final int finalCode = code;
                        mainHandler.post(new Runnable() { @Override public void run() { 
                            if (callback != null) {
                                if (finalCode == 429) callback.onError("rate_limit");
                                else if (finalCode == 401) callback.onError("invalid_key");
                                else callback.onError("http_" + finalCode);
                            }
                        }});
                    }
                } catch (Exception e) {
                    final String err = e.getMessage();
                    mainHandler.post(new Runnable() { @Override public void run() { if (callback != null) callback.onError(err); } });
                } finally {
                    synchronized (GeminiClient.class) { dynamicRequestRunning = false; }
                }
            }
        }).start();
    }

    public void analyzeContext(final String contextJson, final AnalysisCallback callback) {
        final String apiKey = getApiKey();
        if (apiKey.isEmpty()) {
            if (callback != null) callback.onError("no_key");
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject json = new JSONObject();
                    json.put("model", MODEL);
                    json.put("max_tokens", 100);
                    json.put("temperature", 0.4);

                    JSONArray messages = new JSONArray();
                    JSONObject sys = new JSONObject();
                    sys.put("role", "system");
                    sys.put("content", "Ты анализируешь состояние пользователя для ИИ-компаньона Дианы. Отвечай ТОЛЬКО в формате:\nmood=calm\nenergy=medium\ntalkChance=30\ncategory=idle\npriority=low\nsocial_level=medium\ninteraction=passive\nrecommended_mode=observant\n\nДопустимые значения:\nmood: calm, happy, lonely, sleepy, curious\nenergy: low, medium, high\ntalkChance: число от 0 до 100\ncategory: tap, greeting, morning, night, lonely, boredom, idle, music, battery, charger, notification, shake, app_reaction, evening, day_break\npriority: low, medium, high, critical\nsocial_level: low, medium, high\ninteraction: active, passive\nrecommended_mode: quiet, talkative, caring, observant");
                    messages.put(sys);

                    JSONObject user = new JSONObject();
                    user.put("role", "user");
                    user.put("content", "Данные: " + contextJson);
                    messages.put(user);
                    json.put("messages", messages);

                    HttpURLConnection conn = (HttpURLConnection) new URL(API_URL).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(10000);
                    conn.setDoOutput(true);
                    OutputStream os = conn.getOutputStream();
                    os.write(json.toString().getBytes("UTF-8"));
                    os.flush(); os.close();

                    if (conn.getResponseCode() == 200) {
                        BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder response = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null) response.append(line);
                        in.close();

                        JSONObject respJson = new JSONObject(response.toString());
                        final String content = respJson.getJSONArray("choices").getJSONObject(0)
                            .getJSONObject("message").getString("content").trim();

                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                if (callback != null) callback.onResponse(content);
                            }
                        });
                    } else {
                        final int errCode = conn.getResponseCode();
                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                if (callback != null) {
                                    if (errCode == 429) callback.onError("rate_limit");
                                    else if (errCode == 401) callback.onError("invalid_key");
                                    else callback.onError("http_" + errCode);
                                }
                            }
                        });
                    }
                } catch (Exception e) {
                    final String err = e.getMessage();
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            if (callback != null) callback.onError(err);
                        }
                    });
                }
            }
        }).start();
    }

    public interface AnalysisCallback {
        void onResponse(String params);
        void onError(String error);
    }

    public synchronized boolean isAvailable() {
        return !isRunning && !singleRequestRunning && !dynamicRequestRunning && (System.currentTimeMillis() - lastRequestTime >= COOLDOWN_MS);
    }

    public void generateSinglePhrase(final String contextInfo, final SinglePhraseCallback callback) {
        synchronized (GeminiClient.class) {
            if (singleRequestRunning) {
                if (callback != null) callback.onError("busy");
                return;
            }
            singleRequestRunning = true;
        }
        final String apiKey = getApiKey();
        if (apiKey.isEmpty()) {
            synchronized (GeminiClient.class) { singleRequestRunning = false; }
            if (callback != null) callback.onError("no_key");
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                try {
                    JSONObject json = new JSONObject();
                    json.put("model", MODEL);
                    json.put("max_tokens", 60);
                    json.put("temperature", 0.9);
                    JSONArray messages = new JSONArray();
                    JSONObject sys = new JSONObject();
                    sys.put("role", "system");
                    sys.put("content", "Ты Диана — тихий ИИ-компаньон. Отвечай одной короткой фразой 2-6 слов. Без точек в конце. Без кавычек. Только текст фразы.");
                    messages.put(sys);
                    JSONObject user = new JSONObject();
                    user.put("role", "user");
                    user.put("content", contextInfo);
                    messages.put(user);
                    json.put("messages", messages);

                    HttpURLConnection conn = (HttpURLConnection) new URL(API_URL).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(15000);
                    conn.setDoOutput(true);
                    OutputStream os = conn.getOutputStream();
                    os.write(json.toString().getBytes("UTF-8"));
                    os.flush(); os.close();

                    if (conn.getResponseCode() == 200) {
                        BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder response = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null) response.append(line);
                        in.close();
                        JSONObject respJson = new JSONObject(response.toString());
                        String content = respJson.getJSONArray("choices").getJSONObject(0)
                            .getJSONObject("message").getString("content").trim();
                        final String safe = sanitizeResponse(content);
                        if (!isSafePhrase(safe) || safe.length() < 2) {
                            mainHandler.post(new Runnable() { public void run() { if (callback != null) callback.onError("unsafe"); } });
                        } else {
                            mainHandler.post(new Runnable() { public void run() { if (callback != null) callback.onResponse(safe); } });
                        }
                    } else {
                        final int code = conn.getResponseCode();
                        mainHandler.post(new Runnable() { public void run() { if (callback != null) callback.onError("http_" + code); } });
                    }
                } catch (Exception e) {
                    final String err = e.getMessage();
                    mainHandler.post(new Runnable() { public void run() { if (callback != null) callback.onError(err); } });
                } finally {
                    synchronized (GeminiClient.class) { singleRequestRunning = false; }
                }
            }
        }).start();
    }

    public interface SinglePhraseCallback {
        void onResponse(String text);
        void onError(String error);
    }
}
