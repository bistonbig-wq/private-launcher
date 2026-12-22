package com.example.privatelauncher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class UpdateChecker {
    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/bistonbig-wq/private-launcher/releases/latest";
    private static final String APK_PREFIX =
            "https://github.com/bistonbig-wq/private-launcher/releases/download/";
    private static final int MAX_RESPONSE_BYTES = 1_048_576;
    private static final long MAX_APK_BYTES = 100L * 1024 * 1024;
    private static final String APK_FILENAME = "private-launcher.apk";

    private UpdateChecker() {}

    static final class Update {
        final String version;
        final String apkUrl;

        Update(String version, String apkUrl) {
            this.version = version;
            this.apkUrl = apkUrl;
        }
    }

    static String currentVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "unknown" : info.versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException error) {
            throw new IllegalStateException("Installed app package could not be found", error);
        }
    }

    static Update findLatest(Context context) throws Exception {
        HttpURLConnection connection = openConnection(LATEST_RELEASE_API);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("GitHub API returned HTTP " + status);
            }
            JSONObject release = new JSONObject(readBounded(connection.getInputStream(), MAX_RESPONSE_BYTES));
            String tag = release.getString("tag_name");
            String version = normalizeVersion(tag);
            if (compareVersions(version, currentVersion(context)) <= 0) {
                return null;
            }

            JSONArray assets = release.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                if (APK_FILENAME.equals(asset.optString("name"))) {
                    String apkUrl = asset.getString("browser_download_url");
                    if (!apkUrl.startsWith(APK_PREFIX)) {
                        throw new IllegalStateException("Unexpected release asset URL");
                    }
                    return new Update(version, apkUrl);
                }
            }
            throw new IllegalStateException("Latest release does not contain " + APK_FILENAME);
        } finally {
            connection.disconnect();
        }
    }

    static File download(Context context, String apkUrl) throws Exception {
        if (!apkUrl.startsWith(APK_PREFIX)) {
            throw new IllegalArgumentException("Unexpected release asset URL");
        }
        HttpURLConnection connection = openConnection(apkUrl);
        connection.setRequestProperty("Accept", "application/octet-stream");
        File temporary = new File(context.getCacheDir(), APK_FILENAME + ".part");
        File apk = new File(context.getCacheDir(), APK_FILENAME);
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("APK download returned HTTP " + status);
            }
            long expectedLength = connection.getContentLengthLong();
            if (expectedLength > MAX_APK_BYTES) {
                throw new IllegalStateException("APK exceeds the download size limit");
            }
            long total = 0;
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_APK_BYTES) {
                        throw new IllegalStateException("APK exceeds the download size limit");
                    }
                    output.write(buffer, 0, count);
                }
                output.getFD().sync();
            }
            if (total == 0 || (expectedLength >= 0 && total != expectedLength)) {
                throw new IllegalStateException("APK download was incomplete");
            }
            if (apk.exists() && !apk.delete()) {
                throw new IllegalStateException("Could not replace the previous update");
            }
            if (!temporary.renameTo(apk)) {
                throw new IllegalStateException("Could not save the downloaded update");
            }
            return apk;
        } catch (Exception error) {
            temporary.delete();
            throw error;
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection openConnection(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "PrivateLauncher-Android");
        return connection;
    }

    private static String readBounded(InputStream input, int limit) throws Exception {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (output.size() + count > limit) {
                    throw new IllegalStateException("GitHub release response is too large");
                }
                output.write(buffer, 0, count);
            }
            return output.toString("UTF-8");
        }
    }

    private static String normalizeVersion(String version) {
        String normalized = version.startsWith("v") ? version.substring(1) : version;
        int buildMetadata = normalized.indexOf('+');
        if (buildMetadata >= 0) {
            normalized = normalized.substring(0, buildMetadata);
        }
        if (!normalized.matches("\\d+(\\.\\d+){1,3}")) {
            throw new IllegalArgumentException("Unsupported release version: " + version);
        }
        return normalized;
    }

    private static int compareVersions(String left, String right) {
        String normalizedRight = normalizeVersion(right);
        String[] leftParts = normalizeVersion(left).split("\\.");
        String[] rightParts = normalizedRight.split("\\.");
        int length = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < length; i++) {
            long leftPart = i < leftParts.length ? Long.parseLong(leftParts[i]) : 0;
            long rightPart = i < rightParts.length ? Long.parseLong(rightParts[i]) : 0;
            if (leftPart != rightPart) {
                return Long.compare(leftPart, rightPart);
            }
        }
        return 0;
    }
}
