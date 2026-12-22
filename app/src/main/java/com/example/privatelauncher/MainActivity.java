package com.example.privatelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.security.GeneralSecurityException;

public class MainActivity extends Activity {
    private static final String HIDDEN_APPS = "hidden_apps";
    private static final String APP_PREFERENCES = "launcher";
    private final android.os.Handler handler = new android.os.Handler();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (PinStore.hasPin(this)) {
            showHome();
        } else {
            showPinSetup();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (PinStore.hasPin(this)) {
            showHome();
        }
    }

    private void showPinSetup() {
        TextView message = new TextView(this);
        message.setText("Setting up your launcher…");
        message.setGravity(Gravity.CENTER);
        setContentView(message);

        EditText first = pinField("Choose a 6-digit PIN");
        EditText second = pinField("Confirm the PIN");
        LinearLayout form = column();
        form.addView(first);
        form.addView(second);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Create your private-area PIN")
                .setView(form)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (d, which) -> finish())
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String pin = first.getText().toString();
                    if (!pin.matches("\\d{6,}")) {
                        first.setError("Use at least 6 digits");
                        return;
                    }
                    if (!pin.equals(second.getText().toString())) {
                        second.setError("PINs do not match");
                        return;
                    }
                    Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                    save.setEnabled(false);
                    char[] value = pin.toCharArray();
                    new Thread(() -> {
                        try {
                            PinStore.setPin(this, value);
                            handler.post(() -> {
                                dialog.dismiss();
                                showHome();
                            });
                        } catch (GeneralSecurityException error) {
                            handler.post(() -> {
                                save.setEnabled(true);
                                Toast.makeText(this, "Could not save PIN", Toast.LENGTH_LONG).show();
                            });
                        } finally {
                            java.util.Arrays.fill(value, '\0');
                        }
                    }).start();
                }));
        dialog.show();
    }

    private EditText pinField(String hint) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return input;
    }

    private void showHome() {
        LinearLayout page = column();
        TextView title = new TextView(this);
        title.setText("Private Launcher");
        title.setTextSize(24);
        title.setPadding(16, 20, 16, 8);
        page.addView(title);

        Button calculator = new Button(this);
        calculator.setText("Calculator");
        calculator.setOnClickListener(view ->
                startActivity(new Intent(this, CalculatorActivity.class)));
        page.addView(calculator);

        Button settings = new Button(this);
        settings.setText("Settings");
        settings.setOnClickListener(view ->
                startActivity(new Intent(this, SettingsActivity.class)));
        page.addView(settings);

        TextView appsTitle = new TextView(this);
        appsTitle.setText("Apps");
        appsTitle.setTextSize(18);
        appsTitle.setPadding(16, 8, 16, 4);
        page.addView(appsTitle);

        ScrollView scroll = new ScrollView(this);
        LinearLayout apps = column();
        Set<String> hidden = getHiddenApps(this);
        for (ResolveInfo app : launcherApps(this)) {
            String packageName = app.activityInfo.packageName;
            if (hidden.contains(packageName)) {
                continue;
            }
            Button open = new Button(this);
            open.setText(app.loadLabel(getPackageManager()));
            open.setOnClickListener(view -> launchApp(packageName));
            apps.addView(open);
        }
        scroll.addView(apps);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        applySystemBarInsets(page);
        setContentView(page);
    }

    private void launchApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch != null) {
            startActivity(launch);
        } else {
            Toast.makeText(this, "This app cannot be launched", Toast.LENGTH_SHORT).show();
        }
    }

    static List<ResolveInfo> launcherApps(Activity activity) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(
                activity.getPackageManager().queryIntentActivities(query, 0));
        apps.removeIf(app -> app.activityInfo.packageName.equals(activity.getPackageName()));
        Collections.sort(apps, (left, right) -> left.loadLabel(activity.getPackageManager())
                .toString().compareToIgnoreCase(right.loadLabel(activity.getPackageManager()).toString()));
        return apps;
    }

    static Set<String> getHiddenApps(Activity activity) {
        return new HashSet<>(activity.getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .getStringSet(HIDDEN_APPS, Collections.emptySet()));
    }

    static void setHidden(Activity activity, String packageName, boolean hidden) {
        Set<String> apps = getHiddenApps(activity);
        if (hidden) {
            apps.add(packageName);
        } else {
            apps.remove(packageName);
        }
        activity.getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .edit().putStringSet(HIDDEN_APPS, apps).apply();
    }

    static void applySystemBarInsets(View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            int left = view.getPaddingLeft();
            int top = view.getPaddingTop();
            int right = view.getPaddingRight();
            int bottom = view.getPaddingBottom();
            view.setOnApplyWindowInsetsListener((target, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                target.setPadding(left + bars.left, top + bars.top,
                        right + bars.right, bottom + bars.bottom);
                return insets;
            });
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
}
