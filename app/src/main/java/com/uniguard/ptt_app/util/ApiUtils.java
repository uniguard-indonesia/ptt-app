package com.uniguard.ptt_app.util;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Response;

public class ApiUtils {
    static final String UNKNOWN_ERROR = "Unknown error occurred";

    /** Extracts the "message" field of an error response, or a generic fallback. */
    public static String convertErrorMessage(Response<?> response) {
        ResponseBody errorBody = response.errorBody();
        if (errorBody == null) {
            return UNKNOWN_ERROR;
        }
        try {
            return messageFromJson(errorBody.string());
        } catch (IOException e) {
            return UNKNOWN_ERROR;
        }
    }

    static String messageFromJson(String json) {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (root.isJsonObject()) {
                JsonElement message = root.getAsJsonObject().get("message");
                if (message != null && message.isJsonPrimitive()) {
                    String text = message.getAsString();
                    if (!text.isEmpty()) {
                        return text;
                    }
                }
            }
        } catch (JsonParseException e) {
            // fall through
        }
        return UNKNOWN_ERROR;
    }

    public static void  downloadCertificate(Context context, String url, String filename) {
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setTitle("Downloading Certificate");
        request.setDescription("Downloading certificate from server");
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);

        DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        manager.enqueue(request);
    }
}
