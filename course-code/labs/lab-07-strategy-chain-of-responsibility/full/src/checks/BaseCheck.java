package checks;
import model.TransferRequest;

public abstract class BaseCheck implements TransferCheck {
    private TransferCheck next;
    @Override
    public void setNext(TransferCheck n){ this.next = n; }

    @Override
    public void handle(TransferRequest req){
        if (!apply(req)) throw new IllegalStateException(failMessage());
        if (next != null) next.handle(req);
    }
    protected abstract boolean apply(TransferRequest req);
    protected abstract String failMessage();
}