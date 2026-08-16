package com.progmat.diana;

import android.content.SharedPreferences;

public class DianaState {
    public boolean isSleeping = false;
    public boolean isDozing = false;
    public boolean animationLocked = false;
    public boolean nightSleepMode = false;
    public boolean isScreenOn = true;
    public boolean isHeadsetConnected = false;
    
    public float affection = 0f;
    public float boredom = 0f;
    public float sleepiness = 0f;
    
    public DianaMood currentMood = DianaMood.CALM;
    
    public int interactionCounter = 0;
    public long lastInteractionResetTime = 0;
    
    public long lastTapTime = 0;
    public long lastAnyBubbleTime = 0;
    public long lastTapBubbleTime = 0;
    public long lastMusicBubbleTime = 0;
    public long lastShakeTime = 0;
    public long lastDragPhraseTime = 0;
    
    public String currentForegroundPackage = "";
    public long lastPackageChangeTime = 0;
    public String lastBubbleText = "";
    public boolean isDraggingBubble = false;

    public enum DianaMood {
        CALM, HAPPY, LONELY, SLEEPY, CURIOUS
    }

    public DianaState() {
    }

    public void saveToPrefs(SharedPreferences prefs) {
        SharedPreferences.Editor editor = prefs.edit();
        editor.putFloat("affection", affection);
        editor.putFloat("boredom", boredom);
        editor.putFloat("sleepiness", sleepiness);
        editor.putInt("interaction_counter", interactionCounter);
        editor.putBoolean("night_sleep_mode", nightSleepMode);
        editor.apply();
    }

    public void loadFromPrefs(SharedPreferences prefs) {
        affection = prefs.getFloat("affection", 0f);
        boredom = prefs.getFloat("boredom", 0f);
        sleepiness = prefs.getFloat("sleepiness", 0f);
        interactionCounter = prefs.getInt("interaction_counter", 0);
        nightSleepMode = prefs.getBoolean("night_sleep_mode", false);
    }
}
