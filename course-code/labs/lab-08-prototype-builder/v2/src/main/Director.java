package main;

import java.io.File;

import task.ProcessTaskBuilder;
import task.Task;
import task.ThreadTaskBuilder;

/** Director: ξέρει ΠΟΙΕΣ εργασίες θέλουμε και τις ζητάει από τους builders. */
public class Director {

	// Η εντολή java του υπολογιστή σας (δίνεται έτοιμη)
	static final String JAVA = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";

	public void createTasks() {
		// Εργασία νήματος (ThreadTask). Είναι έτοιμη.
		// TODO (Βήμα 4β): σβήστε τις δύο γραμμές με τα /* και */
		/*
		Task t1 = new ThreadTaskBuilder()
				.setId(1)
				.setDescription("Prints a message a number of times")
				.setCommand("print")
				.setParam("5")              // προτεραιότητα
				.setParam("Good Morning")   // μήνυμα
				.setParam("3")              // πόσες φορές
				.build();
		t1.execute();
		*/

		// TODO (Βήμα 5β): φτιάξτε με τον ίδιο τρόπο την εργασία διεργασίας (ProcessTask)
		//                 με ProcessTaskBuilder και εκτελέστε τη
	}

	public static void main(String[] args) {
		System.out.println("Director: creating tasks");
		new Director().createTasks();
	}
}
