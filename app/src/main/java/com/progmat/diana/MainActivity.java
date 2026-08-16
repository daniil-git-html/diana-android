package com.progmat.diana;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private WebView webView;

    private long lastJsUpdate = 0;
    private static final long JS_THROTTLE = 300;
    private StringBuilder debugLogs = new StringBuilder();
    private AlertDialog debugDialog;
    private TextView debugTextView;

    private void showDebugDialog() {
        if (debugDialog != null && debugDialog.isShowing()) return;
        debugLogs.setLength(0);
        debugTextView = new TextView(this);
        debugTextView.setTextSize(12);
        debugTextView.setPadding(30, 30, 30, 30);
        debugTextView.setBackgroundColor(Color.BLACK);
        debugTextView.setTextColor(Color.GREEN);
        debugTextView.setTypeface(Typeface.MONOSPACE);
        
        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(debugTextView);
        
        debugDialog = new AlertDialog.Builder(this)
            .setTitle("GEMINI DEBUG")
            .setView(scrollView)
            .setPositiveButton("OK", null)
            .create();
        debugDialog.show();
    }

    private void updateDebugLog(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                debugLogs.append(message).append("\n");
                if (debugTextView != null) {
                    debugTextView.setText(debugLogs.toString());
                }
            }
        });
    }

    private void throttleJs(final String js) {
        long now = System.currentTimeMillis();
        long diff = now - lastJsUpdate;
        if (diff < JS_THROTTLE) {
            final String finalJs = js;
            webView.postDelayed(new Runnable() {
                @Override public void run() { throttleJs(finalJs); }
            }, JS_THROTTLE - diff + 5); // Небольшой запас 5мс
            return;
        }
        lastJsUpdate = now;
        webView.loadUrl(js);
    }

    private BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (webView == null) return;
            if (intent.hasExtra("phrase")) {
                String phrase = intent.getStringExtra("phrase");
                final String p = phrase.replace("'", "\\'");
                webView.post(new Runnable() {
                    @Override public void run() { throttleJs("javascript:updatePhrase('" + p + "')"); }
                });
            }
            webView.post(new Runnable() {
                @Override public void run() { throttleJs("javascript:updateOverlayStatus(" + isServiceRunning() + ")"); }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showConsentIfNeeded();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
        }

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setDomStorageEnabled(true);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new DianaJSBridge(), "Android");
        webView.loadUrl("file:///android_asset/index.html");
        setContentView(webView);

        webView.setBackgroundColor(android.graphics.Color.parseColor("#020810"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        registerReceiver(updateReceiver, new IntentFilter("DIANA_UI_UPDATE"));
    }

    private void showConsentIfNeeded() {
        if (getSharedPreferences("DianaPrefs", MODE_PRIVATE).getBoolean("consent_given", false)) return;

        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(60, 60, 60, 40);
        root.setBackgroundColor(android.graphics.Color.parseColor("#040D1A"));

        android.widget.TextView title = new android.widget.TextView(this);
        title.setText("D.I.A.N.A");
        title.setTextColor(android.graphics.Color.parseColor("#4A7CFF"));
        title.setTextSize(28);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams tlp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        tlp.bottomMargin = 8;
        root.addView(title, tlp);

        android.widget.TextView sub = new android.widget.TextView(this);
        sub.setText("ADAPTIVE NEURAL ASSISTANT");
        sub.setTextColor(android.graphics.Color.parseColor("#1A3A7A"));
        sub.setTextSize(10);
        sub.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams slp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        slp.bottomMargin = 32;
        root.addView(sub, slp);

        android.widget.TextView msg = new android.widget.TextView(this);
        msg.setText("// СОГЛАШЕНИЕ\n\nДиана собирает данные о поведении локально на устройстве для персонализации. Данные не передаются третьим лицам.\n\nПри наличии API ключа — анонимная статистика отправляется на серверы Groq.\n\nПродолжая вы подтверждаете что вам исполнилось 13 лет.");
        msg.setTextColor(android.graphics.Color.parseColor("#4A6A9A"));
        msg.setTextSize(13);
        msg.setLineSpacing(4, 1);
        android.widget.LinearLayout.LayoutParams mlp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        mlp.bottomMargin = 40;
        root.addView(msg, mlp);

        android.widget.LinearLayout btnRow = new android.widget.LinearLayout(this);
        btnRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);

        android.widget.Button btnDecline = new android.widget.Button(this);
        btnDecline.setText("ОТКАЗ");
        btnDecline.setTextColor(android.graphics.Color.parseColor("#CC2222"));
        btnDecline.setTextSize(11);
        android.graphics.drawable.GradientDrawable bgD = new android.graphics.drawable.GradientDrawable();
        bgD.setColor(android.graphics.Color.parseColor("#040D1A"));
        bgD.setCornerRadius(6f);
        bgD.setStroke(1, android.graphics.Color.parseColor("#441111"));
        btnDecline.setBackground(bgD);
        android.widget.LinearLayout.LayoutParams dlp = new android.widget.LinearLayout.LayoutParams(0, 120, 1f);
        dlp.rightMargin = 12;
        btnRow.addView(btnDecline, dlp);

        android.widget.Button btnAccept = new android.widget.Button(this);
        btnAccept.setText("ПРИНЯТЬ");
        btnAccept.setTextColor(android.graphics.Color.parseColor("#4A9FFF"));
        btnAccept.setTextSize(11);
        btnAccept.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.graphics.drawable.GradientDrawable bgA = new android.graphics.drawable.GradientDrawable();
        bgA.setColor(android.graphics.Color.parseColor("#050F1F"));
        bgA.setCornerRadius(6f);
        bgA.setStroke(1, android.graphics.Color.parseColor("#1A4FCC"));
        btnAccept.setBackground(bgA);
        android.widget.LinearLayout.LayoutParams alp = new android.widget.LinearLayout.LayoutParams(0, 120, 2f);
        btnRow.addView(btnAccept, alp);

        root.addView(btnRow);

        final android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(false)
            .create();
        
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor("#040D1A")));
        }

        final android.app.Activity self = this;
        btnDecline.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) {
                dialog.dismiss();
                self.finish();
            }
        });

        btnAccept.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) {
                getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putBoolean("consent_given", true).apply();
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUI();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(updateReceiver);
    }

    private void updateUI() {
        if (webView != null) {
            webView.post(new Runnable() {
                @Override
                public void run() {
                    webView.loadUrl("javascript:updateOverlayStatus(" + isServiceRunning() + ")");
                }
            });
        }
    }

    private boolean isServiceRunning() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (MainService.class.getName().equals(service.service.getClassName())) return true;
        }
        return false;
    }

    public class DianaJSBridge {
        @JavascriptInterface
        public void openSettings() {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        }

        @JavascriptInterface
        public void setCharacterSize(final int size) {
            getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putInt("char_size", size).apply();
            Intent intent = new Intent("DIANA_UI_UPDATE");
            intent.putExtra("char_size", size);
            sendBroadcast(intent);
        }

        @JavascriptInterface
        public void forceSleep() {
            Intent intent = new Intent(MainActivity.this, MainService.class);
            intent.setAction("FORCE_SLEEP");
            startService(intent);
        }

        @JavascriptInterface
        public void setCharacterColor(final String color) {
            getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putString("char_color", color).apply();
            Intent intent = new Intent("DIANA_UI_UPDATE");
            intent.putExtra("char_color", color);
            sendBroadcast(intent);
        }

        @JavascriptInterface
        public void setBubbleSize(final int size) {
            getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putInt("bubble_size", size).apply();
            Intent intent = new Intent("DIANA_UI_UPDATE");
            intent.putExtra("bubble_size", size);
            sendBroadcast(intent);
        }

        @JavascriptInterface
        public void selectCharacter(final String charId) {
            getSharedPreferences("DianaPrefs", MODE_PRIVATE).edit().putString("active_character", charId).apply();
        }

        @JavascriptInterface
        public void toggleService() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isServiceRunning()) {
                        stopService(new Intent(MainActivity.this, MainService.class));
                    } else {
                        startDianaService();
                    }
                    updateUI();
                }
            });
        }

        @JavascriptInterface
        public void updatePhrases() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    showDebugDialog();
                    updateDebugLog("Starting phrase generation...");
                    MemoryManager memory = MemoryManager.getInstance(MainActivity.this);
                    String ctx = memory.getContextForGroq();
                    GeminiClient client = GeminiClient.getInstance(MainActivity.this);
                    client.setDebugLogger(new GeminiClient.DebugLogger() {
                        @Override
                        public void onLog(String message) {
                            updateDebugLog(message);
                        }
                    });
                    client.updateAllDynamicPhrases(ctx, new GeminiClient.GeminiCallback() {
                        @Override
                        public void onResponse(String text) {
                            updateDebugLog("Success: " + text);
                            PhraseManager.getInstance(MainActivity.this).loadPhrases();
                            Toast.makeText(MainActivity.this, "Фразы обновлены", Toast.LENGTH_SHORT).show();
                        }
                        @Override
                        public void onError(String error) {
                            updateDebugLog("Error: " + error);
                            Toast.makeText(MainActivity.this, "Ошибка: " + error, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            });
        }

        @JavascriptInterface
        public void updateSystemStats(final String ram, final String temp, final String disk, final String mood) {
            if (webView != null) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        webView.loadUrl("javascript:updateSysStats('" + ram + "','" + temp + "','" + disk + "','" + mood + "')");
                    }
                });
            }
        }
    }

    private void startDianaService() {
        String key = GeminiClient.getInstance(this).getApiKey();
        if (key.isEmpty()) {
            Toast.makeText(this, "Настройте API ключ", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        Intent intent = new Intent(this, MainService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent);
        else startService(intent);
        updateUI();
    }
}
