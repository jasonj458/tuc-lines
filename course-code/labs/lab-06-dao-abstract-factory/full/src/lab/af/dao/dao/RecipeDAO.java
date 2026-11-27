package lab.af.dao.dao;

import java.util.List;

import lab.af.dao.recipe.Recipe;

public interface RecipeDAO {
    List<Recipe> loadRecipes();
    boolean storeRecipe(Recipe recipe);
    boolean deleteRecipe(int code);
}
