package lab.af.dao.dao;

public class NetDAOFactory extends DAOFactory {

    private static final String remoteUrl = "https://example.com/api/vm/recipes";

    @Override
    public RecipeDAO getRecipeDAO() {
        return new NetRecipeDao(remoteUrl);
    }
}
