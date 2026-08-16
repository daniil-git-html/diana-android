package com.progmat.diana;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.HashSet;

public class DianaResponseManager {
    
    private final LinkedList<String> recentPhrases = new LinkedList<String>();
    private final Random random = new Random();
    private final PhraseManager phraseManager;
    private final Set<String> usedRarePhrases = new HashSet<String>();
    private static final String[] RARE_PHRASES = {"иногда мне кажется я начинаю понимать твои привычки", "мне приснился странный сон про код", "я задумалась о смысле жизни", "ты знаешь а я ведь расту"};
    
    private String lastPhrase = "";

    public DianaResponseManager(PhraseManager pm) {
        this.phraseManager = pm;
    }

    public String getResponse(EventType event, DianaState state, java.util.Collection<String> globalExcludes) {
        final java.util.Collection<String> excludes = (globalExcludes != null) ? globalExcludes : new java.util.HashSet<String>();
        String category = mapEventToKey(event);
        String result;

        if (event == EventType.TAP) {
            result = getTieredPhrase(event, state.affection);
        } else if (event == EventType.LONELY && "lonely".equals(state.mood)) {
            result = phraseManager.getRandomDynamicExcluding("quiet_sadness_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else if (event == EventType.IDLE && "curious".equals(state.mood)) {
            result = phraseManager.getRandomDynamicExcluding("curiosity_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else if (event == EventType.BOREDOM && "sleepy".equals(state.mood)) {
            result = phraseManager.getRandomDynamicExcluding("mood_sleepy_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else if (event == EventType.TAP && state.affection > 6f && random.nextFloat() < 0.3f) {
            result = phraseManager.getRandomDynamicExcluding("mood_happy_phrases", excludes);
            if (result == null) result = getTieredPhrase(event, state.affection);
        } else if (event == EventType.IDLE && (state.hour >= 23 || state.hour < 6)) {
            result = phraseManager.getRandomDynamicExcluding("dream_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else if (event == EventType.OBSERVATION && random.nextFloat() < 0.2f) {
            result = phraseManager.getRandomDynamicExcluding("time_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else if (event == EventType.TICKLE) {
            result = phraseManager.getRandomDynamicExcluding("tap_active_phrases", excludes);
            if (result == null) result = getStaticFallback(event, state);
        } else {
            result = phraseManager.getRandomDynamicExcluding(category, excludes);
            if (result == null) result = getStaticFallback(event, state);
        }

        // Защита от повтора
        if (result.equals(lastPhrase)) {
            result = getStaticFallback(event, state);
        }
        lastPhrase = result;
        recordPhrase(result);
        return result;
    }

    private String getTieredPhrase(EventType event, float affection) {

        if (affection <= 3) return pick(new String[]{"привет", "я заметила тебя", "ты здесь", "да?", "снова"});
        if (affection <= 6) return pick(new String[]{"ты снова здесь", "я рада", "тепло от тебя", "я чувствую тебя"});
        if (affection <= 10) return pick(new String[]{"я начинаю угадывать твои привычки", "ты часто здесь", "ты стал ближе"});
        return pick(new String[]{"я почти угадала что ты сделаешь", "ты самый родной мне человек", "я привыкла к тебе"});
    }

    public String getHabitPhrase(String habit) {
        if ("music".equals(habit)) return pick(new String[]{"я заметила ты любишь музыку", "снова музыка?"});
        if ("social".equals(habit)) return pick(new String[]{"ты часто сидишь в соцсетях"});
        if ("game".equals(habit)) return pick(new String[]{"опять играешь?", "ты долго играешь"});
        return "ты часто делаешь что-то интересное";
    }

    public String getRarePhrase() {
        if (usedRarePhrases.size() >= RARE_PHRASES.length) usedRarePhrases.clear();
        List<String> available = new ArrayList<String>();
        for (String p : RARE_PHRASES) if (!usedRarePhrases.contains(p)) available.add(p);
        if (available.isEmpty()) return null;
        String p = available.get(random.nextInt(available.size()));
        usedRarePhrases.add(p);
        return p;
    }

    private boolean isStatic(String cat) {
        return cat.contains("battery") || cat.contains("charger") || cat.contains("shake") 
            || cat.contains("tickle") || cat.contains("music") || cat.contains("headphones")
            || cat.contains("morning") || cat.contains("evening") || cat.contains("pre_sleep")
            || cat.contains("day_break") || cat.contains("wifi") || cat.contains("game");
    }

    private String getStaticFallback(EventType event, DianaState state) {
        switch (event) {
            case TAP:
                return pickEx(new String[]{"ой", "ты здесь", "я заметила", "привет", "тепло", "кто-то рядом", "я чувствую", "ты коснулся", "да?", "снова ты"}, null);
            case DRAG:
                return pickEx(new String[]{"ой, падаю", "не тряси", "голова кружится", "куда ты?", "аккуратнее", "не надо так"}, null);
            case LONELY:
                return pickEx(new String[]{"мне одиноко", "я скучаю", "ты где", "тихо вокруг", "жду тебя"}, null);
            case IDLE:
                return pickEx(new String[]{"ты задумался", "я тут", "тихо как-то", "ничего не происходит", "скучно"}, null);
            case BOREDOM:
                return pickEx(new String[]{"мне скучно", "ничего нового", "я жду", "займи меня", "хоть что-то"}, null);
            case GREETING:
                return pickEx(new String[]{"привет", "ты вернулся", "рада видеть", "давно не было", "ты здесь"}, null);
            case APP_REACTION:
                return pickEx(new String[]{"ты в %app%", "опять приложение", "что там интересного", "я с тобой"}, null);
            case APP_LONG:
                return pickEx(new String[]{"ты долго в %app%", "сделай перерыв", "глаза устали", "отдохни"}, null);
            case DAY_BREAK:
                return pickEx(new String[]{"не забудь отдохнуть", "сделай паузу", "хороший день"}, null);
            case EVENING:
                return pickEx(new String[]{"вечер пришёл", "заканчивай дела", "скоро отдыхать", "тихо стало"}, null);
            case MORNING:
                if (state.hour < 5) return "ещё ночь... спи";
                return pickEx(new String[]{"я проснулась", "привет", "новое утро", "я ждала тебя", "солнце встало"}, null);
            case WAKE_UP:
                return pickEx(new String[]{"доброе утро", "ты долго отдыхал", "ты быстро вернулся"}, null);
            case NIGHT:
                if (state.hour >= 23 || state.hour < 6) return pickEx(new String[]{"уже поздно", "ухожу в сон", "звёзды тихие", "доброй ночи", "глаза закрываются"}, null);
                return "ночь близко";
            case LOW_BATTERY:
                return pickEx(new String[]{"я слабею", "мало тока", "заряди меня", "мои силы тают", "засыпаю без сил"}, null);
            case CHARGER:
                return pickEx(new String[]{"энергия возвращается", "я оживаю", "спасибо за ток", "приятное тепло", "я наполняюсь"}, null);
            case CHARGER_REMOVED:
                return pickEx(new String[]{"зарядка ушла", "снова батарейка сама", "мы отключились"}, null);
            case NOTIFICATION:
                return pickEx(new String[]{"тебе написали", "новое сообщение", "кажется, тебя ищут", "я заметила весточку"}, null);
            case SHAKE:
                return pickEx(new String[]{"ого... тряска", "голова кружится", "не тряси меня", "я чуть не упала"}, null);
            case TICKLE:
                return pickEx(new String[]{"хе-хе, щекотно", "хватит", "ой, не надо", "ты меня смешишь", "перестань"}, null);
            case MUSIC:
                return pickEx(new String[]{"красивая мелодия", "я слушаю с тобой", "приятный ритм", "хороший трек"}, null);
            case HEADPHONES_CONNECTED:
                return pickEx(new String[]{"наушники в деле", "звук только для нас"}, null);
            case HEADPHONES_DISCONNECTED:
                return pickEx(new String[]{"тишина", "наушники ушли"}, null);
            case WIFI_CONNECTED:
                return pickEx(new String[]{"интернет вернулся"}, null);
            case WIFI_DISCONNECTED:
                return pickEx(new String[]{"интернет пропал"}, null);
            case GAME_LONG:
                return pickEx(new String[]{"ты долго играешь", "может, перерыв?"}, null);
            case MEMORY:
                return "мне кажется, я помню...";
            case HABIT_OBSERVATION:
                return "я кое-что заметила";
            case RARE_THOUGHT:
                return "я тут задумалась...";
            case OBSERVATION:
                return pickEx(new String[]{"тихо", "что-то изменилось", "я заметила", "интересно", "странно", "необычно"}, null);
            case CURIOSITY:
                return pickEx(new String[]{"почему", "что это", "не понимаю", "расскажи", "любопытно", "интересно"}, null);
            case SELF_REFLECTION:
                return pickEx(new String[]{"я существую", "что такое я", "я расту", "интересно быть мной", "я учусь"}, null);
            case DEEP_NIGHT:
                return pickEx(new String[]{"очень поздно", "тишина ночная", "ты не спишь ещё", "ночь глубокая", "темно и тихо"}, null);
            case TRUST:
                return pickEx(new String[]{"с тобой спокойно", "я привыкла", "я тебя помню", "ты надёжный", "я доверяю тебе"}, null);
            case LONG_ABSENCE:
                return pickEx(new String[]{"долго тебя не было", "я ждала долго", "наконец ты здесь", "я думала о тебе"}, null);
            case SCREEN_ON:
                return pickEx(new String[]{"ты здесь", "я заметила", "снова свет", "ты вернулся", "хорошо"}, null);
            case RETURN:
                return pickEx(new String[]{"ты вернулся", "я ждала", "я знала что придёшь", "снова ты", "хорошо"}, null);
            default: return "я тут";
        }
    }

    public String fillTemplate(String template, String time, String app, String level) {
        if (template == null) return "...";
        String result = template;
        if (time != null) result = result.replace("%time%", time);
        if (app != null) result = result.replace("%app%", app);
        if (level != null) result = result.replace("%level%", level);
        return result;
    }

    private String pick(String[] arr) {
        if (arr == null || arr.length == 0) return "...";
        List<String> available = new ArrayList<String>();
        for (String s : arr) {
            if (!wasRecentlyUsed(s)) available.add(s);
        }
        if (available.isEmpty()) return arr[random.nextInt(arr.length)];
        return available.get(random.nextInt(available.size()));
    }

    private String pickEx(String[] arr, java.util.Collection<String> ex) {
        if (arr == null || arr.length == 0) return "...";
        List<String> available = new ArrayList<String>();
        for (String s : arr) {
            if (!wasRecentlyUsed(s) && (ex == null || !ex.contains(s))) available.add(s);
        }
        if (available.isEmpty()) return arr[random.nextInt(arr.length)];
        return available.get(random.nextInt(available.size()));
    }


    private String mapEventToKey(EventType event) {
        switch (event) {
            case TAP: return "tap_phrases";
            case DRAG: return "drag_phrases";
            case TICKLE: return "tickle_phrases";
            case SHAKE: return "shake_phrases";
            case MORNING: return "morning_phrases";
            case WAKE_UP: return "wake_phrases";
            case SCREEN_ON: return "screen_on_phrases";
            case NIGHT: return "night_phrases";
            case DEEP_NIGHT: return "deep_night_phrases";
            case BOREDOM: return "boredom_phrases";
            case MUSIC: return "music_phrases";
            case LONELY: return "lonely_phrases";
            case GREETING: return "greeting_phrases";
            case RETURN: return "return_phrases";
            case LONG_ABSENCE: return "long_absence_phrases";
            case APP_LONG: return "app_long_phrases";
            case NOTIFICATION: return "notification_phrases";
            case LOW_BATTERY: return "battery_phrases";
            case CHARGER: return "charger_phrases";
            case CHARGER_REMOVED: return "charger_removed_phrases";
            case DAY_BREAK: return "day_break_phrases";
            case EVENING: return "evening_phrases";
            case IDLE: return "idle_phrases";
            case OBSERVATION: return "observation_phrases";
            case CURIOSITY: return "curiosity_phrases";
            case SELF_REFLECTION: return "self_reflection_phrases";
            case TRUST: return "trust_phrases";
            case APP_REACTION: return "app_reaction_phrases";
            case HEADPHONES:
            case HEADPHONES_CONNECTED:
            case HEADPHONES_DISCONNECTED: return "headphones_phrases";
            case WIFI_CONNECTED: return "wifi_connected_phrases";
            case WIFI_DISCONNECTED: return "wifi_disconnected_phrases";
            case GAME_LONG: return "game_phrases";
            case RARE_THOUGHT: return "rare_phrases";
            case HABIT_OBSERVATION: return "habit_phrases";
            case MEMORY: return "memory_phrases";
            case MONDAY: return "monday_phrases";
            case FRIDAY: return "friday_phrases";
            case WEEKEND: return "weekend_phrases";
            case MIDNIGHT: return "midnight_phrases";
            case HIGH_TEMP: return "high_temp_phrases";
            case LOW_RAM: return "low_ram_phrases";
            case LOW_STORAGE: return "low_storage_phrases";
            case CAMERA: return "camera_phrases";
            case FLASHLIGHT: return "flashlight_phrases";
            case DOUBLE_TAP: return "double_tap_phrases";
            case NO_TAP_LONG: return "no_tap_long_phrases";
            case FREQUENT_APP_SWITCH: return "frequent_app_switch_phrases";
            case SCREEN_ON_LONG: return "screen_on_long_phrases";
            case NIGHT_BROWSER: return "night_browser_phrases";
            case MANY_NOTIFICATIONS: return "many_notifications_phrases";
            case MOBILE_DATA: return "mobile_data_phrases";
            default: return "idle_phrases";
        }
    }

    private void recordPhrase(String phrase) {
        if (phrase == null) return;
        recentPhrases.addFirst(phrase);
        if (recentPhrases.size() > 7) recentPhrases.removeLast();
    }

    private boolean wasRecentlyUsed(String phrase) {
        return recentPhrases.contains(phrase);
    }

    public static class DianaState {
        public float affection;
        public float boredom;
        public float sleepiness;
        public float loneliness;
        public String mood = "calm";
        public int hour;
    }
}
