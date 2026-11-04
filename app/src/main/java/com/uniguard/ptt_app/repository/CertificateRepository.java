package com.uniguard.ptt_app.repository;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.Settings;
import com.uniguard.ptt_app.db.DatabaseCertificate;
import com.uniguard.ptt_app.db.MumlaSQLiteDatabase;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.network.RetrofitClient;

/**
 * Downloads the user's client certificate (PKCS#12) from the backend and stores it as the
 * default certificate. All methods block: call them off the main thread.
 */
public class CertificateRepository {
    private static final String DOWNLOAD_URL = Constants.API_URL + "auth/certificate/download";

    private final Context context;

    public CertificateRepository(@NonNull Context context) {
        this.context = context.getApplicationContext();
    }

    /** Fetches the certificate bytes. The bearer token is added by the shared HTTP client. */
    @NonNull
    public byte[] download() throws IOException {
        Request request = new Request.Builder().url(DOWNLOAD_URL).build();
        try (Response response = RetrofitClient.getHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful()) {
                ApiError.Type type = response.code() == 401 ? ApiError.Type.UNAUTHORIZED : ApiError.Type.HTTP;
                throw new ApiError(type, response.code(), "Certificate download failed (HTTP " + response.code() + ")", null);
            }
            ResponseBody body = response.body();
            byte[] bytes = body == null ? new byte[0] : body.bytes();
            if (bytes.length == 0) {
                throw ApiError.emptyBody(response.code());
            }
            return bytes;
        }
    }

    /** Removes every stored certificate. */
    public void clear() {
        MumlaSQLiteDatabase db = new MumlaSQLiteDatabase(context);
        try {
            for (DatabaseCertificate certificate : db.getCertificates()) {
                db.removeCertificate(certificate.getId());
            }
        } finally {
            db.close();
        }
    }

    /**
     * Stores {@code p12} as the default certificate and removes the older ones. The new one is
     * added first, so a failure never leaves the user with no certificate at all.
     */
    public void replaceAll(@NonNull byte[] p12) {
        MumlaSQLiteDatabase db = new MumlaSQLiteDatabase(context);
        try {
            List<DatabaseCertificate> old = db.getCertificates();

            String stamp = new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.getDefault()).format(new Date());
            DatabaseCertificate added = db.addCertificate("PTT_UNIGUARD_" + stamp + ".p12", p12);
            Settings.getInstance(context).setDefaultCertificateId(added.getId());

            for (DatabaseCertificate certificate : old) {
                db.removeCertificate(certificate.getId());
            }
        } finally {
            db.close();
        }
    }
}
