package com.progmat.diana;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.*;

public class PhraseManager {
    private static final String FILE_NAME = "phrases_v2.json";
    private static final String DYNAMIC_FILE_NAME = "dynamic_phrases.json";
    private static PhraseManager instance;
    private final Context context;
    private JSONObject dynamicData;
    private final Random random = new Random();

    private PhraseManager(Context context) {
        this.context = context.getApplicationContext();
        load();
    }

    public static synchronized PhraseManager getInstance(Context context) {
        if (instance == null) instance = new PhraseManager(context);
        return instance;
    }

    private void load() {
        // Сначала пробуем загрузить из assets (основная база)
        try {
            java.io.InputStream is = context.getAssets().open(FILE_NAME);
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(is));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            dynamicData = new JSONObject(sb.toString());
        } catch (Exception e) {
            dynamicData = new JSONObject();
        }

        // Поверх мержим динамические фразы если есть
        try {
            java.io.File dynFile = new java.io.File(context.getFilesDir(), DYNAMIC_FILE_NAME);
            if (dynFile.exists()) {
                java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(dynFile));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                JSONObject dynData = new JSONObject(sb.toString());
                java.util.Iterator<String> keys = dynData.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    dynamicData.put(key, dynData.getJSONArray(key));
                }
            }
        } catch (Exception ignored) {}
    }

    public String getRandomDynamic(String category) {
        if (dynamicData == null || !dynamicData.has(category)) return null;
        try {
            JSONArray arr = dynamicData.getJSONArray(category);
            if (arr.length() == 0) return null;
            return arr.getString(random.nextInt(arr.length()));
        } catch (Exception e) {
            return null;
        }
    }

    public String getRandomDynamicExcluding(String category, java.util.Collection<String> excludes) {
        if (dynamicData == null || !dynamicData.has(category)) return null;
        try {
            JSONArray arr = dynamicData.getJSONArray(category);
            if (arr.length() == 0) return null;
            java.util.List<String> available = new java.util.ArrayList<String>();
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.getString(i);
                if (excludes == null || !excludes.contains(s)) available.add(s);
            }
            if (available.isEmpty()) {
                return arr.getString(random.nextInt(arr.length()));
            }
            return available.get(random.nextInt(available.size()));
        } catch (Exception e) {
            return null;
        }
    }

    public void updateCategory(String category, List<String> newPhrases) {
        try {
            JSONArray oldArr = dynamicData.has(category) ? dynamicData.getJSONArray(category) : new JSONArray();
            List<String> combined = new ArrayList<String>();
            
            // 1. Сохраняем 3 УНИКАЛЬНЫЕ старые фразы для преемственности
            if (oldArr.length() > 0) {
                List<String> oldList = new ArrayList<String>();
                for (int i = 0; i < oldArr.length(); i++) oldList.add(oldArr.getString(i));
                Collections.shuffle(oldList);
                for (int i = 0; i < Math.min(3, oldList.size()); i++) {
                    combined.add(oldList.get(i));
                }
            }
            
            // 2. Добавляем новые отфильтрованные фразы
            for (String p : newPhrases) {
                String clean = sanitize(p);
                if (isValid(clean) && !combined.contains(clean)) {
                    combined.add(clean);
                }
            }

            JSONArray finalArr = new JSONArray();
            for (String s : combined) finalArr.put(s);
            dynamicData.put(category, finalArr);
            save();
        } catch (Exception e) {
            Log.e("DianaPhrases", "Update error", e);
        }
    }

    private String sanitize(String s) {
        if (s == null) return "";
        s = s.trim().replaceAll("^[.,]+|[.,]+$", ""); 
        // Исправления грамматики и удаление роботоподобных слов
        s = s.replace("я так сонная", "я такая сонная")
             .replace("я так грустная", "я такая грустная")
             .replace("я так рада", "я такая рада")
             .replace("я так одинокая", "я такая одинокая")
             .replace("я так счастливая", "я такая счастливая")
             .replace("пожалуйста", "")
             .replace("коснитесь", "трогай")
             .replace("установлено", "")
             .replace("зафиксировано", "");
        // Осторожное исправление "я так рада" (только если это конец фразы или отдельная фраза)
        if (s.equals("я так рада")) s = "я такая рада";
        return s.trim();
    }

    private boolean isValid(String s) {
        // Минимум 3 символа ("ой!", "да?", "нет")
        if (s == null || s.length() < 3 || s.length() > 65) return false;
        String l = s.toLowerCase();
        // Запрещенные паттерны: романтика, интим, роботоподобные слова
        String[] forbidden = {
            "секс", "интим", "обними", "поцелуй", "люблю", "хочу тебя", "мой милый", 
            "мой дорогой", "ты мой", "сделаем это", "продолжай", "не останавливайся",
            "грязн", "горяч", "детка", "малыш", "любимый", "милая", "красотка", "сексуаль",
            "вместе навсегда", "только мой", "нужен мне", "скучаю по телу",
            "пожалуйста", "коснитесь", "чудесно", "великолепно", "превосходно", "харизматичн",
            "активен", "сенсор", "установлен", "зафиксировано", "стабилизация"
        };
        for (String pattern : forbidden) {
            if (l.contains(pattern)) return false;
        }
        return true;
    }

    private void save() {
        try {
            BufferedWriter bw = new BufferedWriter(new FileWriter(new File(context.getFilesDir(), DYNAMIC_FILE_NAME)));
            bw.write(dynamicData.toString());
            bw.close();
        } catch (Exception ignored) {}
    }

    // Для обратной совместимости, если нужно
    public void loadPhrases() { load(); }
    public boolean isLoaded() { return dynamicData != null && dynamicData.length() > 0; }
    public String getRandom(String key, String[] fallback) {
        String dyn = getRandomDynamic(key);
        if (dyn != null) return dyn;
        return (fallback != null && fallback.length > 0) ? fallback[random.nextInt(fallback.length)] : "...";
    }
}
