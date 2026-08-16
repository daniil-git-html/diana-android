package com.progmat.diana;

import android.animation.*;
import android.annotation.SuppressLint;
import android.app.*;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainService extends Service {

    private static final String CHANNEL_ID = "diana_overlay_channel";
    private static final int NOTIFICATION_ID = 101;
    private static final String PREFS_NAME = "DianaPrefs";
    private static final String KEY_AFFECTION = "affection";
    private static final String KEY_BOREDOM = "boredom";
    private static final String KEY_SLEEPINESS = "sleepiness";
    private static final String KEY_INTERACTION_COUNTER = "interaction_counter";
    private static final String KEY_LAST_MORNING_GREETING = "last_morning_greeting";
    private static final String KEY_NIGHT_SLEEP_MODE = "night_sleep_mode";

    private static final int LONG_PRESS_DELAY = 300;
    private static final long MIN_TIME = 1 * 60 * 1000;
    private static final long MIN_DELAY = 1 * 60 * 1000;
    private static final long MAX_DELAY = 3 * 60 * 1000;
    private static final long MIN_TAP_INTERVAL = 6000;
    private static final long DOZE_TIMEOUT = 15 * 60 * 1000;
    private static final long DEEP_SLEEP_TIMEOUT = 30 * 60 * 1000;
    private static final float SHAKE_THRESHOLD = 18.5f;
    private static final long MUSIC_BUBBLE_COOLDOWN = 300_000;

    private WindowManager windowManager;
    private View overlayView;
    private WindowManager.LayoutParams overlayParams;
    private TextView bubbleView;
    private WindowManager.LayoutParams bubbleParams;
    private Handler handler = new Handler(Looper.getMainLooper());
    private Random random = new Random();
    private BroadcastReceiver batteryReceiver, chargerReceiver, screenReceiver,
            headsetReceiver, notificationReceiver;
    private ImageView characterImage;
    private Bitmap originalBitmap;
    private boolean isSleeping = false;
    private Bitmap blinkOpenBitmap, blinkHalfBitmap, blinkClosedBitmap, sleepBitmap;
    private boolean blinkReady = false;
    private Bitmap dianaLookRight, dianaLookLeft, dianaSmile, dianaYawn;
    private Bitmap dianaLookRightTeal, dianaLookLeftTeal, dianaSmileTeal, dianaYawnTeal;
    private Bitmap originalBitmapTeal;
    private Bitmap blinkOpenTeal, blinkHalfTeal, blinkClosedTeal;
    private String currentJacketColor = "blue";
    private Bitmap currentFaceBitmap;
    private long sessionStartTime, nextTriggerTime, lastWarnTime;
    private long lastScreenOffTime, lastTapTime, lastDragPhraseTime;
    private long lastDragUpdateTime = 0;
    private long lastAnyBubbleTime, lastTapBubbleTime;
    private long lastMajorEventTime, lastMinorEventTime;
    private long lastSighTime, lastLonelyLookTime;
    private int interactionCounter;
    private long lastInteractionResetTime;
    private int tapCount = 0;
    private long tapWindowStart = 0;
    private boolean isHeadsetConnected = false;
    private String lastBubbleText = "";
    private final LinkedList<String> recentBubbles = new LinkedList<String>();
    private static final int RECENT_BUBBLE_MAX = 20;
    private long lastIdleSpeak = 0;
    private long lastLonelySpeak = 0;
    private int tapStreakCount = 0;
    private long tapStreakStart = 0;
    private String currentForegroundPackage = "";
    private long lastPackageChangeTime = 0;
    private boolean isDraggingBubble = false;
    private Runnable blinkRunnable, unifiedCheckRunnable, blinkSequenceRunnable, appCheckRunnable;
    private boolean isDozing = false;
    private boolean nightSleepMode = false;
    private boolean animationLocked = false;
    private float affection = 0f, boredom = 0f, sleepiness = 0f;
    private float curiosity = 0f, loneliness = 0f, energy = 5f;
    private long lastTapProcessTime = 0;
    private static final long MIN_TAP_PROCESS_INTERVAL = 300;
    private int musicSessions = 0;
    private long lastShakeTime = 0, lastMusicBubbleTime = 0;
    private long lastSystemCheckTime = 0;
    private static final long SYSTEM_CHECK_INTERVAL = 10 * 60 * 1000;
    private long lastNoTapCheckTime = 0;
    private final java.util.HashMap<String, Integer> appVisitCount = new java.util.HashMap<String, Integer>();
    private long todayScreenTimeMs = 0;
    private long yesterdayScreenTimeMs = 0;
    private long lastScreenTimeCheck = 0;
    private long lastDiaryTime = 0;
    private static final String PREFS_DIARY = "diana_diary";
    private String chainContext = "";
    private long chainStartTime = 0;
    private Runnable chainRunnable;
    private String operatorName = "";
    private int recentAppSwitchCount = 0;
    private long appSwitchWindowStart = 0;
    private int recentNotifCount = 0;
    private long notifWindowStart = 0;
    private long screenOnSince = 0;
    private SensorManager sensorManager;
    private boolean isScreenOn = true;
    private Sensor accelerometer;
    private PowerManager.WakeLock wakeLock;

    private final LinkedList<Long> bubbleHistory = new LinkedList<Long>();
    private static final int MAX_BUBBLES_IN_WINDOW = 3;
    private static final long BUBBLE_WINDOW_MS = 30000;
    private String pendingPackage = "";
    private Runnable appReactionDebounce;

    private final int[] overlayLocation = new int[2];
    private final OvershootInterpolator overshootInterp = new OvershootInterpolator(2f);
    private final DecelerateInterpolator decelerateInterp = new DecelerateInterpolator();
    private final AccelerateDecelerateInterpolator accelDecelInterp = new AccelerateDecelerateInterpolator();
    private TextView cachedBubbleView;
    private WindowManager.LayoutParams cachedBubbleParams;
    private int[] particleColors;
    private boolean prefsDirty = false;
    private final Runnable savePrefsRunnable = new Runnable() {
        public void run() {
            if (prefsDirty) {
                SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
                editor.putFloat(KEY_AFFECTION, affection);
                editor.putFloat(KEY_BOREDOM, boredom);
                editor.putFloat(KEY_SLEEPINESS, sleepiness);
                editor.putInt(KEY_INTERACTION_COUNTER, interactionCounter);
                editor.putBoolean(KEY_NIGHT_SLEEP_MODE, nightSleepMode);
                editor.apply();
                prefsDirty = false;
            }
        }
    };

    private GeminiClient geminiClient;
    private MemoryManager memoryManager;
    private PhraseManager phraseManager;
    private DianaResponseManager responseManager;
    private int currentPriority = 0;
    public static final int PRIO_IDLE = 1, PRIO_LOW = 3, PRIO_MEDIUM = 5, PRIO_HIGH = 8, PRIO_CRITICAL = 10;

    // Анализ поведения от Groq
    private String lastAnalyzedMood = "calm";
    private int lastTalkChance = 30;
    private String lastAnalyzedCategory = "idle";
    private String lastAnalyzedPriority = "low";
    private String lastAnalyzedSocialLevel = "medium";
    private String lastAnalyzedInteraction = "passive";
    private String lastRecommendedMode = "observant";

    private enum DianaMood { CALM, HAPPY, LONELY, SLEEPY, CURIOUS }
    private DianaMood currentMood = DianaMood.CALM;
    private enum BubbleStyle { NORMAL, SLEEP, ACTIVE, BATTERY, CHARGER, NOTIFICATION, SHAKE, PRE_SLEEP, HAPPY }

    private boolean isBubbleAnimating = false;
    private boolean particlesActive = false;
    private ObjectAnimator characterAnimator;
    private int eventCounter = 0;
    private long lastEventTime = 0;
    private boolean highLoadMode = false;

    private final GradientDrawable[] bubbleStyleCache = new GradientDrawable[BubbleStyle.values().length];
    private boolean bubbleStyleCacheReady = false;
    private ParticleView particleView;

    private static class ParticleView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float[] px, py, vx, vy;
        private int[] colors;
        private float[] alpha;
        private int count;
        private long startTime;
        private static final long DURATION = 500;
        private Runnable onDone;
        private final Random r = new Random();
        
        ParticleView(android.content.Context ctx) { super(ctx); }
        
        void launch(int x, int y, int n, int[] clrs, Runnable done) {
            count = n; px = new float[n]; py = new float[n];
            vx = new float[n]; vy = new float[n];
            alpha = new float[n]; colors = clrs; onDone = done;
            for (int i = 0; i < n; i++) {
                px[i] = x + r.nextInt(20) - 10; py[i] = y + r.nextInt(20) - 10;
                vx[i] = (r.nextFloat() - 0.5f) * 3f; vy[i] = -2f - r.nextFloat() * 2f;
                alpha[i] = 1f;
            }
            startTime = android.os.SystemClock.uptimeMillis();
            setVisibility(VISIBLE);
            invalidate();
        }
        
        @Override protected void onDraw(Canvas canvas) {
            if (count == 0) return;
            long now = android.os.SystemClock.uptimeMillis();
            float t = Math.min(1f, (now - startTime) / (float) DURATION);
            boolean alive = false;
            for (int i = 0; i < count; i++) {
                alpha[i] = 1f - t;
                if (alpha[i] > 0) {
                    paint.setColor(colors[i % colors.length]);
                    paint.setAlpha((int)(alpha[i] * 255));
                    canvas.drawCircle(px[i] + vx[i] * t * 30, py[i] + vy[i] * t * 30, 4, paint);
                    alive = true;
                }
            }
            if (alive && t < 1f) { invalidate(); }
            else { setVisibility(GONE); if (onDone != null) onDone.run(); }
        }
    }

    private void initBubbleStyleCache() {
        // NORMAL
        GradientDrawable bg0 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#1A2A4A"), Color.parseColor("#0D1526")});
        bg0.setStroke(1, Color.parseColor("#3A6AFF")); bg0.setCornerRadius(20f);
        bubbleStyleCache[BubbleStyle.NORMAL.ordinal()] = bg0;
        GradientDrawable bg1 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#1E3560"), Color.parseColor("#0F1E40")});
        bg1.setStroke(2, Color.parseColor("#5A8AFF")); bg1.setCornerRadius(20f);
        bubbleStyleCache[BubbleStyle.ACTIVE.ordinal()] = bg1;
        // SLEEP
        GradientDrawable bg2 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#1A1F3A"), Color.parseColor("#0E1020")});
        bg2.setStroke(1, Color.parseColor("#2F4F9A")); bg2.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.SLEEP.ordinal()] = bg2;
        // BATTERY
        GradientDrawable bg3 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#7A1A1A"), Color.parseColor("#4A0A0A")});
        bg3.setStroke(2, Color.parseColor("#FF4444")); bg3.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.BATTERY.ordinal()] = bg3;
        // CHARGER
        GradientDrawable bg4 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#1A4A1A"), Color.parseColor("#0A2A0A")});
        bg4.setStroke(2, Color.parseColor("#44FF44")); bg4.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.CHARGER.ordinal()] = bg4;
        // NOTIFICATION
        GradientDrawable bg5 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#3A1A5A"), Color.parseColor("#1A0A3A")});
        bg5.setStroke(2, Color.parseColor("#AA44FF")); bg5.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.NOTIFICATION.ordinal()] = bg5;
        // SHAKE
        GradientDrawable bg6 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#5A3A1A"), Color.parseColor("#3A2A0A")});
        bg6.setStroke(2, Color.parseColor("#FF8844")); bg6.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.SHAKE.ordinal()] = bg6;
        // PRE_SLEEP
        GradientDrawable bg7 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#0A0F1A"), Color.parseColor("#050810")});
        bg7.setStroke(1, Color.parseColor("#1A2A4A")); bg7.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.PRE_SLEEP.ordinal()] = bg7;
        // HAPPY
        GradientDrawable bg8 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#5A1A3A"), Color.parseColor("#3A0A2A")});
        bg8.setStroke(2, Color.parseColor("#FF44AA")); bg8.setCornerRadius(18f);
        bubbleStyleCache[BubbleStyle.HAPPY.ordinal()] = bg8;
        bubbleStyleCacheReady = true;
    }

    private void updateLoadStatus() {
        long now = System.currentTimeMillis();
        if (now - lastEventTime < 1000) {
            eventCounter++;
            if (eventCounter > 3) highLoadMode = true;
        } else {
            eventCounter = 0;
            highLoadMode = false;
        }
        lastEventTime = now;
    }

    private void startContinuousAnimation() {
        if (characterImage == null) return;
        if (characterAnimator != null) characterAnimator.cancel();

        float speedMult = 1.0f;
        float scaleAmp = 1.015f;

        switch (currentMood) {
            case HAPPY:
                speedMult = 0.75f;
                scaleAmp = 1.025f;
                break;
            case LONELY:
                speedMult = 1.4f;
                scaleAmp = 1.008f;
                break;
            case SLEEPY:
                speedMult = 1.8f;
                scaleAmp = 1.005f;
                break;
            case CURIOUS:
                speedMult = 0.85f;
                scaleAmp = 1.02f;
                break;
            default:
                speedMult = 1.0f;
                scaleAmp = 1.015f;
                break;
        }

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 22 || hour < 6) speedMult *= 1.3f;
        else if (hour >= 8 && hour < 20) speedMult *= 0.9f;

        PropertyValuesHolder pvhScaleX = PropertyValuesHolder.ofFloat("scaleX", 1.0f, scaleAmp);
        PropertyValuesHolder pvhScaleY = PropertyValuesHolder.ofFloat("scaleY", 1.0f, scaleAmp);
        PropertyValuesHolder pvhTransY = PropertyValuesHolder.ofFloat("translationY", -3.5f, 3.5f);

        characterAnimator = ObjectAnimator.ofPropertyValuesHolder(characterImage, pvhScaleX, pvhScaleY, pvhTransY);
        characterAnimator.setDuration((long)(3800 * speedMult));
        characterAnimator.setRepeatCount(ValueAnimator.INFINITE);
        characterAnimator.setRepeatMode(ValueAnimator.REVERSE);
        characterAnimator.setInterpolator(accelDecelInterp);
        characterAnimator.start();
    }

    private void applyBubbleStyle(TextView bubble, BubbleStyle style) {
        if (bubble == null || !bubbleStyleCacheReady) return;
        bubble.setBackground(bubbleStyleCache[style.ordinal()]);
        int textColor;
        switch (style) {
            case ACTIVE: textColor = Color.parseColor("#E6F0FF"); bubble.setShadowLayer(8f, 0f, 0f, Color.parseColor("#4A7CFF")); break;
            case SLEEP: textColor = Color.parseColor("#9FB7FF"); break;
            case BATTERY: textColor = Color.parseColor("#FFB0B0"); bubble.setShadowLayer(6f, 0f, 0f, Color.parseColor("#CC0000")); break;
            case CHARGER: textColor = Color.parseColor("#B0FFB0"); bubble.setShadowLayer(6f, 0f, 0f, Color.parseColor("#00CC00")); break;
            case NOTIFICATION: textColor = Color.parseColor("#DDB0FF"); bubble.setShadowLayer(6f, 0f, 0f, Color.parseColor("#8800CC")); break;
            case SHAKE: textColor = Color.parseColor("#FFD0B0"); bubble.setShadowLayer(6f, 0f, 0f, Color.parseColor("#CC6600")); break;
            case PRE_SLEEP: textColor = Color.parseColor("#6070AA"); break;
            case HAPPY: textColor = Color.parseColor("#FFB0DD"); bubble.setShadowLayer(8f, 0f, 0f, Color.parseColor("#FF0088")); break;
            default: textColor = Color.parseColor("#D6E4FF"); break;
        }
        bubble.setTextColor(textColor);
    }

    private void setFace(Bitmap bmp) {
        if (characterImage == null) return;
        if (isSleeping) {
            if (sleepBitmap != null && currentFaceBitmap != sleepBitmap) {
                characterImage.setImageBitmap(sleepBitmap);
                currentFaceBitmap = sleepBitmap;
                characterImage.setTranslationX(0f); characterImage.setTranslationY(0f);
                characterImage.setScaleX(1f); characterImage.setScaleY(1f);
            }
            return;
        }
        if (bmp == null) return;
        currentFaceBitmap = bmp;
        characterImage.setImageBitmap(bmp);
    }

    private int lastBatteryPercent = -1;
    private long lastAppWarningTime = 0;
    private static final long DAILY_GEN_INTERVAL = 20 * 60 * 60 * 1000L;
    private long lastDailyGenTime = 0;

    private void parseAnalysis(String params) {
        if (params == null) return;
        for (String line : params.split("\n")) {
            line = line.trim();
            if (line.startsWith("mood=")) {
                lastAnalyzedMood = line.substring(5).trim();
            } else if (line.startsWith("talkChance=")) {
                try {
                    lastTalkChance = Integer.parseInt(line.substring(11).trim());
                } catch (Exception ignored) {}
            } else if (line.startsWith("category=")) {
                lastAnalyzedCategory = line.substring(9).trim();
            } else if (line.startsWith("priority=")) {
                lastAnalyzedPriority = line.substring(9).trim();
            } else if (line.startsWith("social_level=")) {
                lastAnalyzedSocialLevel = line.substring(13).trim();
            } else if (line.startsWith("interaction=")) {
                lastAnalyzedInteraction = line.substring(12).trim();
            } else if (line.startsWith("recommended_mode=")) {
                lastRecommendedMode = line.substring(17).trim();
            }
        }
    }

    private void scheduleAnalysis() {
        Calendar target = Calendar.getInstance();
        target.set(Calendar.MINUTE, 0);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.get(Calendar.HOUR_OF_DAY) < 12) {
            target.set(Calendar.HOUR_OF_DAY, 12);
        } else {
            target.add(Calendar.DAY_OF_YEAR, 1);
            target.set(Calendar.HOUR_OF_DAY, 0);
        }

        long initialDelay = target.getTimeInMillis() - System.currentTimeMillis();
        if (initialDelay < 0) initialDelay = 0; // На всякий случай

        handler.postDelayed(new Runnable() {
            public void run() {
                if (geminiClient != null && isScreenOn && !isSleeping) {
                    String ctx = memoryManager.getContextForGroq();
                    geminiClient.analyzeContext(ctx, new GeminiClient.AnalysisCallback() {
                        @Override
                        public void onResponse(String params) {
                            parseAnalysis(params);
                        }
                        @Override
                        public void onError(String error) {
                            // Оставляем предыдущие значения
                        }
                    });
                }
                // Следующий запуск строго через 12 часов
                handler.postDelayed(this, 3 * 60 * 60 * 1000L);
            }
        }, initialDelay);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        initSocialApps();
        
        // Проверка разрешения Usage Stats
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), getPackageName());
        if (mode != AppOpsManager.MODE_ALLOWED) {
            Toast.makeText(this, "Нет доступа к статистике приложений. Диана не сможет комментировать ваши действия.", Toast.LENGTH_LONG).show();
        }

        memoryManager = MemoryManager.getInstance(this);
        phraseManager = PhraseManager.getInstance(this);
        geminiClient = GeminiClient.getInstance(this);
        responseManager = new DianaResponseManager(phraseManager);
        memoryManager.onServiceStart();
        phraseManager.loadPhrases();
        loadPrefs();
        operatorName = getSharedPreferences("DianaPrefs", MODE_PRIVATE).getString("operator_name", "");
        lastTapTime = System.currentTimeMillis();
        sessionStartTime = System.currentTimeMillis();
        lastInteractionResetTime = System.currentTimeMillis();
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) isHeadsetConnected = am.isWiredHeadsetOn() || am.isBluetoothA2dpOn();
        createNotificationChannel();
        startBatteryMonitor();
        startChargerMonitor();
        startScreenMonitor();
        startHeadsetMonitor();
        startNotificationMonitor();
        startUIUpdateReceiver();
        startMotionDetection();
        startUnifiedChecks();
        startAppCheck();
        initCareTimers();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Diana:ServiceWakeLock");
        scheduleAnalysis();
    }

    private void startAppCheck() {
        if (appCheckRunnable != null) handler.removeCallbacks(appCheckRunnable);
        appCheckRunnable = new Runnable() {
            public void run() {
                if (isScreenOn) checkActiveApp();
                handler.postDelayed(this, 60000);
            }
        };
        handler.postDelayed(appCheckRunnable, 5000);
    }

    private void loadPrefs() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        affection = prefs.getFloat(KEY_AFFECTION, 0f);
        boredom = prefs.getFloat(KEY_BOREDOM, 0f);
        sleepiness = prefs.getFloat(KEY_SLEEPINESS, 0f);
        interactionCounter = prefs.getInt(KEY_INTERACTION_COUNTER, 0);
        nightSleepMode = prefs.getBoolean(KEY_NIGHT_SLEEP_MODE, false);
    }

    private void savePrefs() {
        prefsDirty = true;
        handler.removeCallbacks(savePrefsRunnable);
        handler.postDelayed(savePrefsRunnable, 2000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (overlayView != null && overlayView.getWindowToken() == null) {
            overlayView = null;
        }
        if (overlayView == null) setupOverlay();
        if (intent != null && "FORCE_SLEEP".equals(intent.getAction())) {
            forceSleep();
        }
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "DIANA", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(channel);
        }
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent, Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder.setContentTitle("DIANA").setContentText("Я рядом...").setSmallIcon(android.R.drawable.ic_dialog_info).setContentIntent(pi).setOngoing(true).build();
        startForeground(NOTIFICATION_ID, notification);
    }

    // --- Monitor Implementations ---
    private int lastBatteryWarning = -1;

    private void startBatteryMonitor() {
        batteryReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (intent == null || isSleeping) return;
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level < 0 || scale <= 0) return;
                int percent = (int) ((level / (float) scale) * 100);
                if (percent == lastBatteryPercent) return;
                lastBatteryPercent = percent;
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
                if (isCharging) { lastBatteryWarning = -1; return; }
                
                int threshold = -1;
                if (percent <= 5) threshold = 5;
                else if (percent <= 10) threshold = 10;
                else if (percent <= 20) threshold = 20;
                
                if (threshold != -1 && lastBatteryWarning != threshold) {
                    lastBatteryWarning = threshold;
                    speak(EventType.LOW_BATTERY, PRIO_CRITICAL);
                } else if (threshold == -1) { lastBatteryWarning = -1; }
            }
        };
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    private void startChargerMonitor() {
        chargerReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (isSleeping) return;
                String action = intent.getAction();
                if (Intent.ACTION_POWER_CONNECTED.equals(action)) speak(EventType.CHARGER, PRIO_HIGH);
                else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) speak(EventType.CHARGER_REMOVED, PRIO_LOW);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(chargerReceiver, filter);
    }

    private void startScreenMonitor() {
        screenReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    isScreenOn = false;
                    lastScreenOffTime = System.currentTimeMillis();
                    if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
                    goToSleep();
                } else if (Intent.ACTION_USER_PRESENT.equals(action) || Intent.ACTION_SCREEN_ON.equals(action)) {
                    isScreenOn = true;
                    screenOnSince = System.currentTimeMillis();
                    long sleepDuration = System.currentTimeMillis() - lastScreenOffTime;
                    if (sleepDuration > 6 * 3600 * 1000) speak(EventType.WAKE_UP, PRIO_HIGH);
                    else if (sleepDuration < 3600 * 1000) speak(EventType.WAKE_UP, PRIO_LOW);
                    wakeUp();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, filter);
    }

    private void startHeadsetMonitor() {
        headsetReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (intent == null || isSleeping) return;
                String action = intent.getAction();
                if (Intent.ACTION_HEADSET_PLUG.equals(action)) {
                    isHeadsetConnected = intent.getIntExtra("state", -1) == 1;
                    speak(EventType.HEADPHONES, PRIO_LOW);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_HEADSET_PLUG);
        registerReceiver(headsetReceiver, filter);
    }

    private void startNotificationMonitor() {
        notificationReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if ("DIANA_UI_UPDATE".equals(intent.getAction())) {
                    if (intent.hasExtra("char_size") && characterImage != null && overlayView != null) {
                        int newSize = intent.getIntExtra("char_size", 350);
                        android.view.ViewGroup.LayoutParams lp = characterImage.getLayoutParams();
                        if (lp != null) {
                            lp.width = newSize;
                            lp.height = (int)(newSize * ((float)originalBitmap.getHeight() / originalBitmap.getWidth()));
                            characterImage.setLayoutParams(lp);
                        }
                    }
                }
                if (isSleeping) return;
                reactToNotification(intent.getStringExtra("package"));
            }
        };
        IntentFilter filter = new IntentFilter("DIANA_NOTIFICATION");
        filter.addAction("DIANA_UI_UPDATE");
        registerReceiver(notificationReceiver, filter);
    }

    private void startUIUpdateReceiver() {
        BroadcastReceiver uiReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (intent.hasExtra("char_color")) {
                    final String color = intent.getStringExtra("char_color");
                    handler.post(new Runnable() {
                        public void run() { applyJacketColor(color); }
                    });
                }
                if (intent.hasExtra("char_size") && characterImage != null) {
                    final int size = intent.getIntExtra("char_size", 350);
                    handler.post(new Runnable() {
                        public void run() {
                            android.view.ViewGroup.LayoutParams lp = characterImage.getLayoutParams();
                            if (lp != null && originalBitmap != null) {
                                lp.width = size;
                                lp.height = (int)(size * ((float)originalBitmap.getHeight() / originalBitmap.getWidth()));
                                characterImage.setLayoutParams(lp);
                            }
                        }
                    });
                }
            }
        };
        registerReceiver(uiReceiver, new IntentFilter("DIANA_UI_UPDATE"));
    }

    private java.util.HashSet<String> socialApps;

    private void initSocialApps() {
        socialApps = new java.util.HashSet<String>();
        socialApps.add("telegram");
        socialApps.add("whatsapp");
        socialApps.add("discord");
        socialApps.add("facebook");
        socialApps.add("twitter");
    }

    private void reactToNotification(String pkg) {
        if (pkg == null || isSleeping || animationLocked) return;
        boolean isSocial = pkg.contains("telegram") || pkg.contains("whatsapp") 
            || pkg.contains("discord") || pkg.contains("vk") || pkg.contains("instagram")
            || pkg.contains("facebook") || pkg.contains("viber") || pkg.contains("signal");
        if (isSocial) {
            memoryManager.incrementNotificationCount(pkg);
            memoryManager.logEvent("notification", pkg);
            lookRight();
            speak(EventType.NOTIFICATION, PRIO_MEDIUM);
            long now = System.currentTimeMillis();
            if (now - notifWindowStart > 5 * 60 * 1000) {
                recentNotifCount = 1;
                notifWindowStart = now;
            } else {
                recentNotifCount++;
                if (recentNotifCount >= 5) {
                    recentNotifCount = 0;
                    speak(EventType.MANY_NOTIFICATIONS, PRIO_LOW);
                }
            }
        }
    }

    private void lookRight() {
        if (isSleeping || animationLocked || dianaLookRight == null || characterImage == null) return;
        setFace(dianaLookRight);
        handler.postDelayed(new Runnable() { public void run() {
            if (!isSleeping && !animationLocked) setFace(originalBitmap);
        }}, 1800);
    }

    private void lookLeft() {
        if (isSleeping || animationLocked || dianaLookLeft == null || characterImage == null) return;
        setFace(dianaLookLeft);
        handler.postDelayed(new Runnable() { public void run() {
            if (!isSleeping && !animationLocked) setFace(originalBitmap);
        }}, 1800);
    }

    private void startMotionDetection() {
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (accelerometer != null) sensorManager.registerListener(sensorListener, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
    }

    private final SensorEventListener sensorListener = new SensorEventListener() {
        public void onSensorChanged(SensorEvent event) {
            if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER || animationLocked || isSleeping) return;
            float x = event.values[0], y = event.values[1], z = event.values[2];
            double force = Math.sqrt(x*x + y*y + z*z);
            if (force > SHAKE_THRESHOLD) {
                long now = System.currentTimeMillis();
                if (now - lastShakeTime > 4000) {
                    lastShakeTime = now; jumpAnimation(); speak(EventType.SHAKE, PRIO_MEDIUM);
                }
            }
        }
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    private void checkGreeting() {
        if (isSleeping) return;
        long now = System.currentTimeMillis();
        long screenOffDiff = now - lastScreenOffTime;
        long tapDiff = now - lastTapTime;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);

        // Утреннее приветствие — только если долго не было
        if (screenOffDiff > 6 * 3600 * 1000 && hour >= 6 && hour < 12) {
            speak(EventType.MORNING, PRIO_HIGH);
            return;
        }
        // Возвращение после долгого отсутствия — минимум 2 часа
        if (tapDiff > 2 * 3600 * 1000 && screenOffDiff > 2 * 3600 * 1000) {
            speak(EventType.LONG_ABSENCE, PRIO_MEDIUM);
            return;
        }
        // Обычное возвращение — только если больше 30 минут
        if (screenOffDiff > 30 * 60 * 1000 && tapDiff > 30 * 60 * 1000) {
            speak(EventType.RETURN, PRIO_LOW);
        }
    }

    private void checkMorningGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 6 && hour < 11) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            String lastDate = prefs.getString(KEY_LAST_MORNING_GREETING, "");
            String currentDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
            if (!currentDate.equals(lastDate)) {
                speak(EventType.MORNING, PRIO_HIGH);
                prefs.edit().putString(KEY_LAST_MORNING_GREETING, currentDate).apply();
            }
        }
        if (hour >= 5 && hour < 7) memoryManager.resetDailyCounters();
    }

    public void forceSleep() {
        android.util.Log.d("DianaSleep", "Принудительный сон вызван");
        if (!isSleeping) {
            goToSleep();
        }
    }

    private void goToSleep() {
        android.util.Log.d("DianaSleep", "goToSleep() начат, isSleeping=" + isSleeping);
        if (characterImage == null) {
            android.util.Log.e("DianaSleep", "Ошибка: characterImage == null");
            return;
        }

        isSleeping = true; 
        isDozing = false; 
        animationLocked = true;
        memoryManager.logEvent("sleep", String.valueOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
        
        // Останавливаем все анимации
        characterImage.animate().cancel();
        if (characterAnimator != null) {
            characterAnimator.cancel();
        }
        
        characterImage.setTranslationX(0f); 
        characterImage.setTranslationY(0f);
        characterImage.setScaleX(1f); 
        characterImage.setScaleY(1f);
        
        // Очищаем конкретные колбэки
        if (unifiedCheckRunnable != null) handler.removeCallbacks(unifiedCheckRunnable);
        if (appCheckRunnable != null) handler.removeCallbacks(appCheckRunnable);
        if (blinkRunnable != null) handler.removeCallbacks(blinkRunnable);
        if (blinkSequenceRunnable != null) handler.removeCallbacks(blinkSequenceRunnable);
        
        speak(EventType.IDLE, PRIO_HIGH);
        if (dianaYawn != null) setFace(dianaYawn);
        
        handler.postDelayed(new Runnable() { 
            public void run() { 
                if (characterImage != null && isSleeping) { 
                    setFace(sleepBitmap != null ? sleepBitmap : originalBitmap); 
                    if (sleepBitmap == null) applyGrayscaleFilter(true); 
                } 
            } 
        }, 1000);
        
        android.util.Log.d("DianaSleep", "goToSleep() завершён");
    }

    private void wakeUp() {
        android.util.Log.d("DianaSleep", "wakeUp() начат, isSleeping=" + isSleeping);
        if (!isSleeping && !isDozing) return;
        isSleeping = false; isDozing = false; animationLocked = false;
        characterImage.clearColorFilter(); setFace(originalBitmap);
        startContinuousAnimation(); if (blinkReady) startBlinking();
        operatorName = getSharedPreferences("DianaPrefs", MODE_PRIVATE).getString("operator_name", "");
        startUnifiedChecks();
        startAppCheck();
        memoryManager.recordReturn();
        memoryManager.logEvent("wake", "");
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 22 || hour < 4) memoryManager.recordSleepHour(hour);
        android.util.Log.d("DianaSleep", "wakeUp() завершён");
    }

    private void applyGrayscaleFilter(boolean grayscale) {
        if (characterImage == null) return;
        if (grayscale) { ColorMatrix matrix = new ColorMatrix(); matrix.setSaturation(0); characterImage.setColorFilter(new ColorMatrixColorFilter(matrix)); }
        else characterImage.clearColorFilter();
    }

    private boolean canSpeakNow(String category) {
        long now = System.currentTimeMillis();

        // Всегда пропускаем засыпание и пробуждение
        if (category.equals("pre_sleep") || category.equals("wakeup")) return true;
        if (isSleeping) return false;

        // Очистка окна 30 сек
        while (!bubbleHistory.isEmpty() && now - bubbleHistory.peekFirst() > BUBBLE_WINDOW_MS) {
            bubbleHistory.removeFirst();
        }

        // Лимит: не более 3 фраз за 30 сек
        if (bubbleHistory.size() >= MAX_BUBBLES_IN_WINDOW) return false;

        // Тап и щекотка — свой кулдаун 5 сек
        if (category.equals("tap") || category.equals("tickle")) {
            if (now - lastTapBubbleTime < 5000) return false;
            if (now - lastAnyBubbleTime < 1500) return false;
            return true;
        }

        // Критические — минимальная пауза 2 сек
        boolean isCritical = category.equals("battery") || category.equals("charger")
                || category.equals("notification") || category.equals("shake");
        if (isCritical) {
            return now - lastAnyBubbleTime > 2000;
        }

        // Обычные события — пауза 10-15 сек
        long minInterval = 10000 + random.nextInt(5000);
        if (now - lastAnyBubbleTime < minInterval) return false;

        return true;
    }

    private void speak(final EventType event, int priority) {
        if (isSleeping && event != EventType.MORNING && event != EventType.NIGHT) return;
        if (priority < currentPriority && bubbleView != null) return;
        currentPriority = priority;

        // 1. Проверка talkChance с учетом recommended_mode
        int effectiveChance = lastTalkChance;
        if ("quiet".equals(lastRecommendedMode)) effectiveChance = Math.min(effectiveChance, 15);
        else if ("talkative".equals(lastRecommendedMode)) effectiveChance = Math.max(effectiveChance, 60);
        else if ("caring".equals(lastRecommendedMode)) effectiveChance = Math.max(effectiveChance, 50);
        if (priority <= PRIO_IDLE && new Random().nextInt(100) > effectiveChance) {
            return;
        }

        // --- Memory / Habit system integration ---
        if (event == EventType.MEMORY) {
            List<String> mems = memoryManager.checkMemories();
            if (!mems.isEmpty()) {
                showEventBubble(mems.get(new Random().nextInt(mems.size())), "idle");
                return;
            }
        }
        if (event == EventType.HABIT_OBSERVATION) {
            String habit = memoryManager.getDominantHabit();
            if (habit != null) {
                showEventBubble(responseManager.getHabitPhrase(habit), "idle");
                return;
            }
        }
        if (event == EventType.RARE_THOUGHT) {
            String phrase = responseManager.getRarePhrase();
            if (phrase != null) {
                showEventBubble(phrase, "idle");
                return;
            }
        }

        final DianaResponseManager.DianaState state = new DianaResponseManager.DianaState();
        state.affection = this.affection;
        state.hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        state.mood = currentMood.name().toLowerCase();
        state.boredom = boredom;
        state.sleepiness = sleepiness;
        state.loneliness = loneliness;

        // 2. Использование Groq-категории и учет Interaction
        final String finalCategory = getCategoryByEvent(event);

        // Получение фразы (через основной метод responseManager)
        final String phrase = responseManager.getResponse(event, state, recentBubbles);

        boolean useLiveAPI = (event == EventType.MORNING && !isSleeping) || (event == EventType.LOW_BATTERY && priority == PRIO_CRITICAL);
        if (useLiveAPI && geminiClient != null && geminiClient.isAvailable()) {
            geminiClient.generateSinglePhrase("Событие: " + event, new GeminiClient.SinglePhraseCallback() {
                @Override public void onResponse(String text) { showEventBubble(text, finalCategory); }
                @Override public void onError(String error) { fallbackSpeak(event, state, finalCategory); }
            });
        } else {
            showEventBubble(phrase, finalCategory);
        }
    }

    private void showEventBubble(String text, String category) {
        if (overlayParams == null || windowManager == null) return;
        if (text == null || text.trim().isEmpty()) return;
        if (!canSpeakNow(category)) return;
        long now = System.currentTimeMillis();
        lastAnyBubbleTime = now;
        if (category.equals("tap") || category.equals("tickle")) lastTapBubbleTime = now;
        bubbleHistory.addLast(now);
        if (recentBubbles.contains(text)) return;
        recentBubbles.addFirst(text);
        if (recentBubbles.size() > RECENT_BUBBLE_MAX) recentBubbles.removeLast();
        lastBubbleText = text;
        hideBubble();
        bubbleView = new TextView(this);
        bubbleView.setText(text);
        int bubbleSize = getSharedPreferences("DianaPrefs", MODE_PRIVATE).getInt("bubble_size", 13);
        bubbleView.setTextSize(bubbleSize);
        bubbleView.setTypeface(Typeface.MONOSPACE);
        bubbleView.setPadding(20, 10, 20, 10);
        
        BubbleStyle style = BubbleStyle.NORMAL;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (category.equals("tap") || category.equals("tickle"))
            style = BubbleStyle.ACTIVE;
        else if (category.equals("battery"))
            style = BubbleStyle.BATTERY;
        else if (category.equals("charger"))
            style = BubbleStyle.CHARGER;
        else if (category.equals("notification"))
            style = BubbleStyle.NOTIFICATION;
        else if (category.equals("shake") || category.equals("drag"))
            style = BubbleStyle.SHAKE;
        else if (category.equals("pre_sleep"))
            style = BubbleStyle.PRE_SLEEP;
        else if (category.equals("lonely") || category.equals("trust") || affection > 10f)
            style = BubbleStyle.HAPPY;
        else if (isSleeping || isDozing || hour >= 23 || hour < 6)
            style = BubbleStyle.SLEEP;
        else if (category.equals("greeting") || category.equals("app_reaction") || category.equals("music") || category.equals("headphones"))
            style = BubbleStyle.ACTIVE;
            
        applyBubbleStyle(bubbleView, style);
        bubbleParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
                        WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = overlayParams.x;
        bubbleParams.y = overlayParams.y - 50;
        try { windowManager.addView(bubbleView, bubbleParams); } catch (Exception e) { return; }
        AlphaAnimation fadeIn = new AlphaAnimation(0f, 1f);
        fadeIn.setDuration(300);
        bubbleView.startAnimation(fadeIn);
        long duration = category.equals("drag") || category.equals("tickle") ? 2000 : 3000;
        handler.postDelayed(new Runnable() { public void run() { hideBubble(); } }, duration);
    }

    private void hideBubble() {
        if (bubbleView != null) {
            try { windowManager.removeView(bubbleView); } catch (Exception e) {}
            bubbleView = null;
        }
    }

    private void fallbackSpeak(EventType event, DianaResponseManager.DianaState state, String category) {
        String phrase = responseManager.fillTemplate(responseManager.getResponse(event, state, recentBubbles), null, getFriendlyAppName(currentForegroundPackage), (lastBatteryPercent >= 0 ? lastBatteryPercent + "%" : "??"));
        showEventBubble(phrase, category);
    }

    private String getCategoryByEvent(EventType event) {
        switch (event) {
            case LOW_BATTERY: return "battery";
            case CHARGER: return "charger";
            case CHARGER_REMOVED: return "charger";
            case MORNING: return "greeting";
            case WAKE_UP: return "greeting";
            case GREETING: return "greeting";
            case NIGHT: return "pre_sleep";
            case NOTIFICATION: return "notification";
            case SHAKE: return "shake";
            case DRAG: return "drag";
            case TAP: return "tap";
            case TICKLE: return "tickle";
            case LONELY: return "lonely";
            case BOREDOM: return "boredom";
            case IDLE: return "idle";
            case MUSIC: return "music";
            case HEADPHONES: return "headphones";
            case HEADPHONES_CONNECTED: return "headphones";
            case HEADPHONES_DISCONNECTED: return "headphones";
            case APP_REACTION: return "app_reaction";
            case APP_LONG: return "app_reaction";
            case DAY_BREAK: return "greeting";
            case EVENING: return "greeting";
            case MEMORY: return "idle";
            case HABIT_OBSERVATION: return "idle";
            case RARE_THOUGHT: return "idle";
            case MONDAY: return "idle";
            case FRIDAY: return "idle";
            case WEEKEND: return "idle";
            case MIDNIGHT: return "pre_sleep";
            case HIGH_TEMP: return "battery";
            case LOW_RAM: return "battery";
            case LOW_STORAGE: return "battery";
            case CAMERA: return "app_reaction";
            case FLASHLIGHT: return "app_reaction";
            case DOUBLE_TAP: return "tap";
            case NO_TAP_LONG: return "lonely";
            case FREQUENT_APP_SWITCH: return "app_reaction";
            case SCREEN_ON_LONG: return "app_long";
            case NIGHT_BROWSER: return "app_reaction";
            case MANY_NOTIFICATIONS: return "notification";
            case MOBILE_DATA: return "idle";
            case DEEP_NIGHT: return "pre_sleep";
            case OBSERVATION: return "observation";
            case CURIOSITY: return "curiosity";
            case SELF_REFLECTION: return "idle";
            case TRUST: return "greeting";
            default: return "normal";
        }
    }

    private void startUnifiedChecks() {
        if (unifiedCheckRunnable != null) handler.removeCallbacks(unifiedCheckRunnable);
        unifiedCheckRunnable = new Runnable() {
            public void run() {
                if (isScreenOn && !isSleeping) {
                    checkSystemState();
                    checkChainReactions();
                    checkScreenTimeStats();
                    generateDailyDiary();
                    updateBoredom(0.1f);
                    updateSleepiness(0.05f);
                    recalculateMood();
                    // Случайное зевание при высокой сонности или ночью
                    int hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                    if (!isSleeping && !animationLocked && dianaYawn != null) {
                        boolean shouldYawn = (sleepiness > 8f && random.nextFloat() < 0.2f)
                            || ((hourNow >= 23 || hourNow < 6) && random.nextFloat() < 0.15f)
                            || (currentMood == DianaMood.SLEEPY && random.nextFloat() < 0.25f);
                        if (shouldYawn) {
                            handler.postDelayed(new Runnable() {
                                public void run() {
                                    if (!isSleeping && !animationLocked) yawnAnimation();
                                }
                            }, random.nextInt(5000));
                        }
                    }
                    // Глаза — реагируют на настроение
                    if (!isSleeping && !animationLocked && random.nextFloat() < 0.3f) {
                        if (currentMood == DianaMood.LONELY) {
                            if (random.nextBoolean()) lookLeft(); else lookRight();
                        } else if (currentMood == DianaMood.CURIOUS) {
                            lookRight();
                        }
                    }

                    long now = System.currentTimeMillis();
                    long idleSec = (now - lastTapTime) / 1000;
                    int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                    float roll = random.nextFloat();

                    // Одиночество — зависит от времени без тапа
                    if (idleSec > 45 * 60 && now - lastLonelySpeak > 20 * 60 * 1000) {
                        lastLonelySpeak = now;
                        speak(EventType.LONELY, PRIO_MEDIUM);
                    } else if (idleSec > 15 * 60 && now - lastLonelySpeak > 10 * 60 * 1000 && roll < 0.4f) {
                        lastLonelySpeak = now;
                        speak(EventType.BOREDOM, PRIO_LOW);
                    }

                    // Случайные мысли — реже и непредсказуемо
                    if (idleSec > 3 * 60 && now - lastIdleSpeak > 8 * 60 * 1000) {
                        float idleRoll = random.nextFloat();
                        if (idleRoll < 0.10f) {
                            lastIdleSpeak = now;
                            speak(EventType.RARE_THOUGHT, PRIO_IDLE);
                        } else if (idleRoll < 0.20f) {
                            lastIdleSpeak = now;
                            speak(EventType.HABIT_OBSERVATION, PRIO_IDLE);
                        } else if (idleRoll < 0.30f) {
                            lastIdleSpeak = now;
                            speak(EventType.IDLE, PRIO_IDLE);
                        } else if (idleRoll < 0.40f) {
                            lastIdleSpeak = now;
                            speak(EventType.MEMORY, PRIO_IDLE);
                        } else if (idleRoll < 0.50f) {
                            lastIdleSpeak = now;
                            speak(EventType.OBSERVATION, PRIO_IDLE);
                        } else if (idleRoll < 0.58f) {
                            lastIdleSpeak = now;
                            speak(EventType.CURIOSITY, PRIO_IDLE);
                        } else if (idleRoll < 0.65f) {
                            lastIdleSpeak = now;
                            speak(EventType.SELF_REFLECTION, PRIO_IDLE);
                        } else if (idleRoll < 0.70f && affection > 5f) {
                            lastIdleSpeak = now;
                            speak(EventType.TRUST, PRIO_IDLE);
                        }
                    }

                    // Ночные фразы
                    if (hour >= 1 && hour < 6 && roll < 0.25f) {
                        speak(EventType.DEEP_NIGHT, PRIO_LOW);
                    } else if ((hour == 23 || hour == 0) && roll < 0.25f) {
                        speak(EventType.NIGHT, PRIO_LOW);
                    }

                    // Вечер
                    if (hour >= 20 && hour < 23 && roll < 0.15f && now - lastIdleSpeak > 15 * 60 * 1000) {
                        lastIdleSpeak = now;
                        speak(EventType.EVENING, PRIO_LOW);
                    }

                    // День
                    if (hour >= 10 && hour < 18 && roll < 0.08f && now - lastIdleSpeak > 20 * 60 * 1000) {
                        lastIdleSpeak = now;
                        speak(EventType.DAY_BREAK, PRIO_IDLE);
                    }

                    checkGreeting();
                    if (!isSleeping) checkNetworkType();
                    checkNightGoodbye();
                    checkMusic();
                    checkDoze();
                }
                handler.postDelayed(this, isScreenOn ? 25000 : 300000);
            }
        };
        handler.postDelayed(unifiedCheckRunnable, 15000);
    }

    private void checkDoze() {
        if (isSleeping) return;
        if (System.currentTimeMillis() - lastTapTime > DOZE_TIMEOUT) {
            goToSleep();
        }
    }

    private void checkNightGoodbye() {
        if (!isSleeping && !isDozing && nightSleepMode) return;
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if ((hour == 0 && cal.get(Calendar.MINUTE) >= 30) || (hour > 0 && hour < 6)) {
            android.util.Log.d("DianaSleep", "Ночной таймер, вызываю goToSleep()");
            if (!isSleeping) { nightSleepMode = true; savePrefs(); goToSleep(); }
            memoryManager.recordSleepHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        }
    }

    private void checkActiveApp() {
        if (isSleeping || !isScreenOn) return;
        final String pkg = getForegroundPackage();
        if (pkg == null || pkg.isEmpty() || pkg.equals(getPackageName())) return;

        long now = System.currentTimeMillis();
        if (!pkg.equals(currentForegroundPackage)) {
            // Дебаунс: ждем 2 сек, прежде чем реагировать на новое приложение
            pendingPackage = pkg;
            handler.removeCallbacks(appReactionDebounce);
            appReactionDebounce = new Runnable() {
                @Override public void run() {
                    if (pendingPackage.equals(getForegroundPackage())) {
                        currentForegroundPackage = pendingPackage;
                        long nowSwitch = System.currentTimeMillis();
                        if (nowSwitch - appSwitchWindowStart > 3 * 60 * 1000) {
                            recentAppSwitchCount = 1;
                            appSwitchWindowStart = nowSwitch;
                        } else {
                            recentAppSwitchCount++;
                            if (recentAppSwitchCount >= 5) {
                                recentAppSwitchCount = 0;
                                speak(EventType.FREQUENT_APP_SWITCH, PRIO_LOW);
                            }
                        }
                        if (currentForegroundPackage.contains("camera")) {
                            speak(EventType.CAMERA, PRIO_LOW);
                        }
                        int hourBrowser = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                        if ((currentForegroundPackage.contains("chrome") || currentForegroundPackage.contains("browser") || currentForegroundPackage.contains("firefox")) && (hourBrowser >= 23 || hourBrowser < 5)) {
                            speak(EventType.NIGHT_BROWSER, PRIO_LOW);
                        }
                        lastPackageChangeTime = System.currentTimeMillis();
                        lastAppWarningTime = 0;
                        memoryManager.recordAppUsage(currentForegroundPackage);
                        memoryManager.logEvent("app_open", currentForegroundPackage);
                        String pkgLower = currentForegroundPackage.toLowerCase();
                        if (pkgLower.contains("spotify") || pkgLower.contains("music") || pkgLower.contains("zvuk")) {
                            memoryManager.registerHabit("music", currentForegroundPackage);
                        } else if (pkgLower.contains("tiktok") || pkgLower.contains("instagram")) {
                            memoryManager.registerHabit("social", currentForegroundPackage);
                        } else if (pkgLower.contains("game")) {
                            memoryManager.registerHabit("game", currentForegroundPackage);
                        }
                        speak(EventType.APP_REACTION, PRIO_LOW);
                    }
                }
            };
            handler.postDelayed(appReactionDebounce, 2000);
        } else {
            // Проверка долгого пребывания
            long stayDuration = now - lastPackageChangeTime;
            if (stayDuration > 30 * 60 * 1000 && now - lastAppWarningTime > 30 * 60 * 1000) {
                lastAppWarningTime = now;
                memoryManager.recordLongSession();
                memoryManager.logEvent("app_long", currentForegroundPackage);
                int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                if (hour >= 23 || hour < 5) memoryManager.recordLateNight();
                speak(EventType.APP_LONG, PRIO_MEDIUM);
            }
        }
    }

    private void speakAppReaction(String pkg) {
        if (pkg == null) return;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int visits = getAppVisitsToday(pkg);
        String text = null;

        if (pkg.contains("youtube")) {
            if (visits >= 5) text = "уже " + visits + " раз сегодня на ютубе";
            else if (visits >= 3) text = "снова ютуб — " + visits + " раз сегодня";
            else if (hour >= 23) text = "ютуб ночью... ложись спать";
            else text = pick(new String[]{"смотришь что-то интересное", "что за видео", "опять ютуб"});
        } else if (pkg.contains("tiktok") || pkg.contains("musical") || pkg.contains("zhiliaoapp")) {
            if (visits >= 5) text = visits + " раз в тикток сегодня";
            else if (hour >= 23) text = "тикток в " + hour + ":00... поздновато";
            else text = pick(new String[]{"залип на видосы", "сколько можно листать", "опять тикток"});
        } else if (pkg.contains("telegram") || pkg.contains("whatsapp") || pkg.contains("discord")) {
            if (visits >= 8) text = "уже " + visits + " раз открыл мессенджер";
            else text = pick(new String[]{"снова переписываешься", "кто-то важный пишет", "общаешься"});
        } else if (pkg.contains("instagram")) {
            if (visits >= 4) text = visits + " захода в инстаграм сегодня";
            else text = pick(new String[]{"скроллишь ленту", "что там нового", "опять соцсети"});
        } else if (pkg.contains("spotify") || pkg.contains("music") || pkg.contains("zvuk") || pkg.contains("yandex.music")) {
            text = pick(new String[]{"хороший выбор", "я слушаю с тобой", "что играет"});
        } else if (pkg.contains("game") || pkg.contains("games")) {
            if (visits >= 3) text = "уже " + visits + " раз в игры сегодня";
            else text = pick(new String[]{"о играешь", "выигрываешь", "удачи в катке"});
        } else if (pkg.equals("com.android.settings")) {
            text = pick(new String[]{"что-то настраиваешь", "осторожно с настройками"});
        } else if (pkg.contains("camera")) {
            text = pick(new String[]{"фотографируешь", "улыбнись", "лови момент"});
        } else if (pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("firefox")) {
            if (hour >= 23 || hour < 5) text = pick(new String[]{"поздно а ты всё ищешь", "ложись спать"});
            else if (visits >= 6) text = visits + " раз в браузере сегодня";
            else text = pick(new String[]{"что ищешь", "нашёл что хотел"});
        }
        if (text != null) showEventBubble(text, "app_reaction");
    }

    private String pick(String[] arr) {
        if (arr == null || arr.length == 0) return null;
        return arr[random.nextInt(arr.length)];
    }

    private String getFriendlyAppName(String pkg) {
        if (pkg == null) return "приложении";
        if (pkg.contains("tiktok")) return "TikTok";
        if (pkg.contains("youtube")) return "YouTube";
        return "этом приложении";
    }

    private String getForegroundPackage() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return "";
            long now = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(now - 5 * 60 * 1000, now);
            UsageEvents.Event event = new UsageEvents.Event();
            String lastPkg = "";
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) lastPkg = event.getPackageName();
            }
            return lastPkg;
        } catch (Exception e) { return ""; }
    }

    private void initCareTimers() {
        handler.postDelayed(new Runnable() {
            public void run() {
                if (isScreenOn && !isSleeping) {
                    checkTimeOfDayPhrases();
                }
                handler.postDelayed(this, (20 + random.nextInt(20)) * 60 * 1000);
            }
        }, 20 * 60 * 1000);
    }

    private void checkLoneliness() {
        if (isSleeping || isDozing) return;
        long diff = System.currentTimeMillis() - lastTapTime;
        if (diff > 20 * 60 * 1000 && boredom > 10) speak(EventType.BOREDOM, PRIO_MEDIUM);
        if (diff > 45 * 60 * 1000) speak(EventType.LONELY, PRIO_MEDIUM);
    }

    private void checkTimeOfDayPhrases() {
        if (isSleeping) return;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        float roll = random.nextFloat();
        if (hour >= 1 && hour < 6 && roll < 0.25f) {
            speak(EventType.DEEP_NIGHT, PRIO_LOW);
        } else if (hour == 23 || hour == 0) {
            if (roll < 0.2f) speak(EventType.NIGHT, PRIO_LOW);
        } else if (hour >= 6 && hour < 12) {
            if (roll < 0.1f) speak(EventType.MORNING, PRIO_LOW);
        } else if (hour >= 18 && hour < 22) {
            if (roll < 0.1f) speak(EventType.EVENING, PRIO_LOW);
        } else if (hour >= 12 && hour < 18) {
            if (roll < 0.08f) speak(EventType.DAY_BREAK, PRIO_IDLE);
        }
    }

    private void checkIdleActivity() {
        if (isSleeping || isDozing || random.nextFloat() > 0.1f) return;
        speak(EventType.IDLE, PRIO_IDLE);
    }

    private void checkInactivityReminder() {
        if (isSleeping) return;
        if (System.currentTimeMillis() - lastTapTime > 2 * 3600 * 1000) speak(EventType.LONELY, PRIO_LOW);
    }

    private void updateAffection(float delta) {
        affection = Math.max(0f, Math.min(15f, affection + delta));
        if (affection > 12f) memoryManager.logEvent("high_affection", String.valueOf((int)affection));
        if (affection > 10f) currentMood = DianaMood.HAPPY;
        else if (affection < 3f) currentMood = DianaMood.CALM;
    }

    private void updateBoredom(float delta) {
        boredom = Math.max(0f, Math.min(15f, boredom + delta));
        if (boredom > 10f) currentMood = DianaMood.LONELY;
        else if (boredom < 3f) currentMood = DianaMood.CALM;
    }

    private void updateSleepiness(float delta) {
        sleepiness = Math.max(0f, Math.min(15f, sleepiness + delta));
        if (sleepiness > 10f) currentMood = DianaMood.SLEEPY;
        else if (sleepiness < 3f) currentMood = DianaMood.CALM;
    }

    private void yawnAnimation() {
        if (characterImage == null || isSleeping || animationLocked) return;
        if (dianaYawn == null) return;
        try { setFace(dianaYawn); } catch (Exception ignored) { return; }
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(characterImage, "scaleY", 1.0f, 1.06f, 1.0f);
        scaleY.setDuration(1200);
        scaleY.setInterpolator(new AccelerateDecelerateInterpolator());
        scaleY.addListener(new AnimatorListenerAdapter() {
            public void onAnimationEnd(Animator animation) {
                if (characterImage != null && !isSleeping && !animationLocked) {
                    setFace(originalBitmap);
                    // После зевания иногда смотрит в сторону
                    if (random.nextFloat() < 0.4f) {
                        handler.postDelayed(new Runnable() {
                            public void run() {
                                if (!isSleeping && !animationLocked) {
                                    if (random.nextBoolean()) lookLeft(); else lookRight();
                                }
                            }
                        }, 300);
                    }
                }
            }
        });
        scaleY.start();
        // Обновляем сонность
        updateSleepiness(0.1f);
    }

    private void jumpAnimation() {
        if (characterImage == null || isSleeping) return;
        if (characterAnimator != null && characterAnimator.isRunning()) {
            characterAnimator.pause();
        }
        characterImage.animate().cancel();
        characterImage.animate()
            .translationYBy(-12f)
            .setDuration(150)
            .setInterpolator(decelerateInterp)
            .withEndAction(new Runnable() {
                public void run() {
                    if (characterImage == null) return;
                    characterImage.animate()
                        .translationYBy(12f)
                        .setDuration(200)
                        .setInterpolator(new BounceInterpolator())
                        .withEndAction(new Runnable() {
                            public void run() {
                                if (characterAnimator != null && !isSleeping) {
                                    characterAnimator.resume();
                                }
                            }
                        }).start();
                }
            }).start();
    }

    private void startBlinking() {
        if (!blinkReady || isSleeping) return;
        if (blinkRunnable != null) handler.removeCallbacks(blinkRunnable);
        blinkRunnable = new Runnable() {
            public void run() {
                if (isSleeping) return;
                // Скорость моргания зависит от настроения
                int baseDelay;
                switch (currentMood) {
                    case SLEEPY: baseDelay = 1500 + random.nextInt(1500); break;
                    case HAPPY: baseDelay = 2000 + random.nextInt(2000); break;
                    case LONELY: baseDelay = 4000 + random.nextInt(3000); break;
                    default: baseDelay = 3000 + random.nextInt(4000); break;
                }
                performBlink();
                // SLEEPY — иногда двойное моргание
                if (currentMood == DianaMood.SLEEPY && random.nextFloat() < 0.3f) {
                    final Runnable self = this;
                    handler.postDelayed(new Runnable() {
                        public void run() {
                            if (!isSleeping) {
                                performBlink();
                                handler.postDelayed(self, 3000 + random.nextInt(2000));
                            }
                        }
                    }, 600);
                } else {
                    handler.postDelayed(this, baseDelay);
                }
            }
        };
        handler.postDelayed(blinkRunnable, 2000 + random.nextInt(2000));
    }

    private void performBlink() {
        if (isSleeping || characterImage == null) return;
        characterImage.setImageBitmap(blinkHalfBitmap);
        handler.postDelayed(new Runnable() { public void run() { characterImage.setImageBitmap(blinkClosedBitmap); handler.postDelayed(new Runnable() { public void run() { characterImage.setImageBitmap(blinkHalfBitmap); handler.postDelayed(new Runnable() { public void run() { if (characterImage != null && !isSleeping) setFace(originalBitmap); } }, 50); } }, 50); } }, 50);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupOverlay() {
        if (!Settings.canDrawOverlays(this)) return;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        initBubbleStyleCache();
        particleColors = new int[]{Color.parseColor("#D4C5F0"), Color.parseColor("#A6C8FF"), Color.WHITE};
        
        cachedBubbleView = new TextView(this);
        cachedBubbleView.setTextSize(13);
        cachedBubbleView.setTypeface(Typeface.MONOSPACE);
        cachedBubbleView.setPadding(20, 10, 20, 10);
        cachedBubbleParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ?
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        cachedBubbleParams.gravity = Gravity.TOP | Gravity.START;

        RelativeLayout layout = new RelativeLayout(this);
        characterImage = new ImageView(this);
        characterImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        characterImage.setAdjustViewBounds(true);
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try { originalBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.diana, opts); } catch (Exception e) {}
        if (originalBitmap == null) return;
        int savedSize = getSharedPreferences("DianaPrefs", MODE_PRIVATE).getInt("char_size", 350);
        int targetWidth = savedSize;
        int targetHeight = (int)(((float)originalBitmap.getHeight() / originalBitmap.getWidth()) * targetWidth);
        originalBitmap = Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true);
        currentFaceBitmap = originalBitmap;
        characterImage.setImageBitmap(originalBitmap);
        layout.addView(characterImage, new RelativeLayout.LayoutParams(targetWidth, targetHeight));
        
        particleView = new ParticleView(this);
        RelativeLayout.LayoutParams plp = new RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT);
        particleView.setVisibility(View.GONE);
        layout.addView(particleView, plp);

        overlayParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        overlayParams.gravity = Gravity.TOP | Gravity.START;
        overlayParams.x = 100; overlayParams.y = 300;
        overlayView = layout;
        try { windowManager.addView(overlayView, overlayParams); } catch (Exception e) { return; }
        loadBlinkAssets(); loadExtraSprites();
        try { sleepBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.diana_sleep, opts); } catch (Exception ignored) {}
        BitmapFactory.Options opts2 = new BitmapFactory.Options();
        opts2.inScaled = false;
        opts2.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try {
            originalBitmapTeal = BitmapFactory.decodeResource(getResources(), R.drawable.diana_teal, opts2);
            if (originalBitmapTeal != null) {
                int tw = 350;
                int th = (int)(((float)originalBitmapTeal.getHeight() / originalBitmapTeal.getWidth()) * tw);
                originalBitmapTeal = Bitmap.createScaledBitmap(originalBitmapTeal, tw, th, true);
            }
        } catch (Exception ignored) {}
        try { blinkOpenTeal = BitmapFactory.decodeResource(getResources(), R.drawable.blink_open_teal, opts2); } catch (Exception ignored) {}
        try { blinkHalfTeal = BitmapFactory.decodeResource(getResources(), R.drawable.blink_half_teal, opts2); } catch (Exception ignored) {}
        try { blinkClosedTeal = BitmapFactory.decodeResource(getResources(), R.drawable.blink_closed_teal, opts2); } catch (Exception ignored) {}

        currentJacketColor = getSharedPreferences("DianaPrefs", MODE_PRIVATE).getString("char_color", "blue");
        applyJacketColor(currentJacketColor);
        startContinuousAnimation(); if (blinkReady) startBlinking();
        enableTouch();
    }

    private void loadBlinkAssets() {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false; opts.inPreferredConfig = Bitmap.Config.RGB_565;
        try {
            blinkOpenBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_open, opts);
            blinkHalfBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_half, opts);
            blinkClosedBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_closed, opts);
            if (blinkOpenBitmap != null && blinkHalfBitmap != null && blinkClosedBitmap != null) {
                blinkOpenBitmap.setDensity(Bitmap.DENSITY_NONE);
                blinkHalfBitmap.setDensity(Bitmap.DENSITY_NONE);
                blinkClosedBitmap.setDensity(Bitmap.DENSITY_NONE);
                blinkReady = true;
            }
        } catch (Exception e) { blinkReady = false; }
    }

    private void loadExtraSprites() {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false; opts.inPreferredConfig = Bitmap.Config.RGB_565;
        try { dianaLookRight = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_right, opts); } catch (Exception e) {}
        try { dianaLookLeft = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_left, opts); } catch (Exception e) {}
        try { dianaSmile = BitmapFactory.decodeResource(getResources(), R.drawable.diana_smile, opts); } catch (Exception e) {}
        try { dianaYawn = BitmapFactory.decodeResource(getResources(), R.drawable.diana_yawn, opts); } catch (Exception e) {}
        try { dianaLookRightTeal = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_right_teal, opts); } catch (Exception e) {}
        try { dianaLookLeftTeal = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_left_teal, opts); } catch (Exception e) {}
        try { dianaSmileTeal = BitmapFactory.decodeResource(getResources(), R.drawable.diana_smile_teal, opts); } catch (Exception e) {}
        try { dianaYawnTeal = BitmapFactory.decodeResource(getResources(), R.drawable.diana_yawn_teal, opts); } catch (Exception e) {}
    }

    @SuppressLint("ClickableViewAccessibility")
    private void enableTouch() {
        if (overlayView == null || overlayParams == null) return;
        final int[] startX = new int[1]; final int[] startY = new int[1];
        final float[] touchX = new float[1]; final float[] touchY = new float[1];
        final boolean[] isDragging = {false}; final boolean[] longPressTriggered = {false};
        final Runnable[] longPressRunnable = new Runnable[1];
        overlayView.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent event) {
                if (windowManager == null || overlayView == null || overlayParams == null) return false;
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX[0] = overlayParams.x; startY[0] = overlayParams.y;
                        touchX[0] = event.getRawX(); touchY[0] = event.getRawY();
                        isDragging[0] = false; longPressTriggered[0] = false;
                        longPressRunnable[0] = new Runnable() { public void run() { longPressTriggered[0] = true; } };
                        handler.postDelayed(longPressRunnable[0], LONG_PRESS_DELAY);
                        long nowTapDown = System.currentTimeMillis();
                        if (nowTapDown - tapWindowStart > 2000) {
                            tapCount = 1;
                            tapWindowStart = nowTapDown;
                        } else {
                            tapCount++;
                            if (tapCount == 2) {
                                speak(EventType.DOUBLE_TAP, PRIO_LOW);
                            } else if (tapCount >= 4) {
                                speak(EventType.TICKLE, PRIO_MEDIUM);
                                tapCount = 0;
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        // Игнорируем мультитач — только первый pointer
                        if (event.getPointerCount() > 1) return true;
                        if (!isDragging[0] && !longPressTriggered[0]) {
                            float moveX = event.getRawX() - touchX[0];
                            float moveY = event.getRawY() - touchY[0];
                            float moveDist = (float)Math.sqrt(moveX * moveX + moveY * moveY);
                            // Если палец ушёл далеко — отменяем тап
                            if (moveDist > 40f) {
                                if (longPressRunnable[0] != null) handler.removeCallbacks(longPressRunnable[0]);
                                isDragging[0] = true;
                                longPressTriggered[0] = false;
                            } else if (moveDist > 20f) {
                                if (longPressRunnable[0] != null) handler.removeCallbacks(longPressRunnable[0]);
                                isDragging[0] = true;
                                longPressTriggered[0] = false;
                            }
                        }
                        if (longPressTriggered[0]) {
                            float dx = event.getRawX() - touchX[0], dy = event.getRawY() - touchY[0];
                            isDragging[0] = true;
                            overlayParams.x = startX[0] + (int) dx;
                            overlayParams.y = startY[0] + (int) dy;
                            long nowMove = System.currentTimeMillis();
                            if (nowMove - lastDragUpdateTime > 32) {
                                lastDragUpdateTime = nowMove;
                                try { windowManager.updateViewLayout(overlayView, overlayParams); } catch (Exception ignored) {}
                                if (bubbleView != null && bubbleParams != null) {
                                    bubbleParams.x = overlayParams.x - 20;
                                    bubbleParams.y = overlayParams.y - 80;
                                    try { windowManager.updateViewLayout(bubbleView, bubbleParams); } catch (Exception ignored) {}
                                }
                            }
                            long nowDrag = System.currentTimeMillis();
                            if (nowDrag - lastDragPhraseTime > 2000) {
                                lastDragPhraseTime = nowDrag; isDraggingBubble = true; speak(EventType.DRAG, PRIO_LOW);
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_POINTER_UP:
                        // Второй палец убран — сбрасываем origin чтобы не телепортировало
                        if (longPressTriggered[0] && isDragging[0]) {
                            startX[0] = overlayParams.x;
                            startY[0] = overlayParams.y;
                            touchX[0] = event.getRawX();
                            touchY[0] = event.getRawY();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (longPressRunnable[0] != null) handler.removeCallbacks(longPressRunnable[0]);
                        isDraggingBubble = false;
                        float finalDx = event.getRawX() - touchX[0];
                        float finalDy = event.getRawY() - touchY[0];
                        float finalDist = (float)Math.sqrt(finalDx * finalDx + finalDy * finalDy);
                        boolean movedTooFar = finalDist > 25f;
                        if (!isDragging[0] && !longPressTriggered[0] && !movedTooFar) {
                            long nowTap = System.currentTimeMillis();
                            if (nowTap - lastTapProcessTime < MIN_TAP_PROCESS_INTERVAL) return true;
                            lastTapProcessTime = nowTap;

                            if (isSleeping || isDozing) { 
                                if (nightSleepMode) {
                                    int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                                    if (hour < 6) { speak(EventType.NIGHT, PRIO_MEDIUM); return true; }
                                    else { nightSleepMode = false; savePrefs(); }
                                }
                                wakeUp(); showEventBubble("Я проснулась.", "wakeup"); return true; 
                            }
                            lastTapTime = System.currentTimeMillis();
                            updateAffection(0.3f); updateBoredom(-0.2f);
                            
                            jumpAnimation();
                            handler.postDelayed(new Runnable() { public void run() {
                                if (characterImage != null && affection > 10 && dianaSmile != null) {
                                    setFace(dianaSmile);
                                    handler.postDelayed(new Runnable() { public void run() {
                                        if (characterImage != null && !isSleeping) {
                                            setFace(originalBitmap);
                                            if (isDozing) applyGrayscaleFilter(true);
                                        }
                                    }}, 1500);
                                }
                            }}, 50);

                            spawnParticles(0, 0);
                            long nowStreak = System.currentTimeMillis();
                            if (nowStreak - tapStreakStart > 8000) {
                                tapStreakCount = 1;
                                tapStreakStart = nowStreak;
                            } else {
                                tapStreakCount++;
                            }
                            final int streak = tapStreakCount;
                            handler.postDelayed(new Runnable() { public void run() {
                                if (streak >= 5) {
                                    speak(EventType.TICKLE, PRIO_MEDIUM);
                                } else {
                                    speak(EventType.TAP, PRIO_LOW);
                                }
                            }}, 150);

                            interactionCounter++;
                            if (System.currentTimeMillis() - lastInteractionResetTime > 3600_000) {
                                interactionCounter = 0; lastInteractionResetTime = System.currentTimeMillis();
                            }
                            prefsDirty = true;
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void spawnParticles(int x, int y) {
        if (particleView == null || isSleeping) return;
        if (characterImage == null) return;
        particlesActive = true;
        int cx = characterImage.getWidth() / 2;
        int cy = characterImage.getHeight() / 3;
        particleView.launch(cx, cy, 6, particleColors, new Runnable() {
            public void run() { particlesActive = false; }
        });
    }

    private boolean isMusicPlaying() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    private void checkMusic() {
        if (isSleeping || isDozing) return;
        if (isMusicPlaying()) {
            long now = System.currentTimeMillis();
            if (now - lastMusicBubbleTime > 600_000) {
                String pkg = currentForegroundPackage.toLowerCase();
                String[] NON_MUSIC_APPS = {"tiktok", "musical", "zhiliaoapp", "instagram", "youtube", "video", "netflix", "twitch", "vk", "ok.ru", "browser", "chrome", "firefox"};
                boolean isInVideoApp = false;
                for (String app : NON_MUSIC_APPS) { if (pkg.contains(app)) { isInVideoApp = true; break; } }
                if (isInVideoApp) return;
                boolean isMusicApp = pkg.contains("spotify") || pkg.contains("music") || pkg.contains("soundcloud") || pkg.contains("zvuk") || pkg.contains("yandex.music") || pkg.contains("vkmusic");
                if (isMusicApp || pkg.isEmpty()) {
                    lastMusicBubbleTime = now;
                    memoryManager.recordAppUsage("music");
                    memoryManager.logEvent("music", currentForegroundPackage);
                    speak(EventType.MUSIC, PRIO_MEDIUM);
                    musicSessions++;
                    int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                    if (hour >= 23 || hour <= 4) musicSessions++;
                }
            }
        }
    }

    private void scheduleDynamicUpdate() {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (isWifiConnected() && geminiClient != null) {
                    List<String> dynamicCategories = Arrays.asList(
                        "tap_phrases", "drag_phrases", "lonely_phrases", 
                        "idle_phrases", "boredom_phrases", "return_phrases", 
                        "app_reaction_phrases", "mood_happy"
                    );
                    
                    final String categoryToUpdate = selectOldestCategory(dynamicCategories);
                    
                    geminiClient.generateDynamicPhrases(
                        Collections.singletonList(categoryToUpdate), 
                        memoryManager.getContextForGroq(),
                        new GeminiClient.GeminiCallback() {
                            @Override public void onResponse(String t) {
                                // Сохраняем время успеха только ТУТ
                                getSharedPreferences("UpdateLog", MODE_PRIVATE)
                                    .edit().putLong(categoryToUpdate, System.currentTimeMillis()).apply();
                            }
                            @Override public void onError(String e) { /* Категория обновится в следующий раз */ }
                        }
                    );
                }
                handler.postDelayed(this, 24 * 3600 * 1000); 
            }
        }, 60 * 1000);
    }

    private String selectOldestCategory(List<String> cats) {
        SharedPreferences prefs = getSharedPreferences("UpdateLog", MODE_PRIVATE);
        String oldest = cats.get(0);
        long minTime = Long.MAX_VALUE;
        for (String c : cats) {
            long time = prefs.getLong(c, 0);
            if (time < minTime) { minTime = time; oldest = c; }
        }
        return oldest;
    }

    private boolean isWifiConnected() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected() && ni.getType() == android.net.ConnectivityManager.TYPE_WIFI;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (appReactionDebounce != null) handler.removeCallbacks(appReactionDebounce);
        if (appCheckRunnable != null) handler.removeCallbacks(appCheckRunnable);
        if (savePrefsRunnable != null) handler.removeCallbacks(savePrefsRunnable);
        if (unifiedCheckRunnable != null) handler.removeCallbacks(unifiedCheckRunnable);
        if (characterAnimator != null) characterAnimator.cancel();
        try { if (batteryReceiver != null) unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
        try { if (chargerReceiver != null) unregisterReceiver(chargerReceiver); } catch (Exception ignored) {}
        try { if (screenReceiver != null) unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        try { if (headsetReceiver != null) unregisterReceiver(headsetReceiver); } catch (Exception ignored) {}
        try { if (notificationReceiver != null) unregisterReceiver(notificationReceiver); } catch (Exception ignored) {}
        if (sensorManager != null) sensorManager.unregisterListener(sensorListener);
        if (bubbleView != null) {
            try { windowManager.removeView(bubbleView); } catch (Exception ignored) {}
            bubbleView = null;
        }
        if (overlayView != null) { try { windowManager.removeView(overlayView); } catch (Exception ignored) {} }
        super.onDestroy();
    }

    private void recalculateMood() {
        long now = System.currentTimeMillis();
        long idleMs = now - lastTapTime;
        float idleHours = idleMs / 3600000f;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);

        // Плавно меняем параметры
        if (idleHours > 2f) boredom = Math.min(15f, boredom + 0.3f);
        if (idleHours > 4f) loneliness = Math.min(15f, loneliness + 0.5f);
        if (hour >= 22 || hour < 6) sleepiness = Math.min(15f, sleepiness + 0.4f);
        if (hour >= 8 && hour < 20) sleepiness = Math.max(0f, sleepiness - 0.1f);
        if (hour >= 8 && hour < 20) energy = Math.min(10f, energy + 0.1f);
        if (hour >= 22 || hour < 6) energy = Math.max(0f, energy - 0.2f);
        curiosity = Math.min(10f, affection * 0.4f + random.nextFloat() * 2f);

        // Учитываем Groq-анализ
        if ("happy".equals(lastAnalyzedMood) && currentMood == DianaMood.CALM) {
            affection = Math.min(15f, affection + 0.2f);
        } else if ("lonely".equals(lastAnalyzedMood) && loneliness < 8f) {
            loneliness = Math.min(15f, loneliness + 0.3f);
        } else if ("sleepy".equals(lastAnalyzedMood)) {
            sleepiness = Math.min(15f, sleepiness + 0.2f);
        }
        if ("high".equals(lastAnalyzedSocialLevel)) {
            boredom = Math.max(0f, boredom - 0.3f);
        }

        // Настроение — приоритет по силе параметра
        DianaMood newMood;
        if (sleepiness > 11f) newMood = DianaMood.SLEEPY;
        else if (affection > 11f) newMood = DianaMood.HAPPY;
        else if (loneliness > 10f || boredom > 10f) newMood = DianaMood.LONELY;
        else if (curiosity > 7f && random.nextFloat() < 0.4f) newMood = DianaMood.CURIOUS;
        else newMood = DianaMood.CALM;

        // Меняем только если настроение реально изменилось
        if (newMood != currentMood) {
            currentMood = newMood;
            memoryManager.saveMood(currentMood.name().toLowerCase(), affection, boredom, sleepiness);
            updateAnimationsForMood();
        }
    }

    private void updateAnimationsForMood() {
        if (isSleeping || animationLocked) return;
        startContinuousAnimation();
        if (blinkReady) {
            if (blinkRunnable != null) handler.removeCallbacks(blinkRunnable);
            startBlinking();
        }
        // Взгляд зависит от настроения
        if (currentMood == DianaMood.LONELY && random.nextFloat() < 0.5f) {
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (!isSleeping && !animationLocked) {
                        if (random.nextBoolean()) lookLeft(); else lookRight();
                    }
                }
            }, 500 + random.nextInt(1000));
        } else if (currentMood == DianaMood.CURIOUS) {
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (!isSleeping && !animationLocked) lookRight();
                }
            }, 300);
        } else if (currentMood == DianaMood.HAPPY && random.nextFloat() < 0.4f) {
            handler.postDelayed(new Runnable() {
                public void run() { if (!isSleeping) jumpAnimation(); }
            }, 200);
        }

        // Зевание при сонном настроении
        if (currentMood == DianaMood.SLEEPY && dianaYawn != null && random.nextFloat() < 0.5f) {
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (!isSleeping && !animationLocked) yawnAnimation();
                }
            }, 1000 + random.nextInt(2000));
        }
    }

    private void checkSystemState() {
        long now = System.currentTimeMillis();
        if (now - lastSystemCheckTime < SYSTEM_CHECK_INTERVAL) return;
        lastSystemCheckTime = now;

        // RAM
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long availMb = mi.availMem / 1048576L;
            long totalMb = mi.totalMem / 1048576L;
            int ramPercent = (int)(100 - (availMb * 100 / totalMb));
            if (ramPercent > 90) {
                speak(EventType.LOW_RAM, PRIO_HIGH);
            } else if (ramPercent > 80) {
                speak(EventType.LOW_RAM, PRIO_MEDIUM);
            }
        }

        // CPU температура
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(
                new java.io.FileReader("/sys/class/thermal/thermal_zone0/temp"));
            String line = br.readLine(); br.close();
            if (line != null) {
                int temp = Integer.parseInt(line.trim()) / 1000;
                if (temp > 45) {
                    speak(EventType.HIGH_TEMP, PRIO_HIGH);
                } else if (temp > 40) {
                    speak(EventType.HIGH_TEMP, PRIO_LOW);
                }
            }
        } catch (Exception ignored) {}

        // Место на диске
        try {
            android.os.StatFs stat = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            long free = stat.getAvailableBlocksLong() * stat.getBlockSizeLong() / 1048576L;
            if (free < 500) {
                speak(EventType.LOW_STORAGE, PRIO_HIGH);
            } else if (free < 1024) {
                speak(EventType.LOW_STORAGE, PRIO_LOW);
            }
        } catch (Exception ignored) {}

        // Экран давно не гас
        if (screenOnSince > 0) {
            long screenOnMs = System.currentTimeMillis() - screenOnSince;
            if (screenOnMs > 2 * 3600 * 1000 && random.nextFloat() < 0.3f) {
                speak(EventType.SCREEN_ON_LONG, PRIO_LOW);
            }
        }

        // День недели
        Calendar calDay = Calendar.getInstance();
        int dayOfWeek = calDay.get(Calendar.DAY_OF_WEEK);
        int hourDay = calDay.get(Calendar.HOUR_OF_DAY);
        int minute = calDay.get(Calendar.MINUTE);

        if (hourDay == 0 && minute < 30 && random.nextFloat() < 0.5f) {
            speak(EventType.MIDNIGHT, PRIO_LOW);
        }
        if (dayOfWeek == Calendar.MONDAY && hourDay >= 8 && hourDay < 10 && random.nextFloat() < 0.3f) {
            speak(EventType.MONDAY, PRIO_LOW);
        }
        if (dayOfWeek == Calendar.FRIDAY && hourDay >= 17 && hourDay < 20 && random.nextFloat() < 0.3f) {
            speak(EventType.FRIDAY, PRIO_LOW);
        }
        if ((dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) && hourDay >= 10 && hourDay < 14 && random.nextFloat() < 0.2f) {
            speak(EventType.WEEKEND, PRIO_LOW);
        }

        // Долго без тапа
        long noTapMs = System.currentTimeMillis() - lastTapTime;
        if (noTapMs > 24 * 3600 * 1000 && now - lastNoTapCheckTime > 3 * 3600 * 1000) {
            lastNoTapCheckTime = now;
            speak(EventType.NO_TAP_LONG, PRIO_MEDIUM);
        }

        // Обновляем UI
        try {
            android.app.ActivityManager am2 = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi2 = new android.app.ActivityManager.MemoryInfo();
            String ramVal = "--";
            if (am2 != null) {
                am2.getMemoryInfo(mi2);
                ramVal = String.valueOf(mi2.availMem / 1048576L);
            }
            String tempStr = "--";
            try {
                java.io.BufferedReader br2 = new java.io.BufferedReader(new java.io.FileReader("/sys/class/thermal/thermal_zone0/temp"));
                tempStr = String.valueOf(Integer.parseInt(br2.readLine().trim()) / 1000);
                br2.close();
            } catch (Exception ignored) {}
            android.os.StatFs stat2 = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            final String diskStr = String.valueOf(stat2.getAvailableBlocksLong() * stat2.getBlockSizeLong() / 1048576L);
            final String moodStr = currentMood.name().toLowerCase();
            final String tempFinal = tempStr;
            Intent uiIntent = new Intent("DIANA_UI_UPDATE");
            uiIntent.putExtra("ram", ramVal);
            uiIntent.putExtra("temp", tempFinal);
            uiIntent.putExtra("disk", diskStr);
            uiIntent.putExtra("mood", moodStr);
            sendBroadcast(uiIntent);
        } catch (Exception ignored) {}
    }

    private void checkNetworkType() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.net.Network network = cm.getActiveNetwork();
                if (network == null) return;
                android.net.NetworkCapabilities cap = cm.getNetworkCapabilities(network);
                if (cap == null) return;
                boolean isMobile = cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR);
                if (isMobile && random.nextFloat() < 0.15f) speak(EventType.MOBILE_DATA, PRIO_IDLE);
            } else {
                android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
                if (ni != null && ni.isConnected() && ni.getType() == android.net.ConnectivityManager.TYPE_MOBILE) {
                    if (random.nextFloat() < 0.15f) speak(EventType.MOBILE_DATA, PRIO_IDLE);
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private long getScreenTimeToday() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return 0;
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long start = cal.getTimeInMillis();
            long end = System.currentTimeMillis();
            
            android.app.usage.UsageEvents events = usm.queryEvents(start, end);
            android.app.usage.UsageEvents.Event event = new android.app.usage.UsageEvents.Event();
            Map<String, Long> lastResumeTime = new HashMap<String, Long>();
            long total = 0;
            String myPkg = getPackageName();

            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                String pkg = event.getPackageName();
                if (pkg == null || pkg.equals("com.android.systemui") || pkg.equals(myPkg) || pkg.toLowerCase().contains("launcher")) continue;
                
                int type = event.getEventType();
                if (type == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                    lastResumeTime.put(pkg, event.getTimeStamp());
                } else if (type == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED || type == 23) {
                    if (lastResumeTime.containsKey(pkg)) {
                        long resTime = lastResumeTime.get(pkg);
                        long pauseTime = event.getTimeStamp();
                        if (pauseTime > resTime) total += (pauseTime - resTime);
                        lastResumeTime.remove(pkg);
                    }
                }
            }
            return total;
        } catch (Exception e) { return 0; }
    }

    private long getScreenTimeYesterday() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return 0;
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DAY_OF_YEAR, -1);
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long start = cal.getTimeInMillis();
            long end = start + 24 * 3600 * 1000L;
            
            android.app.usage.UsageEvents events = usm.queryEvents(start, end);
            android.app.usage.UsageEvents.Event event = new android.app.usage.UsageEvents.Event();
            Map<String, Long> lastResumeTime = new HashMap<String, Long>();
            long total = 0;
            String myPkg = getPackageName();

            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                String pkg = event.getPackageName();
                if (pkg == null || pkg.equals("com.android.systemui") || pkg.equals(myPkg) || pkg.toLowerCase().contains("launcher")) continue;
                
                int type = event.getEventType();
                if (type == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                    lastResumeTime.put(pkg, event.getTimeStamp());
                } else if (type == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED || type == 23) {
                    if (lastResumeTime.containsKey(pkg)) {
                        long resTime = lastResumeTime.get(pkg);
                        long pauseTime = event.getTimeStamp();
                        if (pauseTime > resTime) total += (pauseTime - resTime);
                        lastResumeTime.remove(pkg);
                    }
                }
            }
            return total;
        } catch (Exception e) { return 0; }
    }

    private int getAppVisitsToday(String pkg) {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return 0;
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            long startOfDay = cal.getTimeInMillis();
            android.app.usage.UsageEvents events = usm.queryEvents(startOfDay, System.currentTimeMillis());
            android.app.usage.UsageEvents.Event event = new android.app.usage.UsageEvents.Event();
            int count = 0;
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                if (event.getEventType() == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
                    && event.getPackageName().equals(pkg)) {
                    count++;
                }
            }
            return count;
        } catch (Exception e) { return 0; }
    }

    private void checkScreenTimeStats() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), getPackageName()) != AppOpsManager.MODE_ALLOWED) return;

        long now = System.currentTimeMillis();
        if (now - lastScreenTimeCheck < 30 * 60 * 1000) return;
        lastScreenTimeCheck = now;

        todayScreenTimeMs = getScreenTimeToday();
        yesterdayScreenTimeMs = getScreenTimeYesterday();

        long todayMin = todayScreenTimeMs / 60000;
        long yestMin = yesterdayScreenTimeMs / 60000;

        if (todayMin < 10) return;

        String phrase = null;
        if (yestMin > 0) {
            long diff = todayMin - yestMin;
            if (diff > 30) {
                phrase = "сегодня уже " + todayMin + " мин в телефоне — на " + diff + " больше чем вчера";
            } else if (diff < -30) {
                long absDiff = Math.abs(diff);
                phrase = "сегодня " + todayMin + " мин — на " + absDiff + " меньше чем вчера";
            } else if (todayMin > 180 && random.nextFloat() < 0.4f) {
                phrase = "уже " + (todayMin / 60) + " ч " + (todayMin % 60) + " мин в телефоне сегодня";
            }
        } else if (todayMin > 120) {
            phrase = "сегодня " + todayMin + " минут в телефоне";
        }
        if (phrase != null) showEventBubble(phrase, "observation");
        }

        private void generateDailyDiary() {
        long now = System.currentTimeMillis();
        if (now - lastDiaryTime < 20 * 3600 * 1000L) return;
        if (geminiClient == null || !geminiClient.isAvailable()) return;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 20) return;
        lastDiaryTime = now;

        String prompt = memoryManager.generateDiaryPrompt();
        geminiClient.generateSinglePhrase(prompt, new GeminiClient.SinglePhraseCallback() {
            public void onResponse(String text) {
                if (text != null && text.length() > 10) {
                    getSharedPreferences(PREFS_DIARY, MODE_PRIVATE)
                        .edit()
                        .putString("last_entry", text)
                        .putLong("last_entry_time", System.currentTimeMillis())
                        .apply();
                    Intent intent = new Intent("DIANA_UI_UPDATE");
                    intent.putExtra("diary_entry", text);
                    sendBroadcast(intent);
                }
            }
            public void onError(String error) {}
        });
        }

        private void startChain(final String context, final String[] followUps, final long[] delays) {
        if (chainRunnable != null) handler.removeCallbacks(chainRunnable);
        chainContext = context;
        chainStartTime = System.currentTimeMillis();
        for (int i = 0; i < followUps.length && i < delays.length; i++) {
            final String followUp = followUps[i];
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (!isSleeping && chainContext.equals(context)) {
                        showEventBubble(followUp, "observation");
                    }
                }
            }, delays[i]);
        }
        }

        private void checkChainReactions() {
        if (isSleeping) return;
        String pkg = currentForegroundPackage.toLowerCase();
        long stayMs = System.currentTimeMillis() - lastPackageChangeTime;

        if (pkg.contains("youtube") && stayMs > 5 * 60 * 1000 && stayMs < 6 * 60 * 1000) {
            startChain("youtube",
                new String[]{"всё ещё смотришь?", "час в ютубе уже", "может хватит на сегодня"},
                new long[]{10 * 60 * 1000, 25 * 60 * 1000, 50 * 60 * 1000});
        } else if (pkg.contains("tiktok") && stayMs > 3 * 60 * 1000 && stayMs < 4 * 60 * 1000) {
            startChain("tiktok",
                new String[]{"листаешь всё ещё", "уже полчаса в тикток", "оторвись от экрана"},
                new long[]{7 * 60 * 1000, 27 * 60 * 1000, 47 * 60 * 1000});
        } else if (pkg.contains("game") && stayMs > 10 * 60 * 1000 && stayMs < 11 * 60 * 1000) {
            startChain("game",
                new String[]{"как игра?", "долго играешь", "сделай перерыв"},
                new long[]{20 * 60 * 1000, 40 * 60 * 1000, 60 * 60 * 1000});
        }
        }

        private String withName(String phrase) {
        if (operatorName != null && !operatorName.isEmpty() && random.nextFloat() < 0.15f) {
            return phrase + ", " + operatorName;
        }
        return phrase;
        }

    private void applyJacketColor(String color) {
        currentJacketColor = color;
        getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putString("char_color", color).apply();

        if ("teal".equals(color) && originalBitmapTeal != null) {
            originalBitmap = originalBitmapTeal;
            if (blinkOpenTeal != null) blinkOpenBitmap = blinkOpenTeal;
            if (blinkHalfTeal != null) blinkHalfBitmap = blinkHalfTeal;
            if (blinkClosedTeal != null) blinkClosedBitmap = blinkClosedTeal;
            if (dianaLookRightTeal != null) dianaLookRight = dianaLookRightTeal;
            if (dianaLookLeftTeal != null) dianaLookLeft = dianaLookLeftTeal;
            if (dianaSmileTeal != null) dianaSmile = dianaSmileTeal;
            if (dianaYawnTeal != null) dianaYawn = dianaYawnTeal;
        } else {
            // Перезагружаем оригинальные спрайты
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try {
                Bitmap base = BitmapFactory.decodeResource(getResources(), R.drawable.diana, opts);
                if (base != null) {
                    int tw = 350;
                    int th = (int)(((float)base.getHeight() / base.getWidth()) * tw);
                    originalBitmap = Bitmap.createScaledBitmap(base, tw, th, true);
                }
            } catch (Exception ignored) {}
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            try { blinkOpenBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_open, opts); } catch (Exception ignored) {}
            try { blinkHalfBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_half, opts); } catch (Exception ignored) {}
            try { blinkClosedBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.blink_closed, opts); } catch (Exception ignored) {}
            try { dianaLookRight = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_right, opts); } catch (Exception ignored) {}
            try { dianaLookLeft = BitmapFactory.decodeResource(getResources(), R.drawable.diana_look_left, opts); } catch (Exception ignored) {}
            try { dianaSmile = BitmapFactory.decodeResource(getResources(), R.drawable.diana_smile, opts); } catch (Exception ignored) {}
            try { dianaYawn = BitmapFactory.decodeResource(getResources(), R.drawable.diana_yawn, opts); } catch (Exception ignored) {}
        }

        if (!isSleeping && characterImage != null) {
            currentFaceBitmap = originalBitmap;
            characterImage.setImageBitmap(originalBitmap);
        }
    }
}
