
package com.uniguard.ptt_app.util;

import android.content.Context;
import android.os.Environment;
import android.util.Log;

import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyManagementException;
import java.security.KeyStore;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import com.uniguard.ptt_app.R;

public class DownloadCertificateTask {
    private Context context;
    private String fileName;
    private DownloadListener listener;
    private ExecutorService executorService;

    public interface DownloadListener {
        void onDownloadComplete(String filePath);
        void onDownloadFailed();
    }

    public DownloadCertificateTask(Context context, String fileName, DownloadListener listener) {
        this.context = context;
        this.fileName = fileName;
        this.listener = listener;
        this.executorService = Executors.newSingleThreadExecutor();
    }

    public void execute(String url, String token) {
        Log.d("DownloadTask", "execute: Initiating download. URL = " + url + " (Token provided: " + (token != null) + ")");
        Future<String> future = executorService.submit(new DownloadTask(url, token));
        executorService.shutdown();

        try {
            String filePath = future.get();
            onPostExecute(filePath);
        } catch (Exception e) {
            Log.e("DownloadTask", "Error executing download task", e);
            listener.onDownloadFailed();
        }
    }

    private class DownloadTask implements Callable<String> {
        private String url;
        private String token;

        public DownloadTask(String url, String token) {
            this.url = url;
            this.token = token;
        }

        @Override
        public String call() {
            String filePath = null;
            try {
                Log.d("DownloadTask", "call: Disabling SSL checking and connecting to " + this.url);
                URL url = new URL(this.url);
                HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
                if (token != null) {
                    connection.setRequestProperty("Authorization", "Bearer " + token);
                }
                connection.connect();

                int responseCode = connection.getResponseCode();
                Log.d("DownloadTask", "call: Server response code = " + responseCode);

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    Log.e("DownloadTask", "call: Download failed. HTTP Response is not OK (Code: " + responseCode + ")");
                    return null;
                }

                InputStream input = connection.getInputStream();
                filePath = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS).getAbsolutePath() + "/" + fileName;
                Log.d("DownloadTask", "call: Saving certificate file to: " + filePath);
                FileOutputStream output = new FileOutputStream(filePath);

                byte[] data = new byte[4096];
                int count;
                long totalBytes = 0;
                while ((count = input.read(data)) != -1) {
                    output.write(data, 0, count);
                    totalBytes += count;
                }
                Log.d("DownloadTask", "call: Finished writing file. Total bytes downloaded: " + totalBytes);

                output.close();
                input.close();
            } catch (Exception e) {
                Log.e("DownloadTask", "call: Download exception occurred: " + e.getMessage(), e);
            }
            return filePath;
        }
    }

    private void onPostExecute(String filePath) {
        if (filePath != null) {
            Log.d("DownloadTask", "onPostExecute: Download complete. Target path: " + filePath);
            listener.onDownloadComplete(filePath);
        } else {
            Log.e("DownloadTask", "onPostExecute: Download failed (filePath is null)");
            listener.onDownloadFailed();
        }
    }

    public void setupSSLSocketFactory() {
        InputStream openRawResource;
        try {
            // Load the server certificate
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            InputStream caInput = context.getResources().openRawResource(R.raw.ptt_cert); // Replace with your certificate resource
            X509Certificate ca;
            try {
                ca = (X509Certificate) cf.generateCertificate(caInput);
            } finally {
                caInput.close();
            }
            // Create a KeyStore containing our trusted CAs
            KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
            keyStore.load(null, null);
            keyStore.setCertificateEntry("ca", ca);

            // Create a TrustManager that trusts the CAs in our KeyStore
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(keyStore);

            // Create an SSLContext that uses our TrustManager
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, tmf.getTrustManagers(), null);

            // Set the default SSLSocketFactory
            HttpsURLConnection.setDefaultSSLSocketFactory(sslContext.getSocketFactory());
        } catch (Exception e) {
            Log.e("SSLSetup", "SSL setup error: " + e.getMessage());
        }
    }

}
