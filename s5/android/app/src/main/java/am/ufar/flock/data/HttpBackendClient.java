package am.ufar.flock.data;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSource;

/**
 * {@link BackendApi} over HTTP using OkHttp.
 *
 * <p>Robustness and security:
 * <ul>
 *   <li>Short timeouts: in an emergency a slow server must not freeze the app (offline mode takes over).</li>
 *   <li>URLs are built with {@link HttpUrl.Builder}, so ids are encoded and cannot inject paths.</li>
 *   <li>Ids are validated before sending; responses are size-limited before being read.</li>
 *   <li>Plain http is only possible for hosts allowed in the debug network-security config;
 *       release builds require https.</li>
 * </ul>
 */
public final class HttpBackendClient implements BackendApi {
    static final long MAX_RESPONSE_BYTES = 1_000_000;          // same limit as BuildingParser
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern BUILDING_ID = Pattern.compile("[a-z0-9_-]{1,64}");

    private final HttpUrl baseUrl;
    private final OkHttpClient http;

    /** @param baseUrl e.g. "http://10.0.2.2:8000" (emulator -> laptop) */
    public HttpBackendClient(String baseUrl) {
        this(baseUrl, new OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .writeTimeout(5, TimeUnit.SECONDS)
                .build());
    }

    HttpBackendClient(String baseUrl, OkHttpClient http) {
        HttpUrl url = HttpUrl.parse(baseUrl);
        if (url == null) throw new IllegalArgumentException("invalid server URL");
        this.baseUrl = url;
        this.http = http;
    }

    @Override public String downloadBuilding(String beaconUuid) throws BackendException {
        require(beaconUuid != null && UUID.matcher(beaconUuid).matches(), "invalid beacon UUID");
        HttpUrl url = baseUrl.newBuilder().addPathSegment("buildings").addPathSegment("by_uuid")
                .addPathSegment(beaconUuid).build();
        return execute(new Request.Builder().url(url).get().build());
    }

    @Override public Optional<RouteAssignment> sendLocation(String buildingId, String userId, int node, int floor,
                                                            boolean wheelchair) throws BackendException {
        requireIds(buildingId, userId);
        require(node >= 0 && node <= 0xFFFF, "invalid node");
        String body;
        try {
            body = new JSONObject().put("user_id", userId).put("node", node).put("floor", floor)
                    .put("profile", wheelchair ? "wheelchair" : "standard").toString();
        } catch (JSONException e) {
            throw new BackendException("cannot build request", e);
        }
        String response = execute(post(buildingId, "location", body));
        try {
            return RouteAssignment.fromJson(new JSONObject(response).optJSONObject("route"));
        } catch (JSONException e) {
            throw new BackendException("invalid server response", e);
        }
    }

    @Override public void sendTrapped(String buildingId, String userId) throws BackendException {
        requireIds(buildingId, userId);
        String body;
        try {
            body = new JSONObject().put("user_id", userId).toString();
        } catch (JSONException e) {
            throw new BackendException("cannot build request", e);
        }
        execute(post(buildingId, "trapped", body));
    }

    /** WebSocket URL for live events of a building (ws/wss chosen to match http/https). */
    public String liveEventsUrl(String buildingId, String userId) {
        requireIds(buildingId, userId);
        HttpUrl url = baseUrl.newBuilder().addPathSegment("ws").addPathSegment(buildingId)
                .addQueryParameter("user_id", userId).build();
        return url.toString().replaceFirst("^http", "ws");
    }

    // ------------------------------------------------------------------ internals

    private Request post(String buildingId, String action, String json) {
        HttpUrl url = baseUrl.newBuilder().addPathSegment("buildings").addPathSegment(buildingId)
                .addPathSegment(action).build();
        return new Request.Builder().url(url).post(RequestBody.create(json, JSON)).build();
    }

    private String execute(Request request) throws BackendException {
        try (Response response = http.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new BackendException("server answered HTTP " + response.code());
            ResponseBody body = response.body();
            if (body == null) throw new BackendException("empty response");
            BufferedSource source = body.source();
            if (source.request(MAX_RESPONSE_BYTES + 1)) throw new BackendException("response too large");
            return source.readUtf8();
        } catch (IOException e) {
            throw new BackendException("server unreachable", e);
        }
    }

    private static void requireIds(String buildingId, String userId) {
        require(buildingId != null && BUILDING_ID.matcher(buildingId).matches(), "invalid building id");
        require(userId != null && UUID.matcher(userId).matches(), "invalid user id");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }
}