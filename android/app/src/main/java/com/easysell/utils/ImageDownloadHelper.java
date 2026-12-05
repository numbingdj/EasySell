package com.easysell.utils;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ImageDownloadHelper {

    public static File downloadImageFromUrl(Context context, String imageUrl, String fileName) {
        if (imageUrl == null || imageUrl.isEmpty()) {
            return null;
        }

        HttpURLConnection urlConnection = null;
        try {
            File downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (downloadsDir == null) {
                downloadsDir = context.getCacheDir();
            }
            if (!downloadsDir.exists()) downloadsDir.mkdirs();

            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            String finalFileName = (fileName != null && !fileName.isEmpty())
                    ? fileName.replace(".jpg", "") + "_" + timestamp + ".jpg"
                    : "payment_proof_" + timestamp + ".jpg";

            File outputFile = new File(downloadsDir, finalFileName);

            URL url = new URL(imageUrl);
            urlConnection = (HttpURLConnection) url.openConnection();
            urlConnection.setConnectTimeout(10000);
            urlConnection.setReadTimeout(10000);
            urlConnection.setInstanceFollowRedirects(true);

            int responseCode = urlConnection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + responseCode);
            }

            try (InputStream inputStream = urlConnection.getInputStream();
                 FileOutputStream fileOutputStream = new FileOutputStream(outputFile)) {
                byte[] buffer = new byte[4096];
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    fileOutputStream.write(buffer, 0, bytesRead);
                }
            }

            return outputFile;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        } finally {
            if (urlConnection != null) {
                urlConnection.disconnect();
            }
        }
    }

    public interface DownloadCallback {
        void onSuccess(File file);
        void onError(String message);
    }

    public static void downloadImageAsync(Context context, String imageUrl, String fileName, DownloadCallback callback) {
        Context appContext = context.getApplicationContext();
        new Thread(() -> {
            Handler handler = new Handler(Looper.getMainLooper());
            try {
                File file = downloadImageFromUrl(appContext, imageUrl, fileName);
                if (file != null) {
                    handler.post(() -> callback.onSuccess(file));
                } else {
                    handler.post(() -> callback.onError("Download failed"));
                }
            } catch (Exception e) {
                e.printStackTrace();
                handler.post(() -> callback.onError(e.getMessage()));
            }
        }).start();
    }
}
