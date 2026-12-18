package am.ufar.flock.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/** Real HTTP against a fake server running inside the test (no backend needed). */
public class HttpBackendClientTest {
    private static final String UUID = "f10c0000-0000-4000-8000-000000000003";
    private static final String USER = "11111111-2222-4333-8444-555555555555";

    private MockWebServer server;
    private HttpBackendClient client;

    @Before public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        OkHttpClient fast = new OkHttpClient.Builder().readTimeout(500, TimeUnit.MILLISECONDS).build();
        client = new HttpBackendClient(server.url("/").toString(), fast);
    }

    @After public void tearDown() throws Exception { server.shutdown(); }

    @Test public void downloadsBuildingByBeaconUuid() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"building_id\":\"office_tower\"}"));
        assertEquals("{\"building_id\":\"office_tower\"}", client.downloadBuilding(UUID));
        RecordedRequest req = server.takeRequest();
        assertEquals("GET", req.getMethod());
        assertEquals("/buildings/by_uuid/" + UUID, req.getPath());
    }

    @Test public void sendsLocationAndReturnsServerRoute() throws Exception {
        server.enqueue(new MockResponse().setBody(
                "{\"status\":\"ACTIVE\",\"route\":{\"exit\":13,\"path\":[8,9,13],\"eta_s\":21.5}}"));
        Optional<RouteAssignment> route = client.sendLocation("office_tower", USER, 8, 3, true);
        assertEquals(Arrays.asList(8, 9, 13), route.get().path());

        RecordedRequest req = server.takeRequest();
        assertEquals("POST", req.getMethod());
        assertEquals("/buildings/office_tower/location", req.getPath());
        JSONObject body = new JSONObject(req.getBody().readUtf8());
        assertEquals(USER, body.getString("user_id"));
        assertEquals(8, body.getInt("node"));
        assertEquals("wheelchair", body.getString("profile"));
    }

    @Test public void noAlarmMeansNoRoute() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"status\":\"ACTIVE\",\"route\":null}"));
        assertFalse(client.sendLocation("office_tower", USER, 8, 3, false).isPresent());
    }

    @Test public void sendsTrapped() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"ok\":true}"));
        client.sendTrapped("office_tower", USER);
        assertEquals("/buildings/office_tower/trapped", server.takeRequest().getPath());
    }

    @Test public void serverErrorsBecomeBackendException() {
        server.enqueue(new MockResponse().setResponseCode(500));
        assertThrows(BackendException.class, () -> client.downloadBuilding(UUID));
    }

    @Test public void slowServerTimesOutInsteadOfFreezingTheApp() {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        assertThrows(BackendException.class, () -> client.downloadBuilding(UUID));
    }

    @Test public void oversizedResponsesAreRejected() {
        char[] big = new char[(int) HttpBackendClient.MAX_RESPONSE_BYTES + 10];
        Arrays.fill(big, 'x');
        server.enqueue(new MockResponse().setBody(new String(big)));
        assertThrows(BackendException.class, () -> client.downloadBuilding(UUID));
    }

    @Test public void invalidIdsAreNeverSent() {
        assertThrows(IllegalArgumentException.class, () -> client.downloadBuilding("../admin"));
        assertThrows(IllegalArgumentException.class, () -> client.sendTrapped("../admin", USER));
        assertThrows(IllegalArgumentException.class, () -> client.sendTrapped("office_tower", "not-a-uuid"));
        assertEquals(0, server.getRequestCount());
    }

    @Test public void liveUrlUsesWebSocketScheme() {
        String url = client.liveEventsUrl("office_tower", USER);
        assertTrue(url.startsWith("ws://"));
        assertTrue(url.endsWith("/ws/office_tower?user_id=" + USER));
    }
}