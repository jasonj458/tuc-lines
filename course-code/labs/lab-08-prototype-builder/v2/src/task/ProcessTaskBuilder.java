package task;

/**
 * Φτιάχνει ProcessTask. Η 1η παράμετρος είναι ο φάκελος εργασίας.
 * Η εντολή (command) μπαίνει πρώτη στη λίστα των παραμέτρων.
 */
public class ProcessTaskBuilder extends TaskBuilder {

	@Override
	public Task build() {
		// TODO (Βήμα 5α)
		// 1. directory = η 1η παράμετρος (params)
		// 2. βγάζω την 1η παράμετρο από τα params
		// 3. βάζω το command ΠΡΩΤΟ στα params
		// 4. φτιάχνω την εργασία:
		//    new ProcessTask(id, command, description, duration, directory)
		// 5. της δίνω τα params και την επιστρέφω (αντί για null)
		return null;
	}
}
