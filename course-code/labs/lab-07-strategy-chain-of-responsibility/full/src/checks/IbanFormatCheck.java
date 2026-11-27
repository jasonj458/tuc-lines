package checks;
import model.TransferRequest;

public class IbanFormatCheck extends BaseCheck {
    private boolean isValid(String iban){
        return iban != null && iban.startsWith("GR") && iban.length() >= 10;
    }
    @Override
    protected boolean apply(TransferRequest req) {
        return isValid(req.getFromIban()) && isValid(req.getToIban());
    }
    @Override
    protected String failMessage() { return "Invalid IBAN format"; }
}