package am.ufar.flock.live;

/** One validated message from the server's live stream. Created only by {@link LiveEventParser}. */
public interface LiveEvent {
    void dispatch(LiveEventHandler handler);
}