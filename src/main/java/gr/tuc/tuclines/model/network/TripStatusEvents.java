package gr.tuc.tuclines.model.network;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import gr.tuc.tuclines.interfaces.TripStatusListener;
import gr.tuc.tuclines.interfaces.TripStatusSubject;

/** Κοινό σημείο εγγραφής παρατηρητών για τις μεταβάσεις δρομολογίων. */
public final class TripStatusEvents implements TripStatusSubject {
    private final CopyOnWriteArrayList<TripStatusListener> listeners = new CopyOnWriteArrayList<>();

    @Override
    public void attach(TripStatusListener listener) {
        listeners.addIfAbsent(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void detach(TripStatusListener listener) {
        listeners.remove(listener);
    }

    @Override
    public void notifyTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus) {
        for (TripStatusListener listener : listeners) {
            listener.onTripStatusChanged(trip, previousStatus, newStatus);
        }
    }
}
