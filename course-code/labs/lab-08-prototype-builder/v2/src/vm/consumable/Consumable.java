package vm.consumable;

/**
 * Ένα αναλώσιμο της μηχανής ροφημάτων (υλικό ή συστατικό).
 * Prototype: φτιάχνουμε νέο αντικείμενο αντιγράφοντας ένα που ήδη υπάρχει.
 */
public abstract class Consumable {

	private String name;
	private int quantity;

	public Consumable(String name, int q) {
		this.setName(name);
		this.setQuantity(q);
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public int getQuantity() {
		return quantity;
	}

	public void setQuantity(int quantity) {
		this.quantity = quantity;
	}

	// TODO (Βήμα 1α): προσθέστε στη δήλωση της κλάσης (πάνω) το: implements Cloneable

	/** Επιστρέφει ένα αντίγραφο αυτού του αντικειμένου. Είναι έτοιμη. */
	@Override
	public Consumable clone() {
		try {
			return (Consumable) super.clone();
		} catch (CloneNotSupportedException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * Παίρνει ένα μέρος από το αναλώσιμο.
	 * Το μέρος είναι αντίγραφο με ποσότητα quantity.
	 * Η ποσότητα αυτού του αντικειμένου μειώνεται κατά quantity.
	 */
	public Consumable getPart(int quantity) {
		// TODO (Βήμα 1β)
		// 1. part = ένα αντίγραφο του εαυτού μου
		// 2. το part παίρνει ποσότητα quantity
		// 3. η ποσότητά μου μειώνεται κατά quantity
		// 4. επιστρέφω το part (αντί για null)
		return null;
	}
}
