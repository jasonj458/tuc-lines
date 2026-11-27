package lab.af.dao.dao;

public abstract class DAOFactory {

    private static final String ENV = "NET";

    public static DAOFactory getDAOFactory() {
        if (ENV.equalsIgnoreCase("FS")) {
            return new FsDAOFactory();
        } else if (ENV.equalsIgnoreCase("NET")) {
            return new NetDAOFactory();
        } else {
            throw new RuntimeException("Unknown Factory Type");
        }
    }

    public abstract RecipeDAO getRecipeDAO();

}
