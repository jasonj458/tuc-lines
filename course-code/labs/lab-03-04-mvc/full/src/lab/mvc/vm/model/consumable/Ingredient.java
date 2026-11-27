package lab.mvc.vm.model.consumable;


public abstract class Ingredient extends Consumable {

	public Ingredient(String name, int q) {
		super(name, q);		
	}
	
	public String toString() {
		return getName() + ": "+getQuantity()+ " gr";
	}

}

