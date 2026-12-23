package com.example.privatelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.graphics.Insets;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String HIDDEN_APPS = "hidden_apps";
    private static final String APP_PREFERENCES = "launcher";

    SharedPreferences p;
    ImageView bg;
    GridView grid;
    TextView clock;
    List<ResolveInfo> apps = new ArrayList<>();

    int[] presets = {
            0xFF0F2027, 0xFF1A1A2E, 0xFF232526, 0xFF3A1C71,
            0xFF134E5E, 0xFF41295A, 0xFF000000, 0xFFF5F5F5
    };
    String[] names = {
            "Ocean", "Midnight", "Charcoal", "Purple",
            "Teal", "Plum", "Black", "White"
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = getSharedPreferences("ui", 0);

        FrameLayout root = new FrameLayout(this);
        bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bg, -1, -1);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(36, 70, 36, 30);
        root.addView(column, -1, -1);

        clock = new TextView(this);
        clock.setTextSize(42);
        clock.setGravity(Gravity.CENTER);
        column.addView(clock);

        TextView date = new TextView(this);
        date.setGravity(Gravity.CENTER);
        date.setTextSize(15);
        date.setText(new SimpleDateFormat("EEEE, MMM d", Locale.US).format(new Date()));
        column.addView(date);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, 25, 0, 20);
        row.addView(button("Settings", view -> settings()));
        row.addView(button("Wallpaper", view -> pickWallpaper()));
        column.addView(row);

        grid = new GridView(this);
        column.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(root);
        loadApps();
        apply(date);
        root.setOnLongClickListener(view -> {
            settings();
            return true;
        });
    }

    Button button(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0x55000000);
        shape.setCornerRadius(60);
        button.setBackground(shape);
        button.setTextColor(Color.WHITE);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(10, 0, 10, 0);
        button.setLayoutParams(params);
        return button;
    }

    void apply(TextView date) {
        String uri = p.getString("wall", null);
        int color = p.getInt("color", presets[1]);
        if (uri != null) {
            try {
                bg.setImageURI(Uri.parse(uri));
                if (bg.getDrawable() == null) {
                    throw new IllegalStateException("Wallpaper could not be loaded");
                }
            } catch (RuntimeException error) {
                p.edit().remove("wall").apply();
                bg.setImageDrawable(null);
                bg.setBackgroundColor(color);
            }
        } else {
            GradientDrawable gradient = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{color, Color.BLACK});
            bg.setImageDrawable(gradient);
        }
        bg.setColorFilter(Color.argb(p.getInt("dim", 70), 0, 0, 0),
                PorterDuff.Mode.SRC_OVER);
        int textColor = p.getBoolean("darkText", false) ? Color.BLACK : Color.WHITE;
        clock.setTextColor(textColor);
        date.setTextColor(textColor);
        clock.setText(new SimpleDateFormat("h:mm", Locale.US).format(new Date()));
        grid.setNumColumns(p.getInt("cols", 4));
        grid.setAdapter(new Adapter());
    }

    void loadApps() {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        apps = getPackageManager().queryIntentActivities(query, 0);
        Collections.sort(apps, (left, right) ->
                left.loadLabel(getPackageManager()).toString()
                        .compareToIgnoreCase(right.loadLabel(getPackageManager()).toString()));
    }

    class Adapter extends BaseAdapter {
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
            LinearLayout cell = new LinearLayout(MainActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(8, 22, 8, 22);

            ResolveInfo app = apps.get(position);
            ImageView icon = new ImageView(MainActivity.this);
            int size = p.getInt("icon", 150);
            icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            icon.setImageDrawable(app.loadIcon(getPackageManager()));
            cell.addView(icon);

            if (p.getBoolean("labels", true)) {
                TextView label = new TextView(MainActivity.this);
                label.setText(app.loadLabel(getPackageManager()));
                label.setGravity(Gravity.CENTER);
                label.setTextSize(12);
                label.setMaxLines(1);
                label.setTextColor(p.getBoolean("darkText", false)
                        ? Color.BLACK : Color.WHITE);
                label.setShadowLayer(6, 0, 2, Color.BLACK);
                cell.addView(label);
            }

            cell.setOnClickListener(view -> {
                Intent launch = getPackageManager()
                        .getLaunchIntentForPackage(app.activityInfo.packageName);
                if (launch != null) {
                    startActivity(launch);
                }
            });
            return cell;
        }
    }

    void pickWallpaper() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.setType("image/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(picker, 7);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 7 && result == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) {
                return;
            }
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
            }
            p.edit().putString("wall", uri.toString()).apply();
            recreate();
        }
    }

    void settings() {
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setPadding(50, 30, 50, 10);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(options);

        options.addView(label("Wallpaper color"));
        for (int i = 0; i < presets.length; i++) {
            final int color = presets[i];
            Button preset = new Button(this);
            preset.setText(names[i]);
            preset.setOnClickListener(view -> {
                p.edit().remove("wall").putInt("color", color).apply();
                recreate();
            });
            options.addView(preset);
        }

        Button gallery = new Button(this);
        gallery.setText("Choose from gallery…");
        gallery.setOnClickListener(view -> pickWallpaper());
        options.addView(gallery);

        options.addView(label("Dim wallpaper"));
        options.addView(seek(180, p.getInt("dim", 70), "dim"));
        options.addView(label("Icon size"));
        options.addView(seek(220, p.getInt("icon", 150) - 80, "iconOff"));
        options.addView(label("Columns (3-5)"));
        options.addView(seek(2, p.getInt("cols", 4) - 3, "colsOff"));

        CheckBox appNames = new CheckBox(this);
        appNames.setText("Show app names");
        appNames.setChecked(p.getBoolean("labels", true));
        appNames.setOnCheckedChangeListener((view, checked) ->
                p.edit().putBoolean("labels", checked).apply());
        options.addView(appNames);

        CheckBox darkText = new CheckBox(this);
        darkText.setText("Dark text");
        darkText.setChecked(p.getBoolean("darkText", false));
        darkText.setOnCheckedChangeListener((view, checked) ->
                p.edit().putBoolean("darkText", checked).apply());
        options.addView(darkText);

        Button checkUpdates = new Button(this);
        checkUpdates.setText("Check for updates");
        checkUpdates.setOnClickListener(view ->
                startActivity(new Intent(this, SettingsActivity.class)));
        options.addView(checkUpdates);

        Button systemSettings = new Button(this);
        systemSettings.setText("Android Settings");
        systemSettings.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_SETTINGS)));
        options.addView(systemSettings);

        new AlertDialog.Builder(this)
                .setTitle("Launcher Settings")
                .setView(scroll)
                .setPositiveButton("Done", (dialog, which) -> recreate())
                .show();
    }

    TextView label(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setPadding(0, 30, 0, 5);
        label.setTextSize(16);
        return label;
    }

    SeekBar seek(int max, int value, String key) {
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max);
        seekBar.setProgress(value);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (key.equals("dim")) {
                    p.edit().putInt("dim", progress).apply();
                } else if (key.equals("iconOff")) {
                    p.edit().putInt("icon", progress + 80).apply();
                } else if (key.equals("colsOff")) {
                    p.edit().putInt("cols", progress + 3).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        return seekBar;
    }

    static java.util.Set<String> getHiddenApps(Activity activity) {
        java.util.Set<String> hidden = activity
                .getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .getStringSet(HIDDEN_APPS, java.util.Collections.emptySet());
        return new java.util.HashSet<>(hidden);
    }

    static void setHidden(Activity activity, String packageName, boolean hidden) {
        java.util.Set<String> apps = getHiddenApps(activity);
        if (hidden) {
            apps.add(packageName);
        } else {
            apps.remove(packageName);
        }
        activity.getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .edit().putStringSet(HIDDEN_APPS, apps).apply();
    }

    static java.util.List<ResolveInfo> launcherApps(Activity activity) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        java.util.List<ResolveInfo> apps = new java.util.ArrayList<>(
                activity.getPackageManager().queryIntentActivities(query, 0));
        apps.removeIf(app ->
                app.activityInfo.packageName.equals(activity.getPackageName()));
        java.util.Collections.sort(apps, (left, right) ->
                left.loadLabel(activity.getPackageManager()).toString()
                        .compareToIgnoreCase(right.loadLabel(activity.getPackageManager()).toString()));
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

    @Override
    protected void onResume() {
        super.onResume();
        if (clock != null) {
            clock.setText(new SimpleDateFormat("h:mm", Locale.US).format(new Date()));
        }
    }
}
