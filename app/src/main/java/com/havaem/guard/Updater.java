package com.havaem.guard;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds, downloads and hands over new builds from this project's GitHub Releases. The
 * repository must be public: a token inside the APK could be read by anyone who has it.
 */
final class Updater {
    private static final String RELEASES = "https://github.com/havaem/HAVAEM-GUARD/releases";
    /** One feed entry: the tag, then the version in the title that the workflow gives it. */
    private static final Pattern FEED_ENTRY = Pattern.compile(
            "/releases/tag/([\\w.-]+)\"/>\\s*<title>HAVAEMGuard v(1\\.0\\.\\d{1,9})\\b");
    private static final Pattern APK_URL = Pattern.compile(
            Pattern.quote(RELEASES) + "/download/[\\w.-]+/HAVAEMGuard-v1\\.0\\.(\\d{1,9})\\.apk");
    private static final int MAX_LIST_BYTES = 2 * 1024 * 1024;
    private static final long CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L;
    private static final long MAX_APK_BYTES = 50L * 1024L * 1024L;
    private static final int TIMEOUT_MS = 15_000;
    private static final String KEY_URL = "update_url";
    private static final String KEY_NIGHTLY = "update_nightly";
    private static final String KEY_CHECKED_AT = "update_checked_at";

    private Updater() {}

    /** The build number (versionCode) in a release APK's address, or -1. */
    static int buildNumber(String url) {
        Matcher matcher = APK_URL.matcher(url == null ? "" : url);
        return matcher.matches() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    /** The address of the highest build in the releases feed, nightly ones included, or null. */
    static String newestApk(String feed) {
        String newest = null;
        for (Matcher matcher = FEED_ENTRY.matcher(feed); matcher.find(); ) {
            String url = apkUrl(matcher.group(1), matcher.group(2));
            if (buildNumber(url) > buildNumber(newest)) newest = url;
        }
        return newest;
    }

    private static String apkUrl(String tag, String version) {
        return RELEASES + "/download/" + tag + "/HAVAEMGuard-v" + version + ".apk";
    }

    /** "1.0.12" when a newer build is known, else null. */
    static String newVersion(Context context) {
        int build = buildNumber(prefs(context).getString(KEY_URL, null));
        return build > installed(context).versionCode ? "1.0." + build : null;
    }

    static boolean isNightly(Context context) {
        return prefs(context).getBoolean(KEY_NIGHTLY, false);
    }

    /** Forgets what the other channel offered. */
    static void setNightly(Context context, boolean nightly) {
        prefs(context).edit().putBoolean(KEY_NIGHTLY, nightly)
                .remove(KEY_URL).remove(KEY_CHECKED_AT).apply();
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

    /** Network. Remembers the newest build of the chosen channel. */
    static void check(Context context) throws IOException {
        // Not the API: its hourly quota is per IP address, which mobile networks share.
        String url = isNightly(context) ? newestApk(readAll(RELEASES + ".atom")) : latestStable();
        if (buildNumber(url) < 0) throw new IOException("No release found");
        prefs(context).edit().putString(KEY_URL, url)
                .putLong(KEY_CHECKED_AT, System.currentTimeMillis()).apply();
    }

    /** The "latest" page skips nightly builds and redirects to the tag. */
    private static String latestStable() throws IOException {
        HttpURLConnection connection = open(RELEASES + "/latest");
        try {
            connection.setInstanceFollowRedirects(false);
            String location = connection.getHeaderField("Location");
            if (location == null) throw new IOException("HTTP " + connection.getResponseCode());
            String tag = Uri.parse(location).getLastPathSegment();
            return apkUrl(tag, tag.substring(1)); // "v1.0.12"
        } finally {
            connection.disconnect();
        }
    }

    private static String readAll(String url) throws IOException {
        HttpURLConnection connection = open(url);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(in, out, MAX_LIST_BYTES);
            return out.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    private static void copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        long total = 0L;
        for (int read; (read = in.read(buffer)) > 0; ) {
            total += read;
            if (total > limit) throw new IOException("Too large");
            out.write(buffer, 0, read);
        }
    }

    /** Network. Leaves the known new build in apkFile(), reusing a finished download. */
    static void download(Context context) throws IOException {
        String url = prefs(context).getString(KEY_URL, null);
        File apk = apkFile(context);
        if (isBuild(context, apk, buildNumber(url))) return;
        File part = new File(apk.getPath() + ".part");
        HttpURLConnection connection = open(url);
        try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(part)) {
            copy(in, out, MAX_APK_BYTES);
        } finally {
            connection.disconnect();
        }
        // Android itself refuses an update signed with another key.
        if (!isBuild(context, part, buildNumber(url)) || !part.renameTo(apk)) {
            part.delete();
            throw new IOException("Not the expected APK");
        }
    }

    /** Opens the system installer, which asks the user to confirm. */
    static void install(Context context) {
        context.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://" + context.getPackageName() + ".update/HAVAEMGuard.apk"),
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
