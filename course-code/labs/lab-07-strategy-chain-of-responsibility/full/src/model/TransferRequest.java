package model;

public class TransferRequest {
    public enum Rail { LOCAL, SEPA, SWIFT }
    
    private String fromIban, toIban;
    private double amount;
    private Rail rail;

    public TransferRequest(String fromIban, String toIban, double amount, Rail rail) {
        this.fromIban = fromIban;
        this.toIban = toIban;
        this.amount = amount;
        this.rail = rail;
    }
    public String getFromIban(){ return fromIban; }
    public String getToIban(){ return toIban; }
    public double getAmount(){ return amount; }
    public Rail getRail(){ return rail; }
	
    public void setFromIban(String fromIban) {
		this.fromIban = fromIban;
	}
	public void setToIban(String toIban) {
		this.toIban = toIban;
	}
	public void setAmount(double amount) {
		this.amount = amount;
	}
	public void setRail(Rail rail) {
		this.rail = rail;
	}
    
    
}