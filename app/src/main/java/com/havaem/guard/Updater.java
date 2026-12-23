package com.havaem.guard;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Finds, downloads and hands over new builds from this project's GitHub Releases. The
 * repository must be public: a token inside the APK could be read by anyone who has it.
 */
final class Updater {
    private static final String RELEASES = "https://github.com/havaem/HAVAEM-GUARD/releases";
    private static final String APK_NAME = "HAVAEMGuard.apk";
    private static final long CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L;
    private static final long MAX_APK_BYTES = 50L * 1024L * 1024L;
    private static final int TIMEOUT_MS = 15_000;
    private static final String KEY_TAG = "update_tag";
    private static final String KEY_CHECKED_AT = "update_checked_at";

    private Updater() {}

    /** The build number in a tag such as "v1.0.12" (the APK's versionCode), or -1. */
    static int buildNumber(String tag) {
        if (tag == null || !tag.matches("v1\\.0\\.\\d{1,9}")) return -1;
        return Integer.parseInt(tag.substring(5));
    }

    /** "1.0.12" when a newer build is known, else null. */
    static String newVersion(Context context) {
        String tag = prefs(context).getString(KEY_TAG, null);
        return buildNumber(tag) > installed(context).versionCode ? tag.substring(1) : null;
    }

    static PackageInfo installed(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // An app can always see itself.
        }
    }

    static boolean isCheckDue(Context context) {
        long since = System.currentTimeMillis() - prefs(context).getLong(KEY_CHECKED_AT, 0L);
        return since < 0L || since >= CHECK_INTERVAL_MS;
    }

    /** Network. The "latest" page redirects to the tag, which needs no API quota. */
    static void check(Context context) throws IOException {
        HttpURLConnection connection = open(RELEASES + "/latest");
        try {
            connection.setInstanceFollowRedirects(false);
            String location = connection.getHeaderField("Location");
            String tag = location == null ? null : Uri.parse(location).getLastPathSegment();
            if (buildNumber(tag) < 0) throw new IOException("HTTP " + connection.getResponseCode());
            prefs(context).edit().putString(KEY_TAG, tag)
                    .putLong(KEY_CHECKED_AT, System.currentTimeMillis()).apply();
        } finally {
            connection.disconnect();
        }
    }

    /** Network. Leaves the known new build in apkFile(), reusing a finished download. */
    static void download(Context context) throws IOException {
        String tag = prefs(context).getString(KEY_TAG, null);
        File apk = apkFile(context);
        if (isBuild(context, apk, buildNumber(tag))) return;
        File part = new File(apk.getPath() + ".part");
        HttpURLConnection connection = open(RELEASES + "/download/" + tag + "/" + APK_NAME);
        try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[16 * 1024];
            long total = 0L;
            for (int read; (read = in.read(buffer)) > 0; ) {
                total += read;
                if (total > MAX_APK_BYTES) throw new IOException("APK too large");
                out.write(buffer, 0, read);
            }
        } finally {
            connection.disconnect();
        }
        // Android itself refuses an update signed with another key.
        if (!isBuild(context, part, buildNumber(tag)) || !part.renameTo(apk)) {
            part.delete();
            throw new IOException("Not the expected APK");
        }
    }

    /** Opens the system installer, which asks the user to confirm. */
    static void install(Context context) {
        context.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://" + context.getPackageName() + ".update/" + APK_NAME),
                        "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    static File apkFile(Context context) {
        return new File(context.getCacheDir(), "update.apk");
    }

    private static boolean isBuild(Context context, File file, int build) {
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
        return info != null && info.versionCode == build && context.getPackageName().equals(info.packageName);
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        return connection;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsGuard.PREFS, Context.MODE_PRIVATE);
    }
}
