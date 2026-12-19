package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Trip;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Πλήρης επιστροφή της τελικής τιμής, π.χ. όταν η εταιρεία ακυρώνει το δρομολόγιο (BR-020). */
public class FullRefundPolicy implements RefundPolicy {

    @Override
    public BigDecimal refund(Ticket ticket, Trip trip, LocalDateTime now) {
        return ticket.getFinalPrice();
    }
}
