package io.github.huhci.cineshelf;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Thin HTTP layer on top of HttpURLConnection. No third-party dependencies. */
public final class TraktApi {

    public static final String AUTH_BASE = "https://auth.trakt.tv";
    public static final String API_BASE = "https://api.trakt.tv";
    private static final String USER_AGENT = "CineShelf/2.0 (Android; TraktPosterLibrary)";
    private static final int CONNECT_TIMEOUT_MS = 20000;
    private static final int READ_TIMEOUT_MS = 30000;

    private TraktApi() {
    }

    /** Error with an HTTP status (0 for network failures) and a user-presentable message. */
    public static final class ApiException extends Exception {
        public final int status;
        public final String code;
        public final int retryAfterSeconds;

        public ApiException(int status, String code, String message) {
            this(status, code, message, 0);
        }

        public ApiException(int status, String code, String message, int retryAfterSeconds) {
            super(message);
            this.status = status;
            this.code = code;
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public boolean isNetworkError() {
            return status == 0;
        }

        public boolean isSessionExpired() {
            return status == 401 || "session_expired".equals(code);
        }
    }

    public static final class Response {
        public final int code;
        public final String body;
        private final Map<String, String> headers;

        Response(int code, String body, Map<String, String> headers) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.headers = headers;
        }

        public String header(String name) {
            return headers.get(name.toLowerCase(Locale.US));
        }

        public JSONObject jsonObject() throws ApiException {
            try {
                return new JSONObject(body);
            } catch (Exception e) {
                throw new ApiException(code, "parse_error", I18n.s(R.string.parse_error));
            }
        }
    }

    public static Response postJson(String url, JSONObject body) throws ApiException {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json; charset=utf-8");
        return request("POST", url, headers, body == null ? "{}" : body.toString());
    }

    public static Response get(String url, Map<String, String> headers) throws ApiException {
        return request("GET", url, headers, null);
    }

    private static Response request(String method, String url, Map<String, String> headers, String body)
            throws ApiException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            if (body != null) {
                conn.setDoOutput(true);
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(payload.length);
                OutputStream os = conn.getOutputStream();
                try {
                    os.write(payload);
                    os.flush();
                } finally {
                    os.close();
                }
            }

            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? conn.getInputStream() : conn.getErrorStream();
            String text = stream == null ? "" : readAll(stream);

            Map<String, String> responseHeaders = new HashMap<>();
            Map<String, List<String>> raw = conn.getHeaderFields();
            if (raw != null) {
                for (Map.Entry<String, List<String>> e : raw.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) {
                        responseHeaders.put(e.getKey().toLowerCase(Locale.US), e.getValue().get(0));
                    }
                }
            }
            return new Response(code, text, responseHeaders);
        } catch (IOException e) {
            throw new ApiException(0, "network_error", friendlyNetworkMessage(e));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static String friendlyNetworkMessage(IOException e) {
        if (e instanceof UnknownHostException || e instanceof ConnectException) {
            return I18n.s(R.string.network_unavailable);
        }
        if (e instanceof SocketTimeoutException) {
            return I18n.s(R.string.network_timeout);
        }
        return I18n.s(R.string.network_failed);
    }
}
