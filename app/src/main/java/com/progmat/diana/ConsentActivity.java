package com.progmat.diana;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;

public class ConsentActivity extends Activity {

    private static final String PREFS = "DianaPrefs";
    private static final String KEY_CONSENT = "consent_given";

    private CheckBox cbData;
    private CheckBox cbOverlay;
    private CheckBox cbAge;
    private Button btnAccept;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#040D1A"));

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 80, 48, 48);

        TextView title = new TextView(this);
        title.setText("D.I.A.N.A");
        title.setTextColor(Color.parseColor("#4A7CFF"));
        title.setTextSize(32);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.bottomMargin = 48;
        root.addView(title, titleParams);

        TextView consent = new TextView(this);
        consent.setText("Диана собирает данные о поведении локально на устройстве для персонализации. Данные не передаются третьим лицам. При наличии API ключа — анонимная статистика отправляется на серверы Groq.");
        consent.setTextColor(Color.parseColor("#4A6A9A"));
        consent.setTextSize(12);
        LinearLayout.LayoutParams consentParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        consentParams.bottomMargin = 32;
        root.addView(consent, consentParams);

        cbData = new CheckBox(this);
        cbData.setText("Я понимаю что приложение собирает данные локально");
        cbData.setTextColor(Color.parseColor("#4A6A9A"));
        cbData.setTextSize(12);

        cbOverlay = new CheckBox(this);
        cbOverlay.setText("Я разрешаю отображение поверх других приложений");
        cbOverlay.setTextColor(Color.parseColor("#4A6A9A"));
        cbOverlay.setTextSize(12);

        cbAge = new CheckBox(this);
        cbAge.setText("Мне исполнилось 13 лет");
        cbAge.setTextColor(Color.parseColor("#4A6A9A"));
        cbAge.setTextSize(12);

        LinearLayout.LayoutParams cbParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbParams.bottomMargin = 16;
        root.addView(cbData, cbParams);
        root.addView(cbOverlay, cbParams);
        root.addView(cbAge, cbParams);

        btnAccept = new Button(this);
        btnAccept.setText("ПРИНЯТЬ И ПРОДОЛЖИТЬ");
        btnAccept.setTextColor(Color.parseColor("#4A9FFF"));
        btnAccept.setEnabled(false);
        btnAccept.setAlpha(0.4f);

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 140);
        btnParams.topMargin = 24;
        root.addView(btnAccept, btnParams);

        scroll.addView(root);
        setContentView(scroll);

        final View.OnClickListener checkListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean allChecked = cbData.isChecked() && cbOverlay.isChecked() && cbAge.isChecked();
                btnAccept.setEnabled(allChecked);
                btnAccept.setAlpha(allChecked ? 1.0f : 0.4f);
            }
        };
        cbData.setOnClickListener(checkListener);
        cbOverlay.setOnClickListener(checkListener);
        cbAge.setOnClickListener(checkListener);

        btnAccept.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_CONSENT, true).apply();
                startActivity(new Intent(ConsentActivity.this, MainActivity.class));
                finish();
            }
        });
    }
}