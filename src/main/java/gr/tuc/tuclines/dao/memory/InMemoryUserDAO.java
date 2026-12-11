package gr.tuc.tuclines.dao.memory;

import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.users.User;

/** In-memory {@link UserDAO}. */
final class InMemoryUserDAO extends InMemoryDAO<User> implements UserDAO {
}
