package com.example.privatelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends Activity {
    private static final int REQUEST_INSTALL_PERMISSION = 1001;
    private static final String APK_AUTHORITY = "com.example.privatelauncher.updates";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private Button updateButton;
    private ProgressDialog progress;
    private File downloadedApk;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(20, 24, 20, 20);

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextSize(24);
        page.addView(title);

        TextView version = new TextView(this);
        version.setText("Version " + UpdateChecker.currentVersion(this));
        version.setPadding(0, 8, 0, 16);
        page.addView(version);

        updateButton = new Button(this);
        updateButton.setText("Check for updates");
        updateButton.setOnClickListener(view -> checkForUpdates());
        page.addView(updateButton);

        MainActivity.applySystemBarInsets(page);
        setContentView(page);
    }

    private void checkForUpdates() {
        setBusy(true, "Checking for updates…");
        worker.execute(() -> {
            try {
                UpdateChecker.Update update = UpdateChecker.findLatest(this);
                mainThread.post(() -> {
                    setBusy(false, null);
                    if (update == null) {
                        Toast.makeText(this, "You're up to date", Toast.LENGTH_LONG).show();
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Update available")
                                .setMessage("Version " + update.version + " is available.")
                                .setNegativeButton("Not now", null)
                                .setPositiveButton("Download", (dialog, which) -> download(update))
                                .show();
                    }
                });
            } catch (Exception error) {
                mainThread.post(() -> {
                    setBusy(false, null);
                    showError("Could not check for updates. Check your internet connection and try again.");
                });
            }
        });
    }

    private void download(UpdateChecker.Update update) {
        setBusy(true, "Downloading update…");
        worker.execute(() -> {
            try {
                File apk = UpdateChecker.download(this, update.apkUrl);
                mainThread.post(() -> {
                    setBusy(false, null);
                    downloadedApk = apk;
                    installDownloadedApk();
                });
            } catch (Exception error) {
                mainThread.post(() -> {
                    setBusy(false, null);
                    showError("Could not download the update. Please try again later.");
                });
            }
        });
    }

    private void installDownloadedApk() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("Allow app installs")
                    .setMessage("Allow Private Launcher to install updates in Android settings.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open settings", (dialog, which) -> {
                        Intent settings = new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        try {
                            startActivityForResult(settings, REQUEST_INSTALL_PERMISSION);
                        } catch (android.content.ActivityNotFoundException error) {
                            showError("Android settings for app installs are unavailable.");
                        }
                    })
                    .show();
            return;
        }
        openInstaller();
    }

    private void openInstaller() {
        if (downloadedApk == null || !downloadedApk.isFile()) {
            showError("The downloaded update is no longer available. Download it again.");
            return;
        }
        Uri apkUri = Uri.parse("content://" + APK_AUTHORITY + "/private-launcher.apk");
        Intent installer = new Intent(Intent.ACTION_VIEW);
        installer.setDataAndType(apkUri, "application/vnd.android.package-archive");
        installer.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(installer);
        } catch (android.content.ActivityNotFoundException error) {
            showError("No package installer is available on this device.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_INSTALL_PERMISSION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && getPackageManager().canRequestPackageInstalls()) {
                openInstaller();
            } else {
                Toast.makeText(this, "Allow installs to continue updating.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void setBusy(boolean busy, String message) {
        updateButton.setEnabled(!busy);
        if (busy) {
            progress = ProgressDialog.show(this, "Private Launcher", message, true, false);
        } else if (progress != null) {
            progress.dismiss();
            progress = null;
        }
    }

    private void showError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Update error")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        if (progress != null) {
            progress.dismiss();
        }
        super.onDestroy();
    }
}
