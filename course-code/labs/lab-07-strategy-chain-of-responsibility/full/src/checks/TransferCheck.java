package checks;
import model.TransferRequest;

public interface TransferCheck {
    void setNext(TransferCheck next);
    void handle(TransferRequest req) throws IllegalStateException;
}