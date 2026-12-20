package gr.tuc.tuclines.integration;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import com.google.gson.JsonObject;
import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/** Χρεώσεις με τα δοκιμαστικά μέσα του μαθήματος, με επανάληψη μόνο στην ίδια αναφορά. */
public final class MockPaymentGateway implements PaymentService {
    private static final String DEMO_CARD = "4000000000000002";
    private static final String DEMO_MOBILE = "6912345600";

    private final MockServerClient client;
    private final Supplier<LocalDateTime> clock;
    private final int demoCardExpiryYear = LocalDate.now().getYear() + 2;
    private final Map<String, Ledger> ledgers = new ConcurrentHashMap<>();
    private final Map<UUID, ChargeAttempt> charges = new ConcurrentHashMap<>();
    private final Map<UUID, RefundAttempt> refunds = new ConcurrentHashMap<>();

    public MockPaymentGateway(MockServerClient client, Supplier<LocalDateTime> clock) {
        this.client = client;
        this.clock = clock;
    }

    @Override
    public String origin(PaymentMethodType method) {
        return method == PaymentMethodType.CARD ? "PelagosPay" : "ErmisGate";
    }

    @Override
    public void restore(Booking booking, PaymentMethodType method) {
        var ledger = new Ledger();
        for (var payment : booking.getPayments()) {
            if (payment.getStatus() != TransactionStatus.SUCCEEDED) {
                continue;
            }
            if (payment.getTransactionType() == TransactionType.CHARGE) {
                for (PaymentMethodType type : PaymentMethodType.values()) {
                    if (origin(type).equals(payment.getGatewayName())) {
                        ledger.charges.add(new Balance(payment.getTransactionId(), type, payment.getAmount()));
                    }
                }
            } else if (payment.getTransactionType() == TransactionType.REFUND && payment.getGatewayName() != null) {
                try {
                    allocate(ledger, payment.getAmount()).forEach(part ->
                            part.balance().remaining = part.balance().remaining.subtract(part.amount()));
                } catch (BookingException invalidHistory) {
                    throw new IllegalStateException("Άκυρο ιστορικό επιστροφών της " + booking.getBookingCode(),
                            invalidHistory);
                }
            }
        }
        if (!ledger.charges.isEmpty()) {
            ledgers.put(booking.getBookingCode(), ledger);
        }
    }

    @Override
    public PaymentReceipt charge(PaymentRequest request, UUID id) throws BookingException {
        var attempt = charges.computeIfAbsent(id, ignored -> new ChargeAttempt(request));
        if (!attempt.request.equals(request)) {
            throw unresolved();
        }
        var ledger = ledgers.computeIfAbsent(request.bookingCode(), ignored -> new Ledger());
        synchronized (ledger) {
            if (attempt.receipt != null) {
                return attempt.receipt;
            }
            String reference = id.toString();
            GatewayCharge result = request.method() == PaymentMethodType.CARD
                    ? chargeCard(request, reference) : chargeIris(request, reference);
            if (result.status() == TransactionStatus.SUCCEEDED) {
                ledger.charges.add(new Balance(result.id(), request.method(), request.amount()));
            }
            // Ο πάροχος χρησιμοποιεί πραγματικό χρόνο. Η επιβεβαίωση ανήκει στο κοινό ρολόι της εφαρμογής.
            attempt.receipt = new PaymentReceipt(result.id(), request.bookingCode(), request.amount(), request.method(),
                    result.status(), clock.get());
            return attempt.receipt;
        }
    }

    @Override
    public RefundReceipt refund(RefundRequest request, UUID id) throws BookingException {
        var attempt = refunds.computeIfAbsent(id, ignored -> new RefundAttempt(request));
        if (!attempt.request.equals(request)) {
            throw unresolved();
        }
        var ledger = ledgers.get(request.bookingCode());
        if (ledger == null) {
            throw failed("Δεν βρέθηκε χρέωση προς επιστροφή.");
        }
        synchronized (ledger) {
            if (attempt.receipt != null) {
                return attempt.receipt;
            }
            if (attempt.parts == null) {
                attempt.parts = allocate(ledger, request.amount());
            }
            for (int i = attempt.completed; i < attempt.parts.size(); i++) {
                RefundPart part = attempt.parts.get(i);
                if (part.balance().remaining.compareTo(part.amount()) < 0) {
                    throw unresolved();
                }
                String reference = id + "-" + i;
                try {
                    if (part.balance().method == PaymentMethodType.CARD) {
                        refundCard(part, reference);
                    } else {
                        refundIris(part, reference);
                    }
                } catch (BookingException failure) {
                    if (attempt.completed > 0) {
                        throw unresolved();
                    }
                    throw failure;
                }
                part.balance().remaining = part.balance().remaining.subtract(part.amount());
                attempt.completed++;
            }
            attempt.receipt = new RefundReceipt(id.toString(), request.bookingCode(), request.amount(),
                    TransactionStatus.SUCCEEDED, clock.get());
            return attempt.receipt;
        }
    }

    @Override
    public boolean hasNoPaymentEffect(UUID id) throws BookingException {
        ChargeAttempt attempt = charges.get(id);
        if (attempt == null) {
            return false;
        }
        synchronized (ledgers.get(attempt.request.bookingCode())) {
            if (attempt.receipt != null && attempt.receipt.status() == TransactionStatus.FAILED) {
                return true;
            }
            String reference = id.toString();
            PaymentRequest request = attempt.request;
            if (request.method() == PaymentMethodType.IRIS) {
                return invoke(() -> parseIris(client.ermisFindPayment(reference), reference, request.amount()))
                        .status() == TransactionStatus.FAILED;
            }
            return invoke(() -> {
                Object response = SimpleJson.parse(client.pelagosFindCharges(reference));
                Object items = response instanceof Map<?, ?> page ? page.get("data") : response;
                if (!(items instanceof List<?> list) || list.size() != 1
                        || !(list.get(0) instanceof Map<?, ?> charge)) {
                    return false;
                }
                GatewayCharge result = parseCard(charge, reference, request.amount());
                return result.status() == TransactionStatus.FAILED
                        || request.amount().compareTo(cents(charge.get("amount_refunded"))) == 0;
            });
        }
    }

    private GatewayCharge chargeCard(PaymentRequest request, String reference) throws BookingException {
        var card = new JsonObject();
        card.addProperty("number", DEMO_CARD);
        card.addProperty("exp_month", 12);
        card.addProperty("exp_year", demoCardExpiryYear);
        card.addProperty("cvc", "123");
        card.addProperty("holder_name", "TUC LINES TEST");
        var body = new JsonObject();
        body.add("card", card);
        body.addProperty("currency", "eur");
        body.addProperty("amount", request.amount().movePointRight(2).longValueExact());
        body.addProperty("reference", reference);
        String payload = body.toString();
        return invoke(() -> parseCard(SimpleJson.parseObject(client.pelagosCreateCharge(payload, reference)),
                reference, request.amount()));
    }

    private GatewayCharge chargeIris(PaymentRequest request, String reference) throws BookingException {
        String payload = """
                <pliromi><monadikos_kodikos>%s</monadikos_kodikos><methodos>IRIS</methodos>
                <poso>%s</poso><nomisma>EUR</nomisma><iris><kinito>%s</kinito></iris></pliromi>
                """.formatted(reference, xmlAmount(request.amount()), DEMO_MOBILE);
        GatewayCharge result = invoke(() -> parseIris(client.ermisCreatePayment(payload), reference, request.amount()));
        for (int poll = 0; poll < 6 && result.status() == TransactionStatus.PENDING; poll++) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw unresolved();
            }
            String transaction = result.id();
            result = invoke(() -> parseIris(client.ermisGetPayment(transaction), reference, request.amount()));
            requireEqual(transaction, result.id());
        }
        if (result.status() == TransactionStatus.PENDING) {
            throw unresolved();
        }
        return result;
    }

    private void refundCard(RefundPart part, String reference) throws BookingException {
        var body = new JsonObject();
        body.addProperty("charge", part.balance().id);
        body.addProperty("amount", part.amount().movePointRight(2).longValueExact());
        String payload = body.toString();
        invoke(() -> {
            var result = SimpleJson.parseObject(client.pelagosCreateRefund(payload, reference));
            requireEqual(part.balance().id, result.get("charge"));
            requireEqual("eur", result.get("currency"));
            requireAmount(part.amount(), cents(result.get("amount")));
            requireEqual("succeeded", result.get("status"));
            return requiredId(result.get("id"));
        });
    }

    private void refundIris(RefundPart part, String reference) throws BookingException {
        String payload = """
                <epistrofi><monadikos_kodikos>%s</monadikos_kodikos><poso>%s</poso></epistrofi>
                """.formatted(reference, xmlAmount(part.amount()));
        invoke(() -> {
            Element result = ermisElement(client.ermisRefund(part.balance().id, payload), "epistrofi");
            requireEqual(reference, result.getAttribute("monadikos_kodikos"));
            requireEqual(part.balance().id, result.getAttribute("pliromi"));
            requireAmount(part.amount(), decimal(result.getAttribute("poso")));
            return requiredId(result.getAttribute("kodikos"));
        });
    }

    private static GatewayCharge parseCard(Map<?, ?> reply, String reference, BigDecimal amount)
            throws BookingException {
        requireEqual(reference, reply.get("reference"));
        requireEqual("eur", reply.get("currency"));
        requireAmount(amount, cents(reply.get("amount")));
        String status = String.valueOf(reply.get("status"));
        return new GatewayCharge(requiredId(reply.get("id")), switch (status) {
            case "succeeded" -> TransactionStatus.SUCCEEDED;
            case "failed" -> TransactionStatus.FAILED;
            case "pending" -> TransactionStatus.PENDING;
            default -> throw unresolved();
        });
    }

    private static GatewayCharge parseIris(String xml, String reference, BigDecimal amount)
            throws BookingException, IOException, ParserConfigurationException, SAXException {
        Element transaction = ermisElement(xml, "synallagi");
        requireEqual(reference, transaction.getAttribute("monadikos_kodikos"));
        requireEqual("IRIS", transaction.getAttribute("methodos"));
        requireEqual("EUR", transaction.getAttribute("nomisma"));
        requireAmount(amount, decimal(transaction.getAttribute("poso")));
        return new GatewayCharge(requiredId(transaction.getAttribute("kodikos")), switch (transaction.getAttribute("katastasi")) {
            case "EGKRITHIKE", "MERIKI_EPISTROFI", "EPISTRAFIKE" -> TransactionStatus.SUCCEEDED;
            case "APORRIFTHIKE", "ELIXE" -> TransactionStatus.FAILED;
            case "EKKREMEI" -> TransactionStatus.PENDING;
            default -> throw unresolved();
        });
    }

    private static Element ermisElement(String xml, String name)
            throws BookingException, IOException, ParserConfigurationException, SAXException {
        Element root = MockXml.parse(xml);
        requireEqual("apantisi", root.getTagName());
        var result = root.getElementsByTagName("apotelesma").item(0);
        if (result != null && "SFALMA".equals(result.getTextContent().strip())
                && root.getElementsByTagName("sfalma").item(0) instanceof Element error) {
            String code = error.getAttribute("kodikos");
            if (List.of("E01", "E02", "E03", "E04", "E06", "E07", "E09").contains(code)) {
                throw failed("Ο πάροχος απέρριψε το αίτημα πληρωμής.");
            }
            throw unresolved();
        }
        if (result == null || !"OK".equals(result.getTextContent().strip())
                || !(root.getElementsByTagName(name).item(0) instanceof Element element)) {
            throw unresolved();
        }
        return element;
    }

    private static List<RefundPart> allocate(Ledger ledger, BigDecimal amount) throws BookingException {
        var plan = new ArrayList<RefundPart>();
        BigDecimal left = amount;
        for (int i = ledger.charges.size() - 1; i >= 0 && left.signum() > 0; i--) {
            Balance charge = ledger.charges.get(i);
            BigDecimal part = charge.remaining.min(left);
            if (part.signum() > 0) {
                plan.add(new RefundPart(charge, part));
                left = left.subtract(part);
            }
        }
        if (left.signum() > 0) {
            throw failed("Το ποσό επιστροφής υπερβαίνει τις επιβεβαιωμένες χρεώσεις.");
        }
        return plan;
    }

    private static <T> T invoke(Call<T> call) throws BookingException {
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return call.run();
            } catch (MockServerException failure) {
                if (failure.getStatus() == 402) {
                    throw failed("Η πληρωμή απορρίφθηκε από τον πάροχο.");
                }
                if (!failure.isTransient()) {
                    break;
                }
            } catch (ParserConfigurationException | RuntimeException | IOException | SAXException invalid) {
                // Το ίδιο αναγνωριστικό παραμένει ακόμη και όταν η απάντηση είναι κομμένη.
            }
        }
        throw unresolved();
    }

    private static BigDecimal cents(Object data) {
        return new BigDecimal(data.toString()).movePointLeft(2);
    }

    private static BigDecimal decimal(String data) {
        return new BigDecimal(data.replace(',', '.'));
    }

    private static String xmlAmount(BigDecimal amount) {
        return amount.setScale(2).toPlainString().replace('.', ',');
    }

    private static String requiredId(Object value) throws BookingException {
        if (!(value instanceof String text) || text.isBlank()) {
            throw unresolved();
        }
        return text;
    }

    private static void requireEqual(Object expected, Object actual) throws BookingException {
        if (!expected.equals(actual)) {
            throw unresolved();
        }
    }

    private static void requireAmount(BigDecimal expected, BigDecimal actual) throws BookingException {
        if (expected.compareTo(actual) != 0) {
            throw unresolved();
        }
    }

    private static BookingException failed(String message) {
        return new BookingException(message, Reason.PAYMENT_FAILED);
    }

    private static BookingException unresolved() {
        return new BookingException("Η συναλλαγή χρειάζεται επιβεβαίωση από τον πάροχο.", Reason.PAYMENT_UNRESOLVED);
    }

    private interface Call<T> {
        T run() throws MockServerException, BookingException, IOException, ParserConfigurationException, SAXException;
    }

    private record GatewayCharge(String id, TransactionStatus status) { }
    private record RefundPart(Balance balance, BigDecimal amount) { }

    private static final class Ledger {
        final List<Balance> charges = new ArrayList<>();
    }

    private static final class Balance {
        final String id;
        final PaymentMethodType method;
        BigDecimal remaining;

        Balance(String id, PaymentMethodType method, BigDecimal remaining) {
            this.id = id;
            this.method = method;
            this.remaining = remaining;
        }
    }

    private static final class ChargeAttempt {
        final PaymentRequest request;
        PaymentReceipt receipt;

        ChargeAttempt(PaymentRequest request) {
            this.request = request;
        }
    }

    private static final class RefundAttempt {
        final RefundRequest request;
        List<RefundPart> parts;
        int completed;
        RefundReceipt receipt;

        RefundAttempt(RefundRequest request) {
            this.request = request;
        }
    }
}
