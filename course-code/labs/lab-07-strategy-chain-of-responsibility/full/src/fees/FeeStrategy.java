package fees;
import model.TransferRequest;

public interface FeeStrategy {
    double computeFee(TransferRequest req);
}