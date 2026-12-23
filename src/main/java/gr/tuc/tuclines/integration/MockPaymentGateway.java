package gr.tuc.tuclines.integration;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
import gr.tuc.tuclines.model.booking.Payment;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/** Χρεώσεις με τα δοκιμαστικά μέσα του μαθήματος, με επανάληψη μόνο στην ίδια αναφορά. */
public final class MockPaymentGateway implements PaymentService {
    private static final String DEMO_CARD = "4000000000000002";
    private static final String DEMO_MOBILE = "6912345600";

    private final MockServerClient client;
    private final Supplier<LocalDateTime> clock;
    private final Sleeper sleeper;
    private final Map<String, Ledger> ledgers = new ConcurrentHashMap<>();
    private final Map<UUID, ChargeAttempt> charges = new ConcurrentHashMap<>();
    private final Map<UUID, RefundAttempt> refunds = new ConcurrentHashMap<>();
    /** Υπόλοιπο προσομοιωμένης χρέωσης ανά κράτηση (εκτέλεση χωρίς κλειδί mock server). */
    private final Map<String, BigDecimal> simulatedRemaining = new ConcurrentHashMap<>();

    public MockPaymentGateway(MockServerClient client, Supplier<LocalDateTime> clock) {
        this(client, clock, Thread::sleep);
    }

    MockPaymentGateway(MockServerClient client, Supplier<LocalDateTime> clock, Sleeper sleeper) {
        this.client = Objects.requireNonNull(client, "client");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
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
                if (payment.getGatewayName() == null) {
                    simulatedRemaining.merge(booking.getBookingCode(), payment.getAmount(), BigDecimal::add); // δεν πέρασε από πάροχο
                }
                for (PaymentMethodType type : PaymentMethodType.values()) {
                    if (origin(type).equals(payment.getGatewayName())) {
                        ledger.charges.add(new Balance(payment.getTransactionId(), type, payment.getAmount()));
                    }
                }
            } else if (payment.getTransactionType() == TransactionType.REFUND) {
                boolean simRefund = payment.getGatewayName() == null
                        || (payment.getTransactionId() != null && payment.getTransactionId().startsWith("SIM-"));
                if (simRefund) {
                    simulatedRemaining.computeIfPresent(booking.getBookingCode(),
                            (k, rem) -> rem.subtract(payment.getAmount()).max(BigDecimal.ZERO));
                    continue;
                }
                if (ledger.charges.isEmpty() && simulatedRemaining.containsKey(booking.getBookingCode())) {
                    simulatedRemaining.computeIfPresent(booking.getBookingCode(),
                            (k, rem) -> rem.subtract(payment.getAmount()).max(BigDecimal.ZERO));
                    continue;
                }
                try {
                    if (payment.getReverses() != null) {
                        var original = ledger.charges.stream().filter(balance ->
                                balance.id.equals(payment.getReverses().getTransactionId())).findFirst()
                                .orElseThrow(() -> new IllegalStateException("Λείπει η χρέωση προς αντιλογισμό."));
                        if (original.remaining.compareTo(payment.getAmount()) < 0) {
                            throw new IllegalStateException("Ο αντιλογισμός υπερβαίνει την αρχική χρέωση.");
                        }
                        original.remaining = original.remaining.subtract(payment.getAmount());
                        continue;
                    }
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
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(id, "id");
        if (refunds.containsKey(id)) {
            throw unresolved();
        }
        var attempt = charges.computeIfAbsent(id, ignored -> new ChargeAttempt(request));
        if (!samePaymentRequest(attempt.request, request)) {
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
            if (result.status() == TransactionStatus.SUCCEEDED
                    && ledger.charges.stream().noneMatch(b -> b.id.equals(result.id()))) {
                ledger.charges.add(new Balance(result.id(), request.method(), request.amount()));
            }
            // Ο πάροχος χρησιμοποιεί πραγματικό χρόνο. Η επιβεβαίωση ανήκει στο κοινό ρολόι της εφαρμογής.
            var receipt = new PaymentReceipt(result.id(), request.bookingCode(), request.amount(), request.method(),
                    result.status(), clock.get());
            if (result.status() == TransactionStatus.SUCCEEDED || result.status() == TransactionStatus.FAILED) {
                attempt.receipt = receipt;
            }
            if (result.status() == TransactionStatus.FAILED && result.failureMessage() != null) {
                throw failed(result.failureMessage());
            }
            return receipt;
        }
    }

    @Override
    public RefundReceipt refund(RefundRequest request, UUID id) throws BookingException {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(id, "id");
        if (charges.containsKey(id)) {
            throw unresolved();
        }
        var attempt = refunds.computeIfAbsent(id, ignored -> new RefundAttempt(request));
        if (!sameRefundRequest(attempt.request, request)) {
            throw unresolved();
        }
        var ledger = ledgers.get(request.bookingCode());
        if (ledger == null && simulatedRemaining.containsKey(request.bookingCode())) {
            // Η χρέωση έγινε όσο η εφαρμογή έτρεχε χωρίς mock server: επιστρέφεται κι αυτή προσομοιωμένα.
            simulatedRemaining.computeIfPresent(request.bookingCode(),
                    (k, rem) -> rem.subtract(request.amount()).max(BigDecimal.ZERO));
            return new RefundReceipt("SIM-" + id, request.bookingCode(), request.amount(),
                    TransactionStatus.SUCCEEDED, clock.get());
        }
        if (ledger == null) {
            throw failed("Δεν βρέθηκε χρέωση προς επιστροφή.");
        }
        synchronized (ledger) {
            if (attempt.receipt != null) {
                return attempt.receipt;
            }
            BigDecimal simRem = simulatedRemaining.getOrDefault(request.bookingCode(), BigDecimal.ZERO);
            BigDecimal liveAvail = ledger.charges.stream()
                    .map(b -> b.remaining)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal livePart = request.amount();
            BigDecimal simPart = BigDecimal.ZERO;
            if (request.amount().compareTo(liveAvail) > 0 && simRem.signum() > 0
                    && request.amount().compareTo(liveAvail.add(simRem)) <= 0) {
                livePart = liveAvail;
                simPart = request.amount().subtract(liveAvail);
            }
            if (attempt.parts == null) {
                attempt.parts = livePart.signum() > 0 ? allocate(ledger, livePart) : List.of();
            }
            for (int i = attempt.completed; i < attempt.parts.size(); i++) {
                RefundPart part = attempt.parts.get(i);
                if (part.balance().remaining.compareTo(part.amount()) < 0) {
                    throw unresolved();
                }
                String reference = id + "-" + i;
                try {
                    if (part.balance().method == PaymentMethodType.CARD) {
                        refundCard(part, reference, request.reason());
                    } else {
                        refundIris(part, reference, request.reason());
                    }
                } catch (BookingException failure) {
                    if (attempt.completed > 0) {
                        throw unresolved(failure);
                    }
                    throw failure;
                }
                part.balance().remaining = part.balance().remaining.subtract(part.amount());
                attempt.completed++;
            }
            if (simPart.signum() > 0) {
                BigDecimal deducted = simPart;
                simulatedRemaining.computeIfPresent(request.bookingCode(),
                        (k, rem) -> rem.subtract(deducted).max(BigDecimal.ZERO));
            }
            String txId = livePart.signum() == 0 ? "SIM-" + id : id.toString();
            attempt.receipt = new RefundReceipt(txId, request.bookingCode(), request.amount(),
                    TransactionStatus.SUCCEEDED, clock.get());
            return attempt.receipt;
        }
    }

    @Override
    public boolean supportsChargeLookup() {
        return true;
    }

    @Override
    public Optional<PaymentReceipt> findCharge(PaymentRequest request, UUID id) throws BookingException {
        String reference = id.toString();
        var ledger = ledgers.computeIfAbsent(request.bookingCode(), ignored -> new Ledger());
        synchronized (ledger) {
            var known = charges.get(id);
            if (known != null && !samePaymentRequest(known.request, request)) {
                throw unresolved();
            }
            GatewayCharge found = request.method() == PaymentMethodType.CARD
                    ? lookupCardCharge(reference, request.amount()) : lookupIrisCharge(reference, request.amount());
            if (found == null || found.status() != TransactionStatus.SUCCEEDED) {
                return Optional.empty();
            }
            PaymentReceipt receipt = known != null && known.receipt != null
                    && known.receipt.status() == TransactionStatus.SUCCEEDED
                    && found.id().equals(known.receipt.transactionId())
                    ? known.receipt : new PaymentReceipt(found.id(), request.bookingCode(), request.amount(),
                            request.method(), TransactionStatus.SUCCEEDED, clock.get());
            if (ledger.charges.stream().noneMatch(balance -> balance.id.equals(found.id())
                    && balance.method == request.method())) {
                ledger.charges.add(new Balance(found.id(), request.method(), request.amount()));
            }
            return Optional.of(receipt);
        }
    }

    private GatewayCharge lookupCardCharge(String reference, BigDecimal amount) throws BookingException {
        return invoke(() -> {
            Object response = SimpleJson.parse(client.pelagosFindCharges(reference));
            Object items = response instanceof Map<?, ?> page ? page.get("data") : response;
            if (!(items instanceof List<?> list) || list.size() != 1
                    || !(list.get(0) instanceof Map<?, ?> charge)) {
                return null;
            }
            GatewayCharge result = parseCard(charge, reference, amount);
            if (charge.get("amount_refunded") != null && cents(charge.get("amount_refunded")).signum() > 0) {
                if (amount.compareTo(cents(charge.get("amount_refunded"))) == 0) {
                    return null;
                }
                throw unresolved();
            }
            return result;
        });
    }

    private GatewayCharge lookupIrisCharge(String reference, BigDecimal amount) throws BookingException {
        return invoke(() -> {
            String xml = client.ermisFindPayment(reference);
            Element root = MockXml.parse(xml);
            if (root.getElementsByTagName("sfalma").item(0) instanceof Element error
                    && "E05".equals(error.getAttribute("kodikos"))) {
                return null;
            }
            Element transaction = ermisElement(xml, "synallagi");
            String refunded = transaction.getAttribute("epistrafike");
            if ("EPISTRAFIKE".equals(transaction.getAttribute("katastasi"))
                    || (!refunded.isBlank() && decimal(refunded).signum() > 0)) {
                return null;
            }
            return parseIris(xml, reference, amount);
        });
    }

    @Override
    public RefundReceipt reverseRecoveredCharge(PaymentRequest request, PaymentReceipt capture, UUID reversalId)
            throws BookingException {
        if (!request.bookingCode().equals(capture.bookingCode()) || request.method() != capture.method()
                || request.amount().compareTo(capture.amount()) != 0
                || capture.status() != TransactionStatus.SUCCEEDED || capture.transactionId().isBlank()) {
            throw unresolved();
        }
        var ledger = ledgers.computeIfAbsent(request.bookingCode(), ignored -> new Ledger());
        synchronized (ledger) {
            var part = new RefundPart(new Balance(capture.transactionId(), capture.method(), capture.amount()),
                    capture.amount());
            String reference = reversalId.toString();
            String reason = "Αντιλογισμός πληρωμής χωρίς έκδοση";
            try {
                if (capture.method() == PaymentMethodType.CARD) {
                    refundCard(part, reference, reason);
                } else {
                    refundIris(part, reference, reason);
                }
            } catch (BookingException failure) {
                if (!isFullyReversed(capture)) {
                    throw failure;
                }
            }
            ledger.charges.stream().filter(balance -> balance.method == capture.method()
                    && balance.id.equals(capture.transactionId())).forEach(balance -> balance.remaining = BigDecimal.ZERO);
            return new RefundReceipt(reference, request.bookingCode(), capture.amount(),
                    TransactionStatus.SUCCEEDED, clock.get());
        }
    }

    private boolean isFullyReversed(PaymentReceipt capture) throws BookingException {
        return invoke(() -> {
            if (capture.method() == PaymentMethodType.CARD) {
                var charge = SimpleJson.parseObject(client.pelagosGetCharge(capture.transactionId()));
                requireEqual(capture.transactionId(), charge.get("id"));
                requireEqual("eur", charge.get("currency"));
                requireAmount(capture.amount(), cents(charge.get("amount")));
                Object refunded = charge.get("amount_refunded");
                return refunded != null && capture.amount().compareTo(cents(refunded)) == 0;
            }
            Element transaction = ermisElement(client.ermisGetPayment(capture.transactionId()), "synallagi");
            requireEqual(capture.transactionId(), transaction.getAttribute("kodikos"));
            requireEqual("IRIS", transaction.getAttribute("methodos"));
            requireEqual("EUR", transaction.getAttribute("nomisma"));
            requireAmount(capture.amount(), decimal(transaction.getAttribute("poso")));
            String refunded = transaction.getAttribute("epistrafike");
            return "EPISTRAFIKE".equals(transaction.getAttribute("katastasi")) && !refunded.isBlank()
                    && capture.amount().compareTo(decimal(refunded)) == 0;
        });
    }

    @Override
    public boolean hasNoPaymentEffect(UUID id) throws BookingException {
        return hasNoPaymentEffect(id, null, null, null);
    }

    @Override
    public boolean hasNoRefundEffect(Booking booking, UUID attemptId, PaymentMethodType method, BigDecimal amount)
            throws BookingException {
        Objects.requireNonNull(attemptId, "attemptId");
        RefundAttempt refund = refunds.get(attemptId);
        if (refund != null && refund.receipt != null) {
            return refund.receipt.status() == TransactionStatus.FAILED;
        }
        if (booking == null || method == null) {
            return false;
        }
        List<Payment> succeededCharges = booking.getPayments().stream()
                .filter(p -> p.getTransactionType() == TransactionType.CHARGE
                        && p.getStatus() == TransactionStatus.SUCCEEDED
                        && p.getTransactionId() != null && !p.getTransactionId().isBlank())
                .toList();
        if (succeededCharges.isEmpty()) {
            return false;
        }
        BigDecimal providerRefunded = BigDecimal.ZERO;
        for (Payment chargePayment : succeededCharges) {
            providerRefunded = providerRefunded.add(invoke(() -> {
                if (method == PaymentMethodType.CARD) {
                    var charge = SimpleJson.parseObject(client.pelagosGetCharge(chargePayment.getTransactionId()));
                    Object refunded = charge.get("amount_refunded");
                    return refunded == null ? BigDecimal.ZERO : cents(refunded);
                }
                Element transaction = ermisElement(client.ermisGetPayment(chargePayment.getTransactionId()), "synallagi");
                String refunded = transaction.getAttribute("epistrafike");
                return refunded == null || refunded.isBlank() ? BigDecimal.ZERO : decimal(refunded);
            }));
        }
        BigDecimal recordedRefunded = booking.getPayments().stream()
                .filter(p -> p.getTransactionType() == TransactionType.REFUND
                        && p.getStatus() == TransactionStatus.SUCCEEDED)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return providerRefunded.compareTo(recordedRefunded) == 0;
    }

    @Override
    public boolean hasNoPaymentEffect(UUID id, TransactionType type, PaymentMethodType method, BigDecimal amount)
            throws BookingException {
        Objects.requireNonNull(id, "id");
        String reference = id.toString();
        if (type == TransactionType.REFUND) {
            RefundAttempt refund = refunds.get(id);
            if (refund != null && refund.receipt != null && refund.receipt.status() == TransactionStatus.FAILED) {
                return true;
            }
            return false;
        }
        ChargeAttempt attempt = charges.get(id);
        if (attempt == null) {
            if (method == PaymentMethodType.CARD) {
                return hasNoPelagosChargeEffect(reference, amount);
            }
            if (method == PaymentMethodType.IRIS) {
                return hasNoErmisChargeEffect(reference, amount);
            }
            return hasNoPelagosChargeEffect(reference, amount) || hasNoErmisChargeEffect(reference, amount);
        }
        var ledger = ledgers.computeIfAbsent(attempt.request.bookingCode(), ignored -> new Ledger());
        synchronized (ledger) {
            if (attempt.receipt != null && attempt.receipt.status() == TransactionStatus.FAILED) {
                return true;
            }
            PaymentRequest request = attempt.request;
            if (request.method() == PaymentMethodType.IRIS) {
                return hasNoErmisChargeEffect(reference, request.amount());
            }
            return hasNoPelagosChargeEffect(reference, request.amount());
        }
    }

    private boolean hasNoPelagosChargeEffect(String reference, BigDecimal expectedAmount) throws BookingException {
        return invoke(() -> {
            Object response = SimpleJson.parse(client.pelagosFindCharges(reference));
            Object items = response instanceof Map<?, ?> page ? page.get("data") : response;
            if (!(items instanceof List<?> list) || list.size() != 1
                    || !(list.get(0) instanceof Map<?, ?> charge)) {
                return false;
            }
            BigDecimal amount = expectedAmount != null ? expectedAmount : cents(charge.get("amount"));
            GatewayCharge result = parseCard(charge, reference, amount);
            return result.status() == TransactionStatus.FAILED
                    || (charge.get("amount_refunded") != null
                            && amount.compareTo(cents(charge.get("amount_refunded"))) == 0);
        });
    }

    private boolean hasNoErmisChargeEffect(String reference, BigDecimal expectedAmount) throws BookingException {
        return invoke(() -> {
            String xml = client.ermisFindPayment(reference);
            Element root = MockXml.parse(xml);
            requireEqual("apantisi", root.getTagName());
            var resultNode = root.getElementsByTagName("apotelesma").item(0);
            if (resultNode != null && "SFALMA".equals(resultNode.getTextContent().strip())
                    && root.getElementsByTagName("sfalma").item(0) instanceof Element error) {
                if ("E05".equals(error.getAttribute("kodikos"))) {
                    return false;
                }
            }
            Element transaction = ermisElement(xml, "synallagi");
            requireEqual(reference, transaction.getAttribute("monadikos_kodikos"));
            requireEqual("IRIS", transaction.getAttribute("methodos"));
            requireEqual("EUR", transaction.getAttribute("nomisma"));
            BigDecimal poso = decimal(transaction.getAttribute("poso"));
            if (expectedAmount != null) {
                requireAmount(expectedAmount, poso);
            }
            String status = transaction.getAttribute("katastasi");
            if ("APORRIFTHIKE".equals(status) || "ELIXE".equals(status)) {
                return true;
            }
            if ("EPISTRAFIKE".equals(status)) {
                String refunded = transaction.getAttribute("epistrafike");
                return !refunded.isBlank() && poso.compareTo(decimal(refunded)) == 0;
            }
            return false;
        });
    }

    private GatewayCharge chargeCard(PaymentRequest request, String reference) throws BookingException {
        var card = new JsonObject();
        card.addProperty("number", DEMO_CARD);
        card.addProperty("exp_month", 12);
        card.addProperty("exp_year", clock.get().getYear() + 2);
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
                sleeper.sleep(500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw unresolved(interrupted);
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

    private void refundCard(RefundPart part, String reference, String reason) throws BookingException {
        var body = new JsonObject();
        body.addProperty("charge", part.balance().id);
        body.addProperty("amount", part.amount().movePointRight(2).longValueExact());
        if (reason != null && !reason.isBlank()) {
            body.addProperty("reason", reason.strip());
        }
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

    private void refundIris(RefundPart part, String reference, String reason) throws BookingException {
        String reasonTag = reason == null || reason.isBlank()
                ? "" : "<aitiologia>" + MockXml.escape(reason.strip()) + "</aitiologia>";
        String payload = """
                <epistrofi><monadikos_kodikos>%s</monadikos_kodikos><poso>%s</poso>%s</epistrofi>
                """.formatted(reference, xmlAmount(part.amount()), reasonTag);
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
        TransactionStatus mapped = switch (status) {
            case "succeeded" -> TransactionStatus.SUCCEEDED;
            case "failed" -> TransactionStatus.FAILED;
            case "pending" -> TransactionStatus.PENDING;
            default -> throw unresolved();
        };
        return new GatewayCharge(requiredId(reply.get("id")), mapped, null);
    }

    private static GatewayCharge parseIris(String xml, String reference, BigDecimal amount)
            throws BookingException, IOException, ParserConfigurationException, SAXException {
        Element transaction = ermisElement(xml, "synallagi");
        requireEqual(reference, transaction.getAttribute("monadikos_kodikos"));
        requireEqual("IRIS", transaction.getAttribute("methodos"));
        requireEqual("EUR", transaction.getAttribute("nomisma"));
        requireAmount(amount, decimal(transaction.getAttribute("poso")));
        String katastasi = transaction.getAttribute("katastasi");
        String aitia = transaction.getAttribute("aitia");
        return switch (katastasi) {
            case "EGKRITHIKE" -> new GatewayCharge(requiredId(transaction.getAttribute("kodikos")),
                    TransactionStatus.SUCCEEDED, null);
            case "APORRIFTHIKE", "ELIXE" -> new GatewayCharge(requiredId(transaction.getAttribute("kodikos")),
                    TransactionStatus.FAILED, irisFailureMessage(katastasi, aitia));
            case "EKKREMEI" -> new GatewayCharge(requiredId(transaction.getAttribute("kodikos")),
                    TransactionStatus.PENDING, null);
            default -> throw unresolved();
        };
    }

    private static String irisFailureMessage(String katastasi, String aitia) {
        return switch (aitia) {
            case "ARNISI_PELATI" -> "Η πληρωμή IRIS απορρίφθηκε από τον πελάτη.";
            case "ANEPARKES_YPOLOIPO" -> "Ανεπαρκές υπόλοιπο στον λογαριασμό IRIS.";
            case "LIXI_PROTHESMIAS" -> "Η προθεσμία έγκρισης της πληρωμής IRIS έληξε.";
            default -> "ELIXE".equals(katastasi)
                    ? "Η πληρωμή IRIS έληξε πριν εγκριθεί."
                    : "Η πληρωμή IRIS απορρίφθηκε από τον πάροχο.";
        };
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
        Throwable lastFailure = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return call.run();
            } catch (MockServerException failure) {
                lastFailure = failure;
                int status = failure.getStatus();
                if (status == 400 || status == 401 || status == 402 || status == 404) {
                    throw failed(pelagosFailureMessage(status, failure.getBody()));
                }
                if (!failure.isTransient()) {
                    break;
                }
            } catch (ParserConfigurationException | RuntimeException | IOException | SAXException invalid) {
                lastFailure = invalid;
                // Το ίδιο αναγνωριστικό παραμένει ακόμη και όταν η απάντηση είναι κομμένη.
            }
        }
        throw unresolved(lastFailure);
    }

    private static String pelagosFailureMessage(int status, String body) {
        if (body != null && !body.isBlank()) {
            try {
                var parsed = SimpleJson.parseObject(body);
                if (parsed.get("error") instanceof Map<?, ?> error) {
                    String code = String.valueOf(error.get("code"));
                    return switch (code) {
                        case "insufficient_funds" -> "Ανεπαρκές υπόλοιπο στην κάρτα.";
                        case "expired_card" -> "Η κάρτα έχει λήξει.";
                        case "card_declined" -> "Η κάρτα απορρίφθηκε από την τράπεζα.";
                        case "invalid_number", "invalid_expiry", "invalid_cvc" -> "Μη έγκυρα στοιχεία κάρτας.";
                        case "resource_missing" -> "Η συναλλαγή δεν βρέθηκε στον πάροχο.";
                        default -> "Η πληρωμή απορρίφθηκε από τον πάροχο (" + code + ").";
                    };
                }
            } catch (RuntimeException ignored) {
                // Αγνοούμε μη-JSON σώμα σφάλματος.
            }
        }
        return status == 401 ? "Αποτυχία ταυτοποίησης με τον πάροχο πληρωμών."
                : "Η πληρωμή απορρίφθηκε από τον πάροχο.";
    }

    private static BigDecimal cents(Object data) {
        if (!(data instanceof Number) && !(data instanceof String)) {
            throw new IllegalArgumentException("Μη έγκυρο ποσό σε λεπτά.");
        }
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

    private static BookingException unresolved(Throwable cause) {
        return new BookingException("Η συναλλαγή χρειάζεται επιβεβαίωση από τον πάροχο.",
                Reason.PAYMENT_UNRESOLVED, cause);
    }

    private static boolean samePaymentRequest(PaymentRequest first, PaymentRequest second) {
        return Objects.equals(first.bookingCode(), second.bookingCode())
                && first.method() == second.method()
                && first.amount().compareTo(second.amount()) == 0;
    }

    private static boolean sameRefundRequest(RefundRequest first, RefundRequest second) {
        return Objects.equals(first.bookingCode(), second.bookingCode())
                && Objects.equals(first.reason(), second.reason())
                && first.amount().compareTo(second.amount()) == 0;
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private interface Call<T> {
        T run() throws MockServerException, BookingException, IOException, ParserConfigurationException, SAXException;
    }

    private record GatewayCharge(String id, TransactionStatus status, String failureMessage) { }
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
