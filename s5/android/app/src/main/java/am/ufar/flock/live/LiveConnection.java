package am.ufar.flock.live;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Keeps a WebSocket to the server open and turns messages into {@link LiveEvent}s.
 * Reconnects automatically with {@link Backoff}; events are delivered on {@code mainThread}.
 * The app works without it (offline mode) — this only makes the local map fresher.
 */
public final class LiveConnection {

    /** Connection status for the "online / offline" indicator. */
    public interface StatusListener { void onOnlineChanged(boolean online); }

    private final OkHttpClient http;
    private final String url;
    private final LiveEventParser parser;
    private final LiveEventHandler handler;
    private final StatusListener status;
    private final Executor mainThread;
    private final Backoff backoff = Backoff.standard();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private WebSocket socket;
    private volatile boolean closed;

    public LiveConnection(OkHttpClient http, String url, LiveEventParser parser, LiveEventHandler handler,
                          StatusListener status, Executor mainThread) {
        if (http == null || url == null || parser == null || handler == null || status == null || mainThread == null) {
            throw new IllegalArgumentException("null argument");
        }
        this.http = http;
        this.url = url;
        this.parser = parser;
        this.handler = handler;
        this.status = status;
        this.mainThread = mainThread;
    }

    public synchronized void open() {
        if (closed || socket != null) return;
        socket = http.newWebSocket(new Request.Builder().url(url).build(), new WebSocketListener() {
            @Override public void onOpen(WebSocket ws, Response response) {
                backoff.reset();
                mainThread.execute(() -> status.onOnlineChanged(true));
            }

            @Override public void onMessage(WebSocket ws, String text) {
                parser.parse(text).ifPresent(event -> mainThread.execute(() -> event.dispatch(handler)));
            }

            @Override public void onClosed(WebSocket ws, int code, String reason) { lost(); }

            @Override public void onFailure(WebSocket ws, Throwable t, Response response) { lost(); }
        });
    }

    /** Stops for good (screen closed). */
    public synchronized void close() {
        closed = true;
        if (socket != null) socket.close(1000, "bye");
        socket = null;
        scheduler.shutdownNow();
    }

    private synchronized void lost() {
        socket = null;
        mainThread.execute(() -> status.onOnlineChanged(false));
        if (!closed) scheduler.schedule(this::open, backoff.nextDelayMs(), TimeUnit.MILLISECONDS);
    }
}