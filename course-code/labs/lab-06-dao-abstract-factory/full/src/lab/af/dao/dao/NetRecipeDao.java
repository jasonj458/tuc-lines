package lab.af.dao.dao;
import java.util.LinkedList;
import java.util.List;

import lab.af.dao.recipe.Recipe;

public class NetRecipeDao implements RecipeDAO {

    private String netUrl;

    public NetRecipeDao(String url) {
        this.netUrl = url;
    }

    @Override
    public List<Recipe> loadRecipes() {
        List<Recipe> rList = new LinkedList<Recipe>();
        // Simulate recipe creation...
        Recipe r100 = new Recipe(100);
        rList.add(r100);
        Recipe r200 = new Recipe(200);
        rList.add(r200);

        System.out.println("2 Recipes downloaded from network address " + netUrl);
        return rList;
    }

    @Override
    public boolean storeRecipe(Recipe recipe) {
        // Code to remotely store the recipe
        return true;
    }

    @Override
    public boolean deleteRecipe(int code) {
        // Code to remotely delete the recipe
        return true;
    }
}
