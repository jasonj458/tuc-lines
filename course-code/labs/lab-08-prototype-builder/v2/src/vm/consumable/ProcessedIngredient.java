package vm.consumable;

import java.util.LinkedList;

/**
 * Ένα συστατικό που φτιάχτηκε από άλλα συστατικά,
 * π.χ. mixed(hot(Water),Coffee,Sugar).
 */
public class ProcessedIngredient extends Ingredient {

	private LinkedList<Ingredient> ingredients;

	public ProcessedIngredient(String name) {
		super(name, 0);
		ingredients = new LinkedList<Ingredient>();
	}

	public void addIngredient(Ingredient i) {
		ingredients.add(i);
		this.setQuantity(this.getQuantity() + i.getQuantity());
	}

	/** Όνομα της μορφής: name(συστατικό1,συστατικό2,...) */
	@Override
	public String getName() {
		String name = super.getName() + "(";
		for (Ingredient ing : ingredients)
			name += ing.getName() + ",";
		name = name.substring(0, name.length() - 1);
		name += ")";
		return name;
	}

	@Override
	public ProcessedIngredient clone() {
		ProcessedIngredient copy = (ProcessedIngredient) super.clone();

		// TODO (Βήμα 2)
		// 1. το copy παίρνει ΝΕΑ, άδεια λίστα στο πεδίο ingredients
		// 2. για κάθε συστατικό της δικής μου λίστας:
		//    βάζω στη λίστα του copy ένα αντίγραφό του (clone)

		return copy;
	}
}
