package task;

/** Φτιάχνει ThreadTask. Η 1η παράμετρος είναι η προτεραιότητα. */
public class ThreadTaskBuilder extends TaskBuilder {

	@Override
	public Task build() {
		// TODO (Βήμα 4α)
		// 1. priority = η 1η παράμετρος (params), ως int
		// 2. βγάζω την 1η παράμετρο από τα params
		// 3. φτιάχνω την εργασία:
		//    new ThreadTask(id, command, description, duration, priority)
		// 4. της δίνω τα params: setParams(params)
		// 5. την επιστρέφω (αντί για null)
		return null;
	}
}
