package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.Payment;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.users.PaymentMethodType;

class MockPaymentGatewayTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 5, 12, 0);

    @Test
    void retriesCardWithTheSameKeyAndRefundsItsCharge() throws BookingException {
        var keys = new ArrayList<String>();
        var payloads = new ArrayList<String>();
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String pelagosCreateCharge(String body, String key) throws MockServerException {
                keys.add(key);
                payloads.add(body);
                if (keys.size() < 3) {
                    throw new MockServerException(503, null, "unavailable");
                }
                assertEquals(12550L, SimpleJson.parseObject(body).get("amount"));
                return """
                        {"id":"ch_1","status":"succeeded","reference":"%s","currency":"eur","amount":12550}
                        """.formatted(key);
            }

            @Override
            public String pelagosCreateRefund(String body, String key) {
                assertEquals("ch_1", SimpleJson.parseObject(body).get("charge"));
                return """
                        {"id":"re_1","status":"succeeded","charge":"ch_1","currency":"eur","amount":5050}
                        """;
            }
        };
        var gateway = new MockPaymentGateway(client, () -> NOW);
        UUID chargeId = UUID.randomUUID();
        var request = new PaymentRequest("BK1", new BigDecimal("125.50"), PaymentMethodType.CARD);
        var charge = gateway.charge(request, chargeId);
        assertEquals(NOW, charge.paidAt());
        assertEquals(TransactionStatus.SUCCEEDED, charge.status());
        assertEquals(charge, gateway.charge(request, chargeId));
        assertEquals(List.of(chargeId.toString(), chargeId.toString(), chargeId.toString()), keys);
        assertEquals(1, payloads.stream().distinct().count());
        var refund = gateway.refund(new RefundRequest("BK1", new BigDecimal("50.50"), "Ακύρωση"), UUID.randomUUID());
        assertEquals(TransactionStatus.SUCCEEDED, refund.status());
        assertEquals(new BigDecimal("50.50"), refund.amount());
    }

    @Test
    void refundsAChargeThatWasMadeWithoutTheMockServer() throws BookingException {
        // Η κράτηση πληρώθηκε σε εκτέλεση χωρίς κλειδί (προσομοιωμένη πληρωμή, χωρίς όνομα παρόχου).
        var booking = gr.tuc.tuclines.model.booking.BookingFixtures.booking("BK9");
        var charge = new gr.tuc.tuclines.model.booking.Payment("SIM-1",
                gr.tuc.tuclines.model.booking.TransactionType.CHARGE, new BigDecimal("40.00"), NOW);
        charge.setStatus(TransactionStatus.SUCCEEDED);
        booking.addPayment(charge);
        var gateway = new MockPaymentGateway(new MockServerClient("http://localhost", "test-key", 1), () -> NOW);
        gateway.restore(booking, PaymentMethodType.CARD);

        var refund = gateway.refund(new RefundRequest("BK9", new BigDecimal("20.00"), "Ακύρωση"), UUID.randomUUID());

        assertEquals(TransactionStatus.SUCCEEDED, refund.status());
        assertEquals(new BigDecimal("20.00"), refund.amount());
    }

    @Test
    void rejectsSuccessfulResponseForAnotherReference() {
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String pelagosCreateCharge(String body, String key) {
                return """
                        {"id":"ch_1","status":"succeeded","reference":"wrong","currency":"eur","amount":12550}
                        """;
            }
        };
        var gateway = new MockPaymentGateway(client, () -> NOW);
        var request = new PaymentRequest("BK1", new BigDecimal("125.50"), PaymentMethodType.CARD);
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> gateway.charge(request, UUID.randomUUID())).reason());
    }

    @Test
    void irisWaitsForFinalStatusThenRefundsThroughErmis() throws BookingException {
        UUID attempt = UUID.randomUUID();
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            private int polls;

            @Override
            public String ermisCreatePayment(String xml) {
                org.junit.jupiter.api.Assertions.assertTrue(xml.contains(attempt.toString()));
                return irisResponse(attempt, "EKKREMEI");
            }

            @Override
            public String ermisGetPayment(String code) {
                assertEquals("EG1", code);
                return irisResponse(attempt, ++polls == 1 ? "EKKREMEI" : "EGKRITHIKE");
            }

            @Override
            public String ermisRefund(String code, String xml) {
                assertEquals("EG1", code);
                var match = java.util.regex.Pattern.compile("<monadikos_kodikos>([^<]+)</monadikos_kodikos>")
                        .matcher(xml);
                org.junit.jupiter.api.Assertions.assertTrue(match.find());
                return """
                        <apantisi><apotelesma>OK</apotelesma>
                        <epistrofi kodikos="ER1" monadikos_kodikos="%s" pliromi="EG1" poso="50,50"/>
                        </apantisi>
                        """.formatted(match.group(1));
            }
        };
        var gateway = new MockPaymentGateway(client, () -> NOW);
        var payment = gateway.charge(new PaymentRequest("BK1", new BigDecimal("125.50"), PaymentMethodType.IRIS), attempt);
        assertEquals(TransactionStatus.SUCCEEDED, payment.status());
        assertEquals("EG1", payment.transactionId());
        UUID refundId = UUID.randomUUID();
        var request = new RefundRequest("BK1", new BigDecimal("50.50"), "Ακύρωση");
        var refund = gateway.refund(request, refundId);
        assertEquals(refund, gateway.refund(request, refundId));
        assertEquals(TransactionStatus.SUCCEEDED, refund.status());
    }

    @Test
    void reconcilesCardAndIrisAfterRestartMapsErrorsAndNormalizesIdempotency() throws BookingException {
        UUID cardFailedId = UUID.randomUUID();
        UUID irisRefundedId = UUID.randomUUID();
        UUID irisUnknownId = UUID.randomUUID();
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String pelagosCreateCharge(String body, String key) throws MockServerException {
                throw new MockServerException(402, """
                        {"error":{"code":"insufficient_funds","message":"Insufficient funds"}}
                        """, "Payment Required");
            }

            @Override
            public String pelagosFindCharges(String reference) {
                if (cardFailedId.toString().equals(reference)) {
                    return """
                            {"data":[{"id":"ch_f","status":"failed","reference":"%s","currency":"eur","amount":4000,"amount_refunded":0}]}
                            """.formatted(reference);
                }
                return "{\"data\":[]}";
            }

            @Override
            public String ermisFindPayment(String reference) {
                if (irisRefundedId.toString().equals(reference)) {
                    return """
                            <apantisi><apotelesma>OK</apotelesma>
                            <synallagi kodikos="EG9" monadikos_kodikos="%s" methodos="IRIS" poso="40,00" epistrafike="40,00" nomisma="EUR" katastasi="EPISTRAFIKE"/>
                            </apantisi>
                            """.formatted(reference);
                }
                if (irisUnknownId.toString().equals(reference)) {
                    return "<apantisi><apotelesma>SFALMA</apotelesma><sfalma kodikos=\"E05\">Άγνωστη</sfalma></apantisi>";
                }
                return "<apantisi><apotelesma>SFALMA</apotelesma><sfalma kodikos=\"E05\">Άγνωστη</sfalma></apantisi>";
            }

            @Override
            public String ermisCreatePayment(String xml) {
                return """
                        <apantisi><apotelesma>OK</apotelesma>
                        <synallagi kodikos="EG2" monadikos_kodikos="%s" methodos="IRIS" poso="40,00" nomisma="EUR" katastasi="APORRIFTHIKE" aitia="ARNISI_PELATI"/>
                        </apantisi>
                        """.formatted(irisUnknownId);
            }
        };
        var freshAfterRestart = new MockPaymentGateway(client, () -> NOW, millis -> { });
        org.junit.jupiter.api.Assertions.assertTrue(freshAfterRestart.hasNoPaymentEffect(cardFailedId));
        org.junit.jupiter.api.Assertions.assertTrue(freshAfterRestart.hasNoPaymentEffect(irisRefundedId));
        org.junit.jupiter.api.Assertions.assertFalse(freshAfterRestart.hasNoPaymentEffect(irisUnknownId));

        var cardFailure = assertThrows(BookingException.class, () -> freshAfterRestart.charge(
                new PaymentRequest("BK1", new BigDecimal("40.00"), PaymentMethodType.CARD), UUID.randomUUID()));
        assertEquals(BookingException.Reason.PAYMENT_FAILED, cardFailure.reason());
        org.junit.jupiter.api.Assertions.assertTrue(cardFailure.getMessage().contains("Ανεπαρκές"));

        var irisFailure = assertThrows(BookingException.class, () -> freshAfterRestart.charge(
                new PaymentRequest("BK1", new BigDecimal("40.0"), PaymentMethodType.IRIS), irisUnknownId));
        assertEquals(BookingException.Reason.PAYMENT_FAILED, irisFailure.reason());
        org.junit.jupiter.api.Assertions.assertTrue(irisFailure.getMessage().contains("πελάτη"));

        org.junit.jupiter.api.Assertions.assertFalse(freshAfterRestart.hasNoPaymentEffect(
                cardFailedId, gr.tuc.tuclines.model.booking.TransactionType.CHARGE,
                PaymentMethodType.IRIS, new BigDecimal("40.00")));
        org.junit.jupiter.api.Assertions.assertFalse(freshAfterRestart.hasNoPaymentEffect(
                cardFailedId, gr.tuc.tuclines.model.booking.TransactionType.REFUND,
                PaymentMethodType.CARD, new BigDecimal("40.00")));
    }

    @Test
    void aFreshGatewayLooksUpCardAndIrisAndReversesOnlyTheOriginalCapture() throws BookingException {
        UUID cardAttempt = UUID.randomUUID();
        UUID irisAttempt = UUID.randomUUID();
        UUID cardReversal = UUID.randomUUID();
        UUID irisReversal = UUID.randomUUID();
        var refunds = new ArrayList<String>();
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String pelagosFindCharges(String reference) {
                assertEquals(cardAttempt.toString(), reference);
                return """
                        {"data":[{"id":"ch_2","status":"succeeded","reference":"%s",
                                  "currency":"eur","amount":12550,"amount_refunded":0}]}
                        """.formatted(reference);
            }

            @Override
            public String ermisFindPayment(String reference) {
                assertEquals(irisAttempt.toString(), reference);
                return irisResponse(irisAttempt, "EGKRITHIKE");
            }

            @Override
            public String pelagosCreateRefund(String body, String key) {
                assertEquals("ch_2", SimpleJson.parseObject(body).get("charge"));
                assertEquals(cardReversal.toString(), key);
                refunds.add(key);
                return """
                        {"id":"re_2","status":"succeeded","charge":"ch_2","currency":"eur","amount":12550}
                        """;
            }

            @Override
            public String ermisRefund(String code, String xml) {
                assertEquals("EG1", code);
                org.junit.jupiter.api.Assertions.assertTrue(xml.contains(irisReversal.toString()));
                refunds.add(irisReversal.toString());
                return """
                        <apantisi><apotelesma>OK</apotelesma>
                        <epistrofi kodikos="ER2" monadikos_kodikos="%s" pliromi="EG1" poso="125,50"/>
                        </apantisi>
                        """.formatted(irisReversal);
            }
        };
        var first = new MockPaymentGateway(client, () -> NOW);
        var card = new PaymentRequest("BK1", new BigDecimal("125.50"), PaymentMethodType.CARD);
        var iris = new PaymentRequest("BK2", new BigDecimal("125.50"), PaymentMethodType.IRIS);

        var capturedCard = first.findCharge(card, cardAttempt).orElseThrow();
        var capturedIris = first.findCharge(iris, irisAttempt).orElseThrow();
        assertEquals("ch_2", capturedCard.transactionId());
        assertEquals("EG1", capturedIris.transactionId());

        var afterRestart = new MockPaymentGateway(client, () -> NOW.plusMinutes(6));
        assertEquals(TransactionStatus.SUCCEEDED, afterRestart.reverseRecoveredCharge(card, capturedCard, cardReversal).status());
        assertEquals(TransactionStatus.SUCCEEDED, afterRestart.reverseRecoveredCharge(iris, capturedIris, irisReversal).status());
        assertEquals(List.of(cardReversal.toString(), irisReversal.toString()), refunds);
    }

    @Test
    void hasNoRefundEffectQueriesProviderAfterRestart() throws Exception {
        var amountRefunded = new java.util.concurrent.atomic.AtomicInteger(0);
        MockServerClient client = new MockServerClient("http://localhost", "k", 5) {
            @Override
            public String pelagosGetCharge(String id) {
                return "{\"id\":\"" + id + "\",\"currency\":\"eur\",\"amount\":12550,\"amount_refunded\":"
                        + amountRefunded.get() + "}";
            }
        };
        var ship = new gr.tuc.tuclines.model.network.Ship("S1", "Κύδων", java.time.Duration.ofHours(1));
        var route = new gr.tuc.tuclines.model.network.Route("R1",
                java.time.LocalTime.of(9, 0), java.time.Duration.ofHours(8), "1234567",
                NOW.toLocalDate(), NOW.toLocalDate().plusDays(30), Boolean.TRUE,
                new gr.tuc.tuclines.model.network.Port("CHQ", "Χανιά", "Κρητικό", BigDecimal.ZERO),
                new gr.tuc.tuclines.model.network.Port("PIR", "Πειραιάς", "Σαρωνικός", BigDecimal.ZERO),
                ship);
        var trip = route.scheduleTrip("T1", NOW.plusDays(2), NOW.plusDays(2).plusHours(8), ship);
        var customer = new gr.tuc.tuclines.model.users.Customer("cust", "pass", "Πελάτης", "c@tuc.gr",
                null, null, gr.tuc.tuclines.model.operations.ChannelType.EMAIL);
        var booking = new gr.tuc.tuclines.model.booking.Booking("BK-REF", trip, NOW, NOW.plusMinutes(5));
        customer.addBooking(booking);
        var ticket = new gr.tuc.tuclines.model.booking.PassengerTicket("BK-REF-1", "Πελάτης", "ID1",
                gr.tuc.tuclines.model.booking.PassengerCategory.ADULT,
                gr.tuc.tuclines.model.network.SeatCategory.DECK);
        ticket.setPrice(new BigDecimal("125.50"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        booking.addTicket(ticket);
        var charge = new gr.tuc.tuclines.model.booking.Payment("ch_9",
                gr.tuc.tuclines.model.booking.TransactionType.CHARGE, new BigDecimal("125.50"), NOW);
        charge.setStatus(TransactionStatus.SUCCEEDED);
        booking.confirmPayment(charge);

        var afterRestart = new MockPaymentGateway(client, () -> NOW.plusMinutes(10));
        UUID refundAttempt = UUID.randomUUID();
        org.junit.jupiter.api.Assertions.assertTrue(afterRestart.hasNoRefundEffect(
                booking, refundAttempt, PaymentMethodType.CARD, new BigDecimal("125.50")));

        amountRefunded.set(12550);
        org.junit.jupiter.api.Assertions.assertFalse(afterRestart.hasNoRefundEffect(
                booking, refundAttempt, PaymentMethodType.CARD, new BigDecimal("125.50")));
    }

    @Test
    void restoreSucceedsAfterOfflineChargeIsRefundedWhileLiveGatewayActive() throws Exception {
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.TEN);
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.TEN);
        Ship ship = new Ship("KYD", "Κύδων", java.time.Duration.ofHours(2));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 10));
        Route route = new Route("R1", java.time.LocalTime.of(21, 0), java.time.Duration.ofHours(9),
                "1111111", NOW.toLocalDate(), NOW.toLocalDate().plusDays(10), Boolean.TRUE, chq, pir, ship);
        var trip = route.scheduleTrip("T-OFF", NOW.plusDays(1), NOW.plusDays(1).plusHours(9), ship);
        var booking = new Booking("BK-OFF-1", trip, NOW, NOW.plusMinutes(5));
        var stubCharge = new Payment("SIM-CHG-1", TransactionType.CHARGE, new BigDecimal("22.00"), NOW);
        stubCharge.setStatus(TransactionStatus.SUCCEEDED);
        // gatewayName == null (offline/stub charge)
        booking.confirmPayment(stubCharge);

        // Even if a legacy JSON file had gatewayName != null on the simulated refund:
        var refund = new Payment("SIM-REF-1", TransactionType.REFUND, new BigDecimal("22.00"), NOW.plusMinutes(1));
        refund.setStatus(TransactionStatus.SUCCEEDED);
        refund.setGatewayName("PelagosPay");
        booking.addPayment(refund);

        var client = new MockServerClient("http://localhost", "test-key", 1) { };
        var gateway = new MockPaymentGateway(client, () -> NOW.plusMinutes(2));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> gateway.restore(booking, PaymentMethodType.CARD));
    }

    @Test
    void mixedOfflineChargeAndLiveUpgradeRefundsFullAmountAndRestoresSimRefund() throws Exception {
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.TEN);
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.TEN);
        Ship ship = new Ship("KYD", "Κύδων", java.time.Duration.ofHours(2));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 10));
        Route route = new Route("R1", java.time.LocalTime.of(21, 0), java.time.Duration.ofHours(9),
                "1111111", NOW.toLocalDate(), NOW.toLocalDate().plusDays(10), Boolean.TRUE, chq, pir, ship);
        var trip = route.scheduleTrip("T-MIX", NOW.plusDays(1), NOW.plusDays(1).plusHours(9), ship);
        var booking = new Booking("BK-MIX-1", trip, NOW, NOW.plusMinutes(5));
        var stubCharge = new Payment("SIM-CHG-1", TransactionType.CHARGE, new BigDecimal("50.00"), NOW);
        stubCharge.setStatus(TransactionStatus.SUCCEEDED);
        booking.confirmPayment(stubCharge);
        var liveCharge = new Payment("ch_live_1", TransactionType.CHARGE, new BigDecimal("20.00"), NOW.plusMinutes(1));
        liveCharge.setStatus(TransactionStatus.SUCCEEDED);
        liveCharge.setGatewayName("PelagosPay");
        booking.addPayment(liveCharge);

        var refundedAmounts = new ArrayList<String>();
        var client = new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String pelagosCreateRefund(String body, String key) {
                refundedAmounts.add(SimpleJson.parseObject(body).get("amount").toString());
                return """
                        {"id":"re_mix","status":"succeeded","charge":"ch_live_1","currency":"eur","amount":2000}
                        """;
            }
        };
        var gateway = new MockPaymentGateway(client, () -> NOW.plusMinutes(2));
        gateway.restore(booking, PaymentMethodType.CARD);
        var receipt = gateway.refund(new gr.tuc.tuclines.interfaces.RefundRequest(
                "BK-MIX-1", new BigDecimal("70.00"), "Ακύρωση"), UUID.randomUUID());
        assertEquals(TransactionStatus.SUCCEEDED, receipt.status());
        assertEquals(new BigDecimal("70.00"), receipt.amount());
        assertEquals(List.of("2000"), refundedAmounts);

        // Restoring after a SIM- refund alongside a live charge must not throw.
        var simRefund = new Payment("SIM-REF-MIX", TransactionType.REFUND, new BigDecimal("50.00"), NOW.plusMinutes(3));
        simRefund.setStatus(TransactionStatus.SUCCEEDED);
        simRefund.setGatewayName("PelagosPay");
        booking.addPayment(simRefund);
        var gateway2 = new MockPaymentGateway(client, () -> NOW.plusMinutes(4));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> gateway2.restore(booking, PaymentMethodType.CARD));
    }

    private static String irisResponse(UUID reference, String status) {
        return """
                <apantisi><apotelesma>OK</apotelesma><synallagi kodikos="EG1"
                monadikos_kodikos="%s" methodos="IRIS" katastasi="%s" poso="125,50" nomisma="EUR"/>
                </apantisi>
                """.formatted(reference, status);
    }
}
