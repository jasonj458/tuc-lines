package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

class ReportingServiceTest {
    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void filtersTransactionsByTheirDateAndTripAndShowsRefundsAndPromos(@TempDir Path temp) throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        var daos = ServiceFixtures.daos();
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", null, null, null, null));
        var pricing = new TariffPricingService(daos.getTripDAO(), Map.of("CODE10",
                new DiscountRule("CODE10", DiscountType.PROMO_PERCENTAGE, BigDecimal.TEN, null)));
        var booking = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                pricing, new ScriptedPaymentService(), new StandardRefundPolicy());
        LocalDate day = ServiceFixtures.NOW.toLocalDate();
        var pending = booking.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), "CODE10"));
        booking.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        var reports = new ReportingService(daos, () -> "admin");
        var today = reports.generate(new ReportingService.Filter(day, day, "T1"));
        assertEquals(1, today.ledger().size());
        assertEquals(List.of(new ReportingService.PromoRow("CODE10", 1)), today.promos());
        assertEquals(1, today.sales().get(0).tickets());
        assertTrue(reports.generate(new ReportingService.Filter(day, day, "T2")).ledger().isEmpty());

        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusDays(1));
        booking.cancelBooking(pending.bookingCode(), List.of(),
                booking.previewCancellation(pending.bookingCode(), List.of()));
        var tomorrow = reports.generate(new ReportingService.Filter(day.plusDays(1), day.plusDays(1), "T1"));
        assertEquals(1, tomorrow.ledger().size());
        assertEquals(new BigDecimal("20.00"), tomorrow.refunds().get(0).amount());
        assertTrue(tomorrow.promos().isEmpty());

        Path csv = temp.resolve("report.csv");
        List<List<String>> rows = List.of(List.of("Κράτηση", "Σημείωση"), List.of("BK1", "α, \"β\""));
        reports.export(csv, rows, false);
        assertEquals(List.of("\"Κράτηση\",\"Σημείωση\"", "\"BK1\",\"α, \"\"β\"\"\""), Files.readAllLines(csv));
        assertThrows(java.nio.file.FileAlreadyExistsException.class, () -> reports.export(csv, rows, false));
    }
}