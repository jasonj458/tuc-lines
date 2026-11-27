package main;

import vm.consumable.Consumable;
import vm.consumable.Liquid;
import vm.consumable.Powder;
import vm.consumable.ProcessedIngredient;

public class PrototypeDemo {

	public static void main(String[] args) {
		// Ζεστό νερό 50ml
		ProcessedIngredient hot = new ProcessedIngredient("hot");
		hot.addIngredient(new Liquid("Water", 50));

		// Το ρόφημα: ζεστό νερό + καφές 5gr + ζάχαρη 10gr
		ProcessedIngredient drink = new ProcessedIngredient("mixed");
		drink.addIngredient(hot);
		drink.addIngredient(new Powder("Coffee", 5));
		drink.addIngredient(new Powder("Sugar", 10));

		System.out.println("Drink: " + drink.getQuantity() + " of " + drink.getName());

		// TODO (Βήμα 1γ): σβήστε τις δύο γραμμές με τα /* και */ για να τρέξει και ο υπόλοιπος κώδικας
		/*
		Consumable part = drink.getPart(20);
		System.out.println("--- Step 1: getPart(20)");
		System.out.println("Drink: " + drink.getQuantity() + " of " + drink.getName());
		System.out.println("Part : " + part.getQuantity() + " of " + part.getName());

		// Βάζουμε γάλα ΜΟΝΟ στο μέρος που πήραμε
		((ProcessedIngredient) part).addIngredient(new Liquid("Milk", 10));
		System.out.println("--- Step 2: add Milk to the part");
		System.out.println("Drink: " + drink.getQuantity() + " of " + drink.getName());
		System.out.println("Part : " + part.getQuantity() + " of " + part.getName());
		*/
	}
}
