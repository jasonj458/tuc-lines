package gr.tuc.tuclines.dao.memory;

import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
import gr.tuc.tuclines.model.users.AgencyRequest;

/** In-memory {@link AgencyRequestDAO}. */
final class InMemoryAgencyRequestDAO extends InMemoryDAO<AgencyRequest> implements AgencyRequestDAO {

    @Override
    public synchronized void delete(String requestId) {
        AgencyRequest request = findById(requestId).orElse(null);
        if (request == null) {
            return;
        }
        super.delete(requestId);
        request.moveToDetached();
    }

    @Override
    public synchronized void save(String requestId, AgencyRequest request) {
        AgencyRequest existing = findById(requestId).orElse(null);
        super.save(requestId, request);
        if (existing != null && existing != request) {
            existing.moveToDetached();
        }
    }
}
