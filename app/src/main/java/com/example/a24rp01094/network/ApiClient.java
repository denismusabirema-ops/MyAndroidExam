package com.example.a24rp01094.network;

import android.content.ContentResolver;
import android.net.Uri;

import com.example.a24rp01094.config.ApiConfig;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Lightweight HTTP/Multipart API client built on HttpURLConnection.
 */
public final class ApiClient {
    private ApiClient() {}

    public static class ApiResult {
        public final boolean success;
        public final int httpCode;
        public final boolean connectionError;
        public final boolean unauthorized;
        public final String message;
        public final JSONObject data;

        public ApiResult(boolean success, int httpCode, boolean connectionError,
                         boolean unauthorized, String message, JSONObject data) {
            this.success = success;
            this.httpCode = httpCode;
            this.connectionError = connectionError;
            this.unauthorized = unauthorized;
            this.message = message;
            this.data = data;
        }
    }

    public static ApiResult getJson(String urlString, String token) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(ApiConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ApiConfig.READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("X-Auth-Token", token);
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            return readJsonResponse(conn);
        } catch (IOException e) {
            return connectionFailureResult(e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static ApiResult postJson(String urlString, String token, JSONObject body) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(ApiConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ApiConfig.READ_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("X-Auth-Token", token);
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }

            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (DataOutputStream os = new DataOutputStream(conn.getOutputStream())) {
                os.write(bytes);
                os.flush();
            }
            return readJsonResponse(conn);
        } catch (IOException e) {
            return connectionFailureResult(e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static ApiResult postMultipartPdf(
            String urlString,
            String token,
            Map<String, String> formFields,
            ContentResolver resolver,
            Uri pdfUri,
            String pdfDisplayName
    ) {
        HttpURLConnection conn = null;
        String boundary = "----InkFlowBoundary" + UUID.randomUUID().toString().replace("-", "");
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setConnectTimeout(ApiConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ApiConfig.READ_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("X-Auth-Token", token);
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }

            try (DataOutputStream out = new DataOutputStream(conn.getOutputStream())) {
                for (Map.Entry<String, String> entry : formFields.entrySet()) {
                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"" + entry.getKey() + "\"\r\n\r\n");
                    out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                    out.writeBytes("\r\n");
                }

                if (pdfUri != null) {
                    String safeName = (pdfDisplayName == null || pdfDisplayName.trim().isEmpty())
                            ? "document.pdf"
                            : pdfDisplayName.replace("\"", "_");
                    if (!safeName.toLowerCase().endsWith(".pdf")) {
                        safeName += ".pdf";
                    }

                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"pdf_file\"; filename=\"" + safeName + "\"\r\n");
                    out.writeBytes("Content-Type: application/pdf\r\n\r\n");

                    try (InputStream is = resolver.openInputStream(pdfUri)) {
                        if (is == null) {
                            return new ApiResult(false, 0, false, false,
                                    "Could not read the selected PDF file.", null);
                        }
                        byte[] buffer = new byte[8192];
                        int read;
                        while ((read = is.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                        }
                    }
                    out.writeBytes("\r\n");
                }

                out.writeBytes("--" + boundary + "--\r\n");
                out.flush();
            }

            return readJsonResponse(conn);
        } catch (IOException e) {
            return connectionFailureResult(e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static ApiResult downloadPdfToFile(String urlString, String token, File destFile) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(ApiConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ApiConfig.READ_TIMEOUT_MS);
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("X-Auth-Token", token);
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }

            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                File parent = destFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(destFile)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        fos.write(buffer, 0, read);
                    }
                    fos.flush();
                }
                return new ApiResult(true, code, false, false, "PDF downloaded.", null);
            }

            return readJsonResponse(conn);
        } catch (IOException e) {
            return connectionFailureResult(e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static ApiResult readJsonResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        String raw = readAll(stream);

        try {
            JSONObject json = new JSONObject(raw);
            boolean ok = json.optBoolean("success", code >= 200 && code < 300) && code >= 200 && code < 300;
            String msg = json.optString("message", ok ? "Success" : "Request failed (" + code + ")");
            return new ApiResult(ok, code, false, code == 401, msg, json);
        } catch (Exception parseEx) {
            String fallback = (code >= 200 && code < 300)
                    ? "Unexpected response format from server."
                    : "Server returned HTTP " + code + ". Check hosted API deployment.";
            return new ApiResult(false, code, false, code == 401, fallback, null);
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static ApiResult connectionFailureResult(IOException e) {
        String msg;
        if (e instanceof SocketTimeoutException) {
            msg = "Connection timed out while reaching the print server. Please try again.";
        } else if (e instanceof UnknownHostException) {
            msg = "Cannot reach hosted API server. Check your internet connection or domain DNS.";
        } else {
            msg = "Unable to connect to the hosted server: " + (e.getMessage() != null ? e.getMessage() : "Network error");
        }
        return new ApiResult(false, 0, true, false, msg, null);
    }
}
