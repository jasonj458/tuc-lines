package lab.mvc.vm.controller;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import lab.mvc.vm.model.consumable.Ingredient;
import lab.mvc.vm.model.consumable.Liquid;
import lab.mvc.vm.model.consumable.Powder;
import lab.mvc.vm.model.recipe.Recipe;
import lab.mvc.vm.model.recipe.RecipeManager;
import lab.mvc.vm.view.RecipeEditor;

public class AppController extends WindowAdapter implements ActionListener, ItemListener{
	
	RecipeManager rMgr;
	Recipe recipe_model;
	RecipeEditor recipe_view;
	
	
	public AppController(RecipeEditor view, Recipe model) {
		rMgr = new RecipeManager();
		recipe_model = model;
		recipe_view = view;
		recipe_view.getRbuilder().addButtonObserver(this);
		recipe_view.getRbuilder().addComboObserver(this);
		recipe_view.getRviewer().addButtonObserver(this);
		recipe_view.addWindowObserver(this);
	}

	@Override
	public void actionPerformed(ActionEvent e) {
		switch (e.getActionCommand()) {
			case "Add":
				Ingredient ing;
				if (recipe_view.getRbuilder().getSelectedIngredientType().equals("POWDERS"))
					ing = new Powder(recipe_view.getRbuilder().getIngredient(), recipe_view.getRbuilder().getQuantity());
				else
					ing = new Liquid(recipe_view.getRbuilder().getIngredient(), recipe_view.getRbuilder().getQuantity());
				recipe_model.addIngredient(ing);
				recipe_view.getRbuilder().resetQuantity();
				recipe_view.getRbuilder().showIngredients(recipe_model.getIngredients());
				break;
			case "Show":
				recipe_model.setName(recipe_view.getRbuilder().getRecipeName());
				recipe_model.setCost(recipe_view.getRbuilder().getRecipeCost());
				recipe_model.setCode(recipe_view.getRbuilder().getRecipeCode());
				recipe_view.getRviewer().setRecipeText(recipe_model.marshal());
				break;
			case "Save":
				try {
					rMgr.storeRecipe(recipe_model);					
					recipe_view.showDialogMessage("Recipe saved!");
				} catch (Exception ex) {
					recipe_view.showDialogMessage("Recipe could not be saved!");
				}
				break;
		}
	}

	@Override
	public void itemStateChanged(ItemEvent arg0) {
		recipe_view.getRbuilder().loadTypeIngredients();
	}
	
	@Override
	public void windowClosing(WindowEvent event) {
		      System.out.println("Exit Window Application");
		      System.exit(0);
	}
	
	
	public static void main(String[] args) {
		RecipeEditor view = new RecipeEditor();
		Recipe model = new Recipe();		
		AppController ctlr = new AppController(view,model);
	}
}
