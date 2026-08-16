package com.progmat.diana;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MemoryManager {
    private static final String TAG = "DianaMemory";
    private static final String PREFS_NAME = "DianaPrefs";
    private static final String FILE_PROFILE = "diana_profile.json";
    private static final String FILE_LOG = "diana_log.json";
    private static final String FILE_PROFILE_V2 = "operator_profile_v2.json";
    private static final int MAX_LOG_ENTRIES = 200;

    public static final String EVENT_MUSIC = "music";
    public static final String EVENT_APP_LONG = "app_long";
    public static final String EVENT_NIGHT_ACTIVE = "night_active";
    public static final String EVENT_MOOD = "mood";
    public static final String EVENT_RETURN = "return";
    public static final String EVENT_BATTERY_LOW = "battery_low";
    public static final String EVENT_SLEEP = "sleep";
    public static final String EVENT_WAKE = "wake";

    private static MemoryManager instance;
    private final Context context;
    private final SharedPreferences prefs;

    private static final String KEY_LAST_GAME = "last_game";
    private static final String KEY_LAST_MUSIC_TIME = "last_music_time";
    private static final String KEY_LAST_LONG_SESSION = "last_long_session";
    private static final String KEY_LAST_LATE_NIGHT = "last_late_night";

    private MemoryManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        init();
    }

    public static synchronized MemoryManager getInstance(Context context) {
        if (instance == null) {
            instance = new MemoryManager(context);
        }
        return instance;
    }

    private void init() {
        cleanOldEvents();
    }

    public void recordAppUsage(String pkg) {
        if (pkg.contains("game")) prefs.edit().putLong(KEY_LAST_GAME, System.currentTimeMillis()).apply();
        else if (pkg.contains("music") || pkg.contains("spotify")) prefs.edit().putLong(KEY_LAST_MUSIC_TIME, System.currentTimeMillis()).apply();
    }

    public void recordLongSession() { prefs.edit().putLong(KEY_LAST_LONG_SESSION, System.currentTimeMillis()).apply(); }
    public void recordLateNight() { prefs.edit().putLong(KEY_LAST_LATE_NIGHT, System.currentTimeMillis()).apply(); }

    public List<String> checkMemories() {
        List<String> memories = new ArrayList<String>();
        long now = System.currentTimeMillis();
        if (now - prefs.getLong(KEY_LAST_GAME, 0) > 20 * 3600000L && now - prefs.getLong(KEY_LAST_GAME, 0) < 28 * 3600000L) memories.add("ты вчера долго играл");
        if (now - prefs.getLong(KEY_LAST_MUSIC_TIME, 0) > 3 * 24 * 3600000L) memories.add("давно музыку не включал");
        if (now - prefs.getLong(KEY_LAST_LONG_SESSION, 0) < 24 * 3600000L) memories.add("ты вчера долго сидел в телефоне");
        if (now - prefs.getLong(KEY_LAST_LATE_NIGHT, 0) < 24 * 3600000L) memories.add("ты поздно лёг вчера");
        return memories;
    }

    public void registerHabit(String category, String detail) {
        try {
            JSONObject profile = getProfileObject();
            JSONArray habits = profile.optJSONArray("habits");
            if (habits == null) habits = new JSONArray();
            JSONObject habit = new JSONObject();
            habit.put("cat", category);
            habit.put("ts", System.currentTimeMillis());
            habits.put(habit);
            profile.put("habits", habits);
            saveProfileObject(profile);
        } catch (JSONException ignored) {}
    }

    public String getDominantHabit() {
        try {
            JSONObject profile = getProfileObject();
            JSONArray habits = profile.optJSONArray("habits");
            if (habits == null) return null;
            Map<String, Integer> counts = new HashMap<String, Integer>();
            long weekAgo = System.currentTimeMillis() - 7 * 24 * 3600000L;
            for (int i = 0; i < habits.length(); i++) {
                JSONObject h = habits.getJSONObject(i);
                if (h.getLong("ts") > weekAgo) {
                    String cat = h.getString("cat");
                    Integer prev = counts.get(cat); counts.put(cat, prev == null ? 1 : prev + 1);
                }
            }
            String dom = null; int max = 0;
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() > max) { max = e.getValue(); dom = e.getKey(); }
            }
            return dom;
        } catch (Exception e) { return null; }
    }

    public void incrementNotificationCount(String pkg) {
        String key = "notif_count_" + pkg.toLowerCase();
        int count = prefs.getInt(key, 0);
        prefs.edit().putInt(key, count + 1).apply();
    }

    public void logEvent(String type, String detail) {
        try {
            JSONArray log = getLogArray();
            JSONObject event = new JSONObject();
            event.put("ts", System.currentTimeMillis());
            event.put("type", type);
            event.put("d", detail != null ? detail : "");
            log.put(event);
            saveLogArray(log);
            cleanOldEvents();
        } catch (JSONException e) {
            Log.e(TAG, "Error logging event: " + type, e);
        }
    }

    public void cleanOldEvents() {
        try {
            JSONArray log = getLogArray();
            JSONArray newLog = new JSONArray();
            long sevenDaysAgo = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L);
            for (int i = 0; i < log.length(); i++) {
                JSONObject event = log.getJSONObject(i);
                if (event.getLong("ts") >= sevenDaysAgo) {
                    newLog.put(event);
                }
            }
            if (newLog.length() != log.length()) {
                saveLogArray(newLog);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error cleaning old events", e);
        }
    }

    public void updateProfile() {
        try {
            JSONArray log = getLogArray();
            long sevenDaysAgo = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L);
            int musicCount = 0, nightActiveCount = 0, returnCount = 0;
            final Map<String, Integer> appCounts = new HashMap<String, Integer>();
            for (int i = 0; i < log.length(); i++) {
                JSONObject event = log.getJSONObject(i);
                if (event.getLong("ts") < sevenDaysAgo) continue;
                String type = event.getString("type");
                if (EVENT_MUSIC.equals(type)) musicCount++;
                else if (EVENT_NIGHT_ACTIVE.equals(type)) nightActiveCount++;
                else if (EVENT_RETURN.equals(type)) returnCount++;
                else if (EVENT_APP_LONG.equals(type)) {
                    String app = event.optString("d");
                    if (app != null && !app.isEmpty()) {
                        Integer count = appCounts.get(app);
                        appCounts.put(app, (count == null ? 0 : count) + 1);
                    }
                }
            }
            JSONObject profile = getProfileObject();
            profile.put("name", prefs.getString("operator_name", "User"));
            profile.put("sleep_hour_avg", prefs.getInt("sleep_hour_avg", 0));
            profile.put("music_fan", musicCount >= 5);
            profile.put("night_owl", nightActiveCount >= 3);
            List<Map.Entry<String, Integer>> list = new ArrayList<Map.Entry<String, Integer>>(appCounts.entrySet());
            Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
                @Override public int compare(Map.Entry<String, Integer> o1, Map.Entry<String, Integer> o2) {
                    return o2.getValue().compareTo(o1.getValue());
                }
            });
            JSONArray favApps = new JSONArray();
            for (int i = 0; i < Math.min(3, list.size()); i++) favApps.put(list.get(i).getKey());
            profile.put("fav_apps", favApps);
            String tapStyle = "gentle";
            if (returnCount > 10) tapStyle = "active"; else if (returnCount < 2) tapStyle = "rare";
            profile.put("tap_style", tapStyle);
            profile.put("affection_peak", prefs.getFloat("affection_peak", 0f));
            saveProfileObject(profile);
        } catch (JSONException e) {
            Log.e(TAG, "Error updating profile", e);
        }
    }

    public String getContextForGroq() {
        try {
            JSONObject profile = getProfileObject();
            String name = profile.optString("name", "User");
            String note = prefs.getString("operator_profile", "");
            boolean nightOwl = profile.optBoolean("night_owl", false);
            boolean musicFan = profile.optBoolean("music_fan", false);
            float affection = prefs.getFloat("affection", 0f);
            float boredom = prefs.getFloat("boredom", 0f);
            float sleepiness = prefs.getFloat("sleepiness", 0f);
            int streakDays = getStreakDays();
            int returnCount = getReturnCountToday();
            int sleepHour = prefs.getInt("sleep_hour_avg", 0);
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            List<String> mems = checkMemories();
            StringBuilder memStr = new StringBuilder();
            for (String m : mems) { if (memStr.length() > 0) memStr.append(", "); memStr.append(m); }
            return "Оператор: " + name + ". Заметка: " + note + ". Time: " + hour + ":00. Affection: " + (int)affection + "/15. Boredom: " + (int)boredom + "/15. Sleepiness: " + (int)sleepiness + "/15. Owl: " + nightOwl + ". MusicFan: " + musicFan + ". Streak: " + streakDays + ". ReturnsToday: " + returnCount + ". SleepAvg: " + sleepHour + ":00. Memories: [" + memStr.toString() + "].";
        } catch (Exception e) { return "контекст недоступен"; }
    }

    public void saveMood(String mood, float affection, float boredom, float sleepiness) {
        String lastMood = prefs.getString("last_mood", "");
        if (!mood.equals(lastMood)) logEvent(EVENT_MOOD, mood);
        float peak = prefs.getFloat("affection_peak", 0f);
        if (affection > peak) prefs.edit().putFloat("affection_peak", affection).apply();
        prefs.edit().putString("last_mood", mood).putFloat("affection", affection).putFloat("boredom", boredom).putFloat("sleepiness", sleepiness).apply();
    }

    public void onServiceStart() {
        try {
            JSONObject profile = getProfileObject();
            profile.put("total_sessions", profile.optInt("total_sessions", 0) + 1);
            saveProfileObject(profile);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String lastDate = prefs.getString("last_active_date", "");
            if (!today.equals(lastDate)) {
                int totalDays = prefs.getInt("total_days_active", 0) + 1;
                prefs.edit().putString("last_active_date", today).putInt("total_days_active", totalDays).apply();
            }
            cleanOldEvents();
            updateProfile();
        } catch (Exception e) { Log.e(TAG, "Error in onServiceStart", e); }
    }

    public String getLastMood() { return prefs.getString("last_mood", ""); }
    public int getTotalDaysActive() { return prefs.getInt("total_days_active", 0); }
    public int getSleepHourAvg() { return prefs.getInt("sleep_hour_avg", 0); }

    public void recordReturn() {
        long now = System.currentTimeMillis();
        prefs.edit().putLong("last_return_time", now).putInt("return_count_today", prefs.getInt("return_count_today", 0) + 1).apply();
        logEvent(EVENT_RETURN, "");
    }

    public void recordSleepHour(int hour) {
        int prev = prefs.getInt("sleep_hour_avg", hour);
        int avg = (prev + hour) / 2;
        prefs.edit().putInt("sleep_hour_avg", avg).apply();
    }

    public int getStreakDays() { return prefs.getInt("total_days_active", 0); }
    public int getReturnCountToday() { return prefs.getInt("return_count_today", 0); }
    public void resetDailyCounters() { prefs.edit().putInt("return_count_today", 0).apply(); }

    private synchronized JSONObject getProfileObject() {
        String content = readFile(FILE_PROFILE);
        if (content == null || content.trim().isEmpty()) return new JSONObject();
        try {
            return new JSONObject(content);
        } catch (JSONException e) {
            String backup = readFile(FILE_PROFILE + ".bak");
            if (backup != null) { try { return new JSONObject(backup); } catch (JSONException ignored) {} }
            return new JSONObject();
        }
    }

    private synchronized void saveProfileObject(JSONObject profile) {
        String current = readFile(FILE_PROFILE);
        if (current != null && !current.trim().isEmpty()) writeFile(FILE_PROFILE + ".bak", current);
        writeFile(FILE_PROFILE, profile.toString());
    }

    private synchronized JSONArray getLogArray() {
        String content = readFile(FILE_LOG);
        if (content == null || content.trim().isEmpty()) return new JSONArray();
        try {
            return new JSONArray(content);
        } catch (JSONException e) {
            String backup = readFile(FILE_LOG + ".bak");
            if (backup != null) { try { return new JSONArray(backup); } catch (JSONException ignored) {} }
            return new JSONArray();
        }
    }

    private synchronized void saveLogArray(JSONArray log) {
        String current = readFile(FILE_LOG);
        if (current != null && !current.trim().isEmpty()) writeFile(FILE_LOG + ".bak", current);
        writeFile(FILE_LOG, log.toString());
        trimLog();
    }

    private void trimLog() {
        try {
            JSONArray log = getLogArray();
            if (log.length() <= MAX_LOG_ENTRIES) return;
            JSONArray trimmed = new JSONArray();
            int start = log.length() - MAX_LOG_ENTRIES;
            for (int i = start; i < log.length(); i++) trimmed.put(log.get(i));
            writeFile(FILE_LOG, trimmed.toString());
        } catch (Exception ignored) {}
    }

    private String readFile(String filename) {
        File file = new File(context.getFilesDir(), filename);
        if (!file.exists()) return null;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader(file));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        } catch (IOException e) { Log.e(TAG, "Read error: " + filename, e); return null; }
        finally { if (reader != null) { try { reader.close(); } catch (IOException ignored) {} } }
    }

    private void writeFile(String filename, String content) {
        BufferedWriter writer = null;
        try {
            File file = new File(context.getFilesDir(), filename);
            writer = new BufferedWriter(new FileWriter(file));
            writer.write(content);
        } catch (IOException e) { Log.e(TAG, "Write error: " + filename, e); }
        finally { if (writer != null) { try { writer.close(); } catch (IOException ignored) {} } }
    }

    public String getDiaryContext() {
        try {
            JSONArray log = getLogArray();
            long now = System.currentTimeMillis();
            long todayStart = now - 24 * 3600 * 1000L;

            int musicCount = 0, appLongCount = 0, wakeCount = 0;
            int notifCount = 0, highAffCount = 0;
            String lastApp = "";
            int sleepHour = -1;
            java.util.HashMap<String, Integer> appCounts = new java.util.HashMap<String, Integer>();

            for (int i = 0; i < log.length(); i++) {
                JSONObject event = log.getJSONObject(i);
                if (event.getLong("ts") < todayStart) continue;
                String type = event.getString("type");
                String detail = event.optString("d", "");
                if ("music".equals(type)) musicCount++;
                else if ("app_long".equals(type)) {
                    appLongCount++;
                    lastApp = detail;
                    Integer c = appCounts.get(detail);
                    appCounts.put(detail, c == null ? 1 : c + 1);
                } else if ("wake".equals(type)) wakeCount++;
                else if ("notification".equals(type)) notifCount++;
                else if ("high_affection".equals(type)) highAffCount++;
                else if ("sleep".equals(type) && !detail.isEmpty()) {
                    try { sleepHour = Integer.parseInt(detail); } catch (Exception ignored) {}
                }
            }

            float affection = prefs.getFloat("affection", 0f);
            String operatorName = prefs.getString("operator_name", "оператор");
            int totalDays = prefs.getInt("total_days_active", 0);

            StringBuilder ctx = new StringBuilder();
            ctx.append("Имя оператора: ").append(operatorName).append(". ");
            ctx.append("Дней вместе: ").append(totalDays).append(". ");
            ctx.append("Привязанность: ").append((int)affection).append("/15. ");
            ctx.append("За сегодня: ");
            ctx.append("музыка ").append(musicCount).append(" раз, ");
            ctx.append("долгих сессий в приложениях ").append(appLongCount).append(", ");
            ctx.append("уведомлений ").append(notifCount).append(", ");
            ctx.append("возвращений к телефону ").append(wakeCount).append(". ");
            if (!lastApp.isEmpty()) ctx.append("Последнее долгое приложение: ").append(lastApp).append(". ");
            if (sleepHour >= 0) ctx.append("Лёг спать в ").append(sleepHour).append(":00. ");
            if (highAffCount > 0) ctx.append("Были моменты близости. ");

            return ctx.toString();
        } catch (Exception e) {
            return "данные недоступны";
        }
    }

    public String generateDiaryPrompt() {
        String ctx = getDiaryContext();
        return "Ты Диана — тихий ИИ-компаньон. Напиши короткую запись в дневник от первого лица (3-5 предложений) о прошедшем дне. "
            + "Тон: тихий, наблюдательный, немного грустный или тёплый в зависимости от дня. "
            + "Не используй технические слова. Пиши как живое существо которое наблюдало за человеком весь день. "
            + "Данные о дне: " + ctx;
    }
}