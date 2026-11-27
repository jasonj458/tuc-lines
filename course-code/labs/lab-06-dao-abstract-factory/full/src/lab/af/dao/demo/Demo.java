package lab.af.dao.demo;

import lab.af.dao.recipe.Recipe;
import lab.af.dao.recipe.RecipeManager;

public class Demo {

	public static void main(String[] args) {
		try {
			RecipeManager rManager = new RecipeManager();
			rManager.loadRecipes();
			System.out.println("\nPlease Choose a Drink:");
			for (Recipe r: rManager.getRecipes()) {
				System.out.println(r.getCode());
			}
		
		}catch (Exception e) {
			e.printStackTrace();
		}
	}

}
