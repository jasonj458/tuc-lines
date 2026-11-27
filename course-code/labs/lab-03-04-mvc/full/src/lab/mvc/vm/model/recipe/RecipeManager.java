package lab.mvc.vm.model.recipe;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import lab.mvc.vm.model.exceptions.MalformedRecipeException;

public class RecipeManager {
    private static final String RECIPES_FOLDER = "recipes";

    private String recipesFolder;
    private int numOfEnabled;
    private boolean loaded;
    private HashMap<Integer,Recipe> recipes;

    public RecipeManager() {
        this(RECIPES_FOLDER);
    }

    public RecipeManager(String recipesFolder) {
        this.recipesFolder = recipesFolder;
        this.recipes = new HashMap<>();
        this.numOfEnabled =0;
        this.loaded=false;
    }

    /* Loads every recipe file found in the recipes folder. Each file is named after the recipe code. */
    public void loadRecipes(){
        this.recipes.clear();
        File folder = new File(recipesFolder);
        File[] files = folder.listFiles();
        if (files != null) {
            for (File fileEntry : files) {
                if (fileEntry.isFile() && !fileEntry.isHidden()) {
                    try {
                        Recipe r = this.loadRecipe(fileEntry);
                        this.recipes.put(r.getCode(),r);
                    } catch (MalformedRecipeException ex) {
                        System.out.println("Could not load recipe " + fileEntry.getName() + ": " + ex.getMessage());
                    }
                }
            }
        } else {
            System.out.println("Could not read recipes folder " + recipesFolder);
        }
        this.loaded=true;
    }

    /* Writes the recipe to the recipes folder and keeps it in memory. */
    public boolean storeRecipe(Recipe recipe) {
        File folder = new File(recipesFolder);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            System.out.println("Could not create recipes folder " + recipesFolder);
            return false;
        }
        File rFile = new File(folder, String.valueOf(recipe.getCode()));
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(rFile))) {
            writer.write(recipe.marshal());
        } catch (IOException e) {
            System.out.println("Could not store recipe " + recipe.getCode());
            return false;
        }
        this.recipes.put(recipe.getCode(), recipe);
        return true;
    }

    /* Deletes the recipe file and removes the recipe from memory. */
    public boolean deleteRecipe(int code) {
        File rFile = new File(recipesFolder, String.valueOf(code));
        if (rFile.isFile() && rFile.delete()) {
            this.recipes.remove(code);
            System.out.println("Recipe " + code + " deleted.");
            return true;
        } else {
            System.out.println("Could not find recipe " + code + " to delete.");
            return false;
        }
    }

    private Recipe loadRecipe(File rFile) throws MalformedRecipeException {
        Recipe recipe;
        try {
            recipe = new Recipe(Integer.parseInt(rFile.getName()));
        } catch (NumberFormatException ex) {
            throw new MalformedRecipeException("Bad Recipe Code: " + rFile.getName());
        }
        StringBuilder fileText = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(rFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (fileText.length() > 0) {
                    fileText.append("\n");
                }
                fileText.append(line);
            }
        } catch (IOException ex) {
            throw new MalformedRecipeException("Recipe " + rFile.getName() + " could not be read.");
        }
        recipe.unMarshal(fileText.toString());
        return recipe;
    }

    public int getNumOfEnabled() {
        return numOfEnabled;
    }

    public Recipe getRecipe(Integer code){
        if (!loaded){
            this.loadRecipes();
        }
        return recipes.get(code);
    }

    public List<Recipe> getRecipes(){
        if (!loaded){
            this.loadRecipes();
        }
        return new ArrayList<>(this.recipes.values());
    }

}
