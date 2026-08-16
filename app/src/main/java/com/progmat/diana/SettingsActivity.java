package com.progmat.diana;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

public class SettingsActivity extends Activity {

    private static final String PREFS_NAME = "DianaPrefs";
    private EditText editApiKey;
    private EditText editOperatorName;
    private EditText editOperatorProfile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
            getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
        }

        setContentView(R.layout.activity_settings);

        editApiKey = (EditText) findViewById(R.id.edit_api_key);
        editOperatorName = (EditText) findViewById(R.id.edit_operator_name);
        editOperatorProfile = (EditText) findViewById(R.id.edit_operator_profile);

        Button btnGetKey = (Button) findViewById(R.id.btn_get_key);
        Button btnSave = (Button) findViewById(R.id.btn_save);
        Button btnStopService = (Button) findViewById(R.id.btn_stop_service);
        Button btnUpdatePhrases = (Button) findViewById(R.id.btn_update_phrases);

        loadSettings();

        btnGetKey.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"));
                startActivity(intent);
            }
        });

        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
            }
        });

        btnStopService.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopService(new Intent(SettingsActivity.this, MainService.class));
                Toast.makeText(SettingsActivity.this, "Диана отключена", Toast.LENGTH_LONG).show();
                finish();
            }
        });

        btnUpdatePhrases.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final Button btn = (Button) v;
                btn.setEnabled(false);
                btn.setText("ГЕНЕРАЦИЯ...");
                
                String context = MemoryManager.getInstance(SettingsActivity.this).getContextForGroq();
                GeminiClient.getInstance(SettingsActivity.this).updateAllDynamicPhrases(context, new GeminiClient.GeminiCallback() {
                    @Override
                    public void onResponse(String text) {
                        btn.setEnabled(true);
                        btn.setText("ОБНОВИТЬ ФРАЗЫ ДИАНЫ");
                        PhraseManager.getInstance(SettingsActivity.this).loadPhrases();
                        Toast.makeText(SettingsActivity.this, "Фразы обновлены", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String error) {
                        btn.setEnabled(true);
                        btn.setText("ОБНОВИТЬ ФРАЗЫ ДИАНЫ");
                        String msg;
                        if (error.equals("no_key")) msg = "Введите API ключ Groq";
                        else if (error.equals("busy")) msg = "Подождите, запрос выполняется";
                        else if (error.equals("cooldown")) msg = "Превышен лимит, подождите минуту";
                        else msg = "Ошибка: " + error;
                        Toast.makeText(SettingsActivity.this, msg, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void loadSettings() {
        editApiKey.setText(GeminiClient.getInstance(this).getApiKey());
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        editOperatorName.setText(prefs.getString("operator_name", ""));
        editOperatorProfile.setText(prefs.getString("operator_profile", ""));
    }

    private void saveSettings() {
        String rawKey = editApiKey.getText().toString().trim();
        String encryptedKey = GeminiClient.getInstance(this).encryptKey(rawKey);
        
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.putString("gemini_api_key_enc", encryptedKey);
        editor.putString("operator_name", editOperatorName.getText().toString().trim());
        editor.putString("operator_profile", editOperatorProfile.getText().toString().trim());
        editor.apply();
        Toast.makeText(this, "Конфигурация сохранена", Toast.LENGTH_SHORT).show();
        finish();
    }
}
