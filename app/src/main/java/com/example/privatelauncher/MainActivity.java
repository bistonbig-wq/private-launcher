package com.example.privatelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.security.GeneralSecurityException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final String HIDDEN_APPS = "hidden_apps";
    private static final String APP_PREFERENCES = "launcher";
    private static final String APP_LOCK_PREFERENCES = "app_lock";
    private static final String LOCKED_APPS = "locked_apps";
    private static final int REQUEST_WALLPAPER = 7;

    private static final int[] PRESET_COLORS = {
            0xFF0F2027, 0xFF1A1A2E, 0xFF232526, 0xFF3A1C71,
            0xFF134E5E, 0xFF41295A, 0xFF000000, 0xFFF5F5F5
    };
    private static final String[] PRESET_NAMES = {
            "Ocean", "Midnight", "Charcoal", "Purple",
            "Teal", "Plum", "Black", "White"
    };

    private final Handler handler = new Handler();
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 30_000);
        }
    };

    private android.content.SharedPreferences preferences;
    private ImageView background;
    private GridView appGrid;
    private TextView clock;
    private TextView date;
    private List<ResolveInfo> apps = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("ui", MODE_PRIVATE);
        if (PinStore.hasPin(this)) {
            showHome();
        } else {
            showPinSetup();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (preferences != null && PinStore.hasPin(this)) {
            showHome();
        }
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(clockTick);
        super.onPause();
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
        FrameLayout root = new FrameLayout(this);
        background = new ImageView(this);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = column();
        content.setPadding(dp(24), dp(44), dp(24), dp(20));
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        clock = new TextView(this);
        clock.setTextSize(42);
        clock.setGravity(Gravity.CENTER);
        content.addView(clock);

        date = new TextView(this);
        date.setGravity(Gravity.CENTER);
        date.setTextSize(15);
        content.addView(date);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(0, dp(18), 0, dp(12));
        actions.addView(actionButton("Settings", view -> showSettings()), weightedButtonParams());
        actions.addView(actionButton("Wallpaper", view -> pickWallpaper()), weightedButtonParams());
        actions.addView(actionButton("Calculator", view ->
                startActivity(new Intent(this, CalculatorActivity.class))), weightedButtonParams());
        content.addView(actions);

        appGrid = new GridView(this);
        appGrid.setSelector(android.R.color.transparent);
        appGrid.setVerticalSpacing(dp(4));
        appGrid.setHorizontalSpacing(dp(4));
        appGrid.setOnItemClickListener((parent, view, position, id) ->
                launchApp(apps.get(position).activityInfo.packageName));
        content.addView(appGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        root.setOnLongClickListener(view -> {
            showSettings();
            return true;
        });
        applySystemBarInsets(content);
        setContentView(root);
        loadApps();
        applyAppearance();
    }

    private LinearLayout.LayoutParams weightedButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.setMargins(dp(3), 0, dp(3), 0);
        return params;
    }

    private Button actionButton(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(12);
        button.setAllCaps(false);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0x99000000);
        shape.setCornerRadius(dp(28));
        button.setBackground(shape);
        button.setTextColor(Color.WHITE);
        button.setOnClickListener(listener);
        return button;
    }

    private void loadApps() {
        Set<String> hidden = getHiddenApps(this);
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> available = getPackageManager().queryIntentActivities(query, 0);
        apps = new ArrayList<>();
        for (ResolveInfo app : available) {
            String packageName = app.activityInfo.packageName;
            if (!packageName.equals(getPackageName()) && !hidden.contains(packageName)) {
                apps.add(app);
            }
        }
        Collections.sort(apps, (left, right) -> left.loadLabel(getPackageManager()).toString()
                .compareToIgnoreCase(right.loadLabel(getPackageManager()).toString()));
        appGrid.setNumColumns(clamp(preferences.getInt("cols", 4), 3, 5));
        appGrid.setAdapter(new AppAdapter());
    }

    private void launchApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) {
            Toast.makeText(this, "This app cannot be launched", Toast.LENGTH_SHORT).show();
            return;
        }
        if (getLockedApps().contains(packageName)) {
            if (!PinStore.hasAppLockPin(this)) {
                showAppLockPinDialog(false);
                return;
            }
            showAccessDenied(packageName, launch);
            return;
        }
        startActivity(launch);
    }

    private Set<String> getLockedApps() {
        return new HashSet<>(getSharedPreferences(APP_LOCK_PREFERENCES, MODE_PRIVATE)
                .getStringSet(LOCKED_APPS, Collections.emptySet()));
    }

    private void showAccessDenied(String packageName, Intent launch) {
        getWindow().setSoftInputMode(0x10);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = column();
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(28), dp(52), dp(28), dp(32));
        scroll.addView(page);
        scroll.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFDCEBFA, Color.WHITE, 0xFFCFE3F7}));

        TextView lockIcon = new TextView(this);
        lockIcon.setText("🔒🚫");
        lockIcon.setTextSize(68);
        lockIcon.setGravity(Gravity.CENTER);
        page.addView(lockIcon);

        TextView title = new TextView(this);
        title.setText("Access Denied");
        title.setTextSize(30);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(0xFF0A1931);
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        TextView message = new TextView(this);
        message.setText("You do not have permission to access this app or setting.");
        message.setTextSize(16);
        message.setTextColor(0xFF334155);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(12), 0, dp(24));
        page.addView(message);

        EditText pinInput = new EditText(this);
        pinInput.setHint("Write your request…");
        pinInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE);
        pinInput.setVisibility(View.GONE);
        pinInput.setBackgroundColor(Color.WHITE);
        pinInput.setPadding(dp(18), dp(16), dp(18), dp(16));
        page.addView(pinInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button send = new Button(this);
        send.setText("Send");
        send.setAllCaps(false);
        send.setTextColor(Color.WHITE);
        send.setBackground(tintedButton(0xFF1565D8));
        send.setVisibility(View.GONE);
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendParams.setMargins(0, dp(16), 0, 0);
        page.addView(send, sendParams);

        TextView reviewed = new TextView(this);
        reviewed.setText("✓  Your request will be reviewed.");
        reviewed.setTextSize(16);
        reviewed.setTextColor(0xFF1565D8);
        reviewed.setGravity(Gravity.CENTER);
        reviewed.setPadding(0, dp(20), 0, 0);
        reviewed.setVisibility(View.GONE);
        page.addView(reviewed);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        Button request = new Button(this);
        request.setText("➤  Request Access");
        request.setAllCaps(false);
        request.setTextColor(Color.WHITE);
        request.setBackground(tintedButton(0xFF1565D8));
        Button back = new Button(this);
        back.setText("Go Back");
        back.setAllCaps(false);
        back.setTextColor(0xFF0A1931);
        GradientDrawable backBackground = tintedButton(Color.WHITE);
        backBackground.setStroke(dp(1), 0xFFB6C6D9);
        back.setBackground(backBackground);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        actionParams.setMargins(dp(4), dp(18), dp(4), 0);
        actions.addView(request, actionParams);
        actions.addView(back, actionParams);
        page.addView(actions);

        request.setOnClickListener(view -> {
            request.setVisibility(View.GONE);
            pinInput.setVisibility(View.VISIBLE);
            send.setVisibility(View.VISIBLE);
            reviewed.setVisibility(View.GONE);
            pinInput.requestFocus();
            pinInput.setFocusableInTouchMode(true);
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                pinInput.postDelayed(() -> keyboard.showSoftInput(pinInput,
                        android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT), 150);
            }
        });
        send.setOnClickListener(view ->
                verifyAccessRequest(packageName, launch, pinInput, send, reviewed));
        back.setOnClickListener(view -> showHome());

        setContentView(scroll);
    }

    private void verifyAccessRequest(String packageName, Intent launch,
                                     EditText pinInput, Button unlock, TextView reviewed) {
        char[] pin = pinInput.getText().toString().toCharArray();
        unlock.setEnabled(false);
        new Thread(() -> {
            boolean valid;
            try {
                valid = PinStore.verifyAppLockPin(this, pin);
            } catch (GeneralSecurityException error) {
                handler.post(() -> {
                    if (!isFinishing()) {
                        unlock.setEnabled(true);
                        Toast.makeText(this, "Could not verify the app-lock PIN",
                                Toast.LENGTH_LONG).show();
                    }
                });
                return;
            } finally {
                java.util.Arrays.fill(pin, '\0');
            }

            handler.post(() -> {
                if (isFinishing()) {
                    return;
                }
                if (valid && getLockedApps().contains(packageName)) {
                    startActivity(launch);
                } else {
                    unlock.setEnabled(true);
                    pinInput.setText("");
                    reviewed.setVisibility(View.VISIBLE);
                    android.view.inputmethod.InputMethodManager keyboard =
                            (android.view.inputmethod.InputMethodManager)
                                    getSystemService(INPUT_METHOD_SERVICE);
                    if (keyboard != null) {
                        keyboard.hideSoftInputFromWindow(pinInput.getWindowToken(), 0);
                    }
                }
            });
        }).start();
    }

    private GradientDrawable tintedButton(int color) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(24));
        return background;
    }

    private void showAppLockVerificationDialog(String title, Runnable onUnlock) {
        EditText pinInput = appLockPasswordField();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(pinInput)
                .setPositiveButton("Unlock", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    char[] pin = pinInput.getText().toString().toCharArray();
                    Button open = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                    open.setEnabled(false);
                    new Thread(() -> {
                        boolean valid = false;
                        try {
                            valid = PinStore.verifyAppLockPin(this, pin);
                        } catch (GeneralSecurityException error) {
                            handler.post(() -> {
                                if (dialog.isShowing()) {
                                    open.setEnabled(true);
                                    Toast.makeText(this, "Could not verify the app-lock PIN",
                                            Toast.LENGTH_LONG).show();
                                }
                            });
                            return;
                        } finally {
                            java.util.Arrays.fill(pin, '\0');
                        }
                        boolean matches = valid;
                        handler.post(() -> {
                            if (!dialog.isShowing()) {
                                return;
                            }
                            if (matches) {
                                dialog.dismiss();
                                onUnlock.run();
                            } else {
                                open.setEnabled(true);
                                pinInput.setError("Incorrect password");
                                pinInput.setText("");
                            }
                        });
                    }).start();
                }));
        dialog.show();
    }

    private EditText appLockPasswordField() {
        EditText input = new EditText(this);
        input.setHint("App-lock password");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return input;
    }

    private String getAppLabel(String packageName) {
        for (ResolveInfo app : apps) {
            if (app.activityInfo.packageName.equals(packageName)) {
                return app.loadLabel(getPackageManager()).toString();
            }
        }
        return packageName;
    }

    private void chooseLockedApps() {
        if (!PinStore.hasAppLockPin(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Set an app-lock password first")
                    .setMessage("Create an app-lock password before choosing which apps to lock.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Set password", (dialog, which) -> showAppLockPinDialog(false))
                    .show();
            return;
        }

        showAppLockVerificationDialog("Unlock app-lock settings", this::showLockedAppsChooser);
    }

    private void showLockedAppsChooser() {
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        Set<String> locked = getLockedApps();
        for (int i = 0; i < apps.size(); i++) {
            ResolveInfo app = apps.get(i);
            labels[i] = app.loadLabel(getPackageManager()).toString();
            checked[i] = locked.contains(app.activityInfo.packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Apps requiring a PIN")
                .setMultiChoiceItems(labels, checked, (dialog, index, isChecked) ->
                        checked[index] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    Set<String> selected = new HashSet<>();
                    for (int i = 0; i < apps.size(); i++) {
                        if (checked[i]) {
                            selected.add(apps.get(i).activityInfo.packageName);
                        }
                    }
                    getSharedPreferences(APP_LOCK_PREFERENCES, MODE_PRIVATE).edit()
                            .putStringSet(LOCKED_APPS, selected).apply();
                    Toast.makeText(this, "App locks saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAppLockPinDialog(boolean changingExistingPin) {
        LinearLayout fields = column();
        EditText oldPin = null;
        if (changingExistingPin) {
            oldPin = appLockPasswordField();
            oldPin.setHint("Current app-lock password");
            fields.addView(oldPin);
        }
        EditText newPin = appLockPasswordField();
        newPin.setHint("New password (6+ characters)");
        EditText confirmPin = appLockPasswordField();
        confirmPin.setHint("Confirm new password");
        fields.addView(newPin);
        fields.addView(confirmPin);

        EditText currentPinField = oldPin;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(changingExistingPin
                        ? "Change app-lock password" : "Set app-lock password")
                .setView(fields)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String value = newPin.getText().toString();
                    if (value.length() < 6) {
                        newPin.setError("Use at least 6 characters");
                        return;
                    }
                    if (!value.equals(confirmPin.getText().toString())) {
                        confirmPin.setError("Passwords do not match");
                        return;
                    }
                    char[] newValue = value.toCharArray();
                    char[] oldValue = currentPinField == null
                            ? null : currentPinField.getText().toString().toCharArray();
                    Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                    save.setEnabled(false);
                    new Thread(() -> {
                        boolean saved = false;
                        boolean oldPinMatches = !changingExistingPin;
                        Exception failure = null;
                        try {
                            if (changingExistingPin) {
                                oldPinMatches = PinStore.verifyAppLockPin(this, oldValue);
                            }
                            if (oldPinMatches) {
                                PinStore.setAppLockPin(this, newValue);
                                saved = true;
                            }
                        } catch (GeneralSecurityException error) {
                            failure = error;
                        } finally {
                            java.util.Arrays.fill(newValue, '\0');
                            if (oldValue != null) {
                                java.util.Arrays.fill(oldValue, '\0');
                            }
                        }
                        boolean success = saved;
                        boolean verified = oldPinMatches;
                        Exception error = failure;
                        handler.post(() -> {
                            if (!dialog.isShowing()) {
                                return;
                            }
                            if (success) {
                                dialog.dismiss();
                                Toast.makeText(this, "App-lock password saved", Toast.LENGTH_LONG).show();
                            } else {
                                save.setEnabled(true);
                                if (error != null) {
                                    Toast.makeText(this, "Could not save app-lock PIN",
                                            Toast.LENGTH_LONG).show();
                                } else if (!verified) {
                                    currentPinField.setError("Incorrect current password");
                                }
                            }
                        });
                    }).start();
                }));
        dialog.show();
    }

    private void updateClock() {
        if (clock == null || date == null) {
            return;
        }
        Date now = new Date();
        clock.setText(new SimpleDateFormat("h:mm", Locale.US).format(now));
        date.setText(new SimpleDateFormat("EEEE, MMM d", Locale.US).format(now));
    }

    private void applyAppearance() {
        if (background == null || clock == null || date == null || appGrid == null) {
            return;
        }
        int color = preferences.getInt("color", PRESET_COLORS[1]);
        String wallpaper = preferences.getString("wall", null);
        if (wallpaper != null) {
            try {
                background.setImageURI(Uri.parse(wallpaper));
                if (background.getDrawable() == null) {
                    throw new IllegalStateException("Wallpaper image could not be loaded");
                }
            } catch (RuntimeException error) {
                preferences.edit().remove("wall").apply();
                background.setImageDrawable(null);
                background.setBackgroundColor(color);
            }
        } else {
            GradientDrawable gradient = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, new int[]{color, Color.BLACK});
            background.setImageDrawable(gradient);
        }
        int dim = clamp(preferences.getInt("dim", 70), 0, 180);
        background.setColorFilter(Color.argb(dim, 0, 0, 0), PorterDuff.Mode.SRC_OVER);

        int textColor = preferences.getBoolean("darkText", false) ? Color.BLACK : Color.WHITE;
        clock.setTextColor(textColor);
        date.setTextColor(textColor);
        updateClock();
        appGrid.setNumColumns(clamp(preferences.getInt("cols", 4), 3, 5));
        if (appGrid.getAdapter() != null) {
            ((BaseAdapter) appGrid.getAdapter()).notifyDataSetChanged();
        }
    }

    private void pickWallpaper() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.setType("image/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(picker, REQUEST_WALLPAPER);
        } catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(this, "No image picker is available", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_WALLPAPER && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                preferences.edit().putString("wall", uri.toString()).apply();
                applyAppearance();
            } catch (SecurityException error) {
                Toast.makeText(this, "Could not keep access to that image", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showSettings() {
        LinearLayout options = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(options);

        options.addView(sectionLabel("Wallpaper color"));
        for (int i = 0; i < PRESET_COLORS.length; i++) {
            final int color = PRESET_COLORS[i];
            Button preset = new Button(this);
            preset.setText(PRESET_NAMES[i]);
            preset.setOnClickListener(view -> {
                preferences.edit().remove("wall").putInt("color", color).apply();
                applyAppearance();
            });
            options.addView(preset);
        }

        Button gallery = new Button(this);
        gallery.setText("Choose from gallery…");
        gallery.setOnClickListener(view -> pickWallpaper());
        options.addView(gallery);

        options.addView(sectionLabel("Dim wallpaper"));
        options.addView(seekBar(180, preferences.getInt("dim", 70), progress -> {
            preferences.edit().putInt("dim", progress).apply();
            applyAppearance();
        }));

        options.addView(sectionLabel("Icon size"));
        options.addView(seekBar(96, preferences.getInt("icon", 72) - 48, progress -> {
            preferences.edit().putInt("icon", progress + 48).apply();
            if (appGrid.getAdapter() != null) {
                ((BaseAdapter) appGrid.getAdapter()).notifyDataSetChanged();
            }
        }));

        options.addView(sectionLabel("Columns (3-5)"));
        options.addView(seekBar(2, clamp(preferences.getInt("cols", 4), 3, 5) - 3, progress -> {
            preferences.edit().putInt("cols", progress + 3).apply();
            appGrid.setNumColumns(progress + 3);
        }));

        CheckBox labels = new CheckBox(this);
        labels.setText("Show app names");
        labels.setChecked(preferences.getBoolean("labels", true));
        labels.setOnCheckedChangeListener((view, checked) -> {
            preferences.edit().putBoolean("labels", checked).apply();
            if (appGrid.getAdapter() != null) {
                ((BaseAdapter) appGrid.getAdapter()).notifyDataSetChanged();
            }
        });
        options.addView(labels);

        CheckBox darkText = new CheckBox(this);
        darkText.setText("Dark text");
        darkText.setChecked(preferences.getBoolean("darkText", false));
        darkText.setOnCheckedChangeListener((view, checked) -> {
            preferences.edit().putBoolean("darkText", checked).apply();
            applyAppearance();
        });
        options.addView(darkText);

        options.addView(sectionLabel("App lock"));
        Button appLockPin = new Button(this);
        appLockPin.setText(PinStore.hasAppLockPin(this)
                ? "Change app-lock password" : "Set app-lock password");
        appLockPin.setOnClickListener(view ->
                showAppLockPinDialog(PinStore.hasAppLockPin(this)));
        options.addView(appLockPin);

        Button lockedApps = new Button(this);
        lockedApps.setText("Choose locked apps…");
        lockedApps.setOnClickListener(view -> chooseLockedApps());
        options.addView(lockedApps);

        Button privateApps = new Button(this);
        privateApps.setText("Private apps (PIN)");
        privateApps.setOnClickListener(view ->
                startActivity(new Intent(this, CalculatorActivity.class)));
        options.addView(privateApps);

        Button updates = new Button(this);
        updates.setText("Check for updates");
        updates.setOnClickListener(view -> startActivity(new Intent(this, SettingsActivity.class)));
        options.addView(updates);

        Button systemSettings = new Button(this);
        systemSettings.setText("Android Settings");
        systemSettings.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (android.content.ActivityNotFoundException error) {
                Toast.makeText(this, "Android Settings could not be opened", Toast.LENGTH_LONG).show();
            }
        });
        options.addView(systemSettings);

        new AlertDialog.Builder(this)
                .setTitle("Launcher Settings")
                .setView(scroll)
                .setPositiveButton("Done", (dialog, which) -> applyAppearance())
                .show();
    }

    private TextView sectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setPadding(0, dp(20), 0, dp(4));
        label.setTextSize(16);
        return label;
    }

    private SeekBar seekBar(int max, int value, ProgressListener listener) {
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max);
        seekBar.setProgress(clamp(value, 0, max));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                listener.onProgressChanged(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        return seekBar;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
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

    private interface ProgressListener {
        void onProgressChanged(int progress);
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout cell = column();
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(8), dp(14), dp(8), dp(14));

            ResolveInfo app = apps.get(position);
            ImageView icon = new ImageView(MainActivity.this);
            int iconSize = dp(clamp(preferences.getInt("icon", 72), 48, 144));
            icon.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
            icon.setImageDrawable(app.loadIcon(getPackageManager()));
            cell.addView(icon);

            if (preferences.getBoolean("labels", true)) {
                TextView label = new TextView(MainActivity.this);
                label.setText(app.loadLabel(getPackageManager()));
                label.setGravity(Gravity.CENTER);
                label.setTextSize(12);
                label.setMaxLines(1);
                label.setTextColor(preferences.getBoolean("darkText", false)
                        ? Color.BLACK : Color.WHITE);
                label.setShadowLayer(dp(6), 0, dp(2), Color.BLACK);
                cell.addView(label);
            }
            return cell;
        }
    }
}
