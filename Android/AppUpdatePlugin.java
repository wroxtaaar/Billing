package com.fancysteelworks.invoice;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Reports the installed build number and downloads + launches the installer for a newer APK. */
@CapacitorPlugin(name = "AppUpdater")
public class AppUpdatePlugin extends Plugin {
    private volatile boolean busy = false;

    @PluginMethod
    public void getVersion(PluginCall call) {
        try {
            PackageInfo info = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
            JSObject result = new JSObject();
            result.put("versionCode", code);
            result.put("versionName", info.versionName);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read the app version: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void downloadAndInstall(PluginCall call) {
        final String url = call.getString("url");
        if (url == null || !isAllowedUrl(url)) {
            call.reject("Invalid update address.");
            return;
        }

        // Android 8+ needs the per-app "Install unknown apps" switch. Send the user to it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getContext().getPackageManager().canRequestPackageInstalls()) {
            Intent settings = new Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getContext().getPackageName())
            );
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(settings);
            call.reject("Allow installs from this app, then come back and tap Update again.", "NEEDS_PERMISSION");
            return;
        }

        if (busy) {
            call.reject("An update is already downloading.");
            return;
        }
        busy = true;

        new Thread(() -> {
            File tmp = null;
            HttpURLConnection connection = null;
            try {
                File dir = new File(getContext().getCacheDir(), "update");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Could not create the update folder.");
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();
                tmp = new File(dir, "update.apk.part");
                File apk = new File(dir, "update.apk");

                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", "FancySteelWorks-Updater");
                connection.setInstanceFollowRedirects(true);
                int status = connection.getResponseCode();
                if (status != HttpURLConnection.HTTP_OK) throw new Exception("Download failed (HTTP " + status + ").");

                long total = connection.getContentLengthLong();
                long done = 0;
                int lastPercent = -1;
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(tmp)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        output.write(buffer, 0, read);
                        done += read;
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            if (percent != lastPercent) {
                                lastPercent = percent;
                                JSObject progress = new JSObject();
                                progress.put("percent", percent);
                                notifyListeners("progress", progress);
                            }
                        }
                    }
                    output.flush();
                }
                if (total > 0 && done != total) throw new Exception("Download was incomplete. Please try again.");
                if (!tmp.renameTo(apk)) throw new Exception("Could not save the downloaded update.");

                // Make sure it really is this app before handing it to the installer.
                PackageInfo archive = getContext().getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
                if (archive == null || !getContext().getPackageName().equals(archive.packageName)) {
                    apk.delete();
                    throw new Exception("The downloaded file is not a valid update for this app.");
                }

                Uri content = FileProvider.getUriForFile(
                    getContext(), getContext().getPackageName() + ".fileprovider", apk
                );
                Intent install = new Intent(Intent.ACTION_VIEW);
                install.setDataAndType(content, "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(install);
                call.resolve();
            } catch (Exception error) {
                if (tmp != null) tmp.delete();
                call.reject(error.getMessage() == null ? "Update failed." : error.getMessage(), error);
            } finally {
                if (connection != null) connection.disconnect();
                busy = false;
            }
        }).start();
    }

    /** Only GitHub release downloads over HTTPS are accepted. */
    private static boolean isAllowedUrl(String url) {
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null
                && (host.equals("github.com") || host.endsWith(".githubusercontent.com"));
        } catch (Exception e) {
            return false;
        }
    }
}
