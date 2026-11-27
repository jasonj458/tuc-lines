package lab.mvc.vm.model.consumable;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;


public class ProcessedIngredient extends Ingredient {
	
	private HashMap<String, Ingredient> ingredients;

	public ProcessedIngredient(String name) {
		super(name, 0);
		ingredients = new HashMap<String, Ingredient>();		
	}
	
	public void resetIngredients() {
		ingredients = new HashMap<String, Ingredient>();
	}
	
	public void addIngredient(Ingredient i){
		ingredients.put(i.getName(), i);
		this.setQuantity(this.getQuantity()+i.getQuantity());
	}
	
	@Override
	public String getName(){
		String name= super.getName()+"(";

		for (Ingredient ing : ingredients.values())
			name += ing.getName()+",";

		name = name.substring(0,name.length()-1);
		name +=")";
		return name;
	}

	@Override
	public ProcessedIngredient clone() throws CloneNotSupportedException {
		ProcessedIngredient cons = (ProcessedIngredient) super.clone();
		cons.resetIngredients();
		for (Ingredient ig : ingredients.values())
			cons.addIngredient((Ingredient)ig.clone());
		return cons;
	}
	

}
