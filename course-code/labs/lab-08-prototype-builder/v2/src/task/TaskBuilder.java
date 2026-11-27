package task;

import java.util.ArrayList;
import java.util.List;

/**
 * Builder: μαζεύει τα στοιχεία μιας εργασίας βήμα-βήμα
 * και στο τέλος τη φτιάχνει με τη build().
 */
public abstract class TaskBuilder {

	protected int id;
	protected String command;
	protected String description;
	protected int duration;
	protected List<String> params = new ArrayList<>();

	public TaskBuilder setId(int id) {
		this.id = id;
		return this;          // επιστρέφει τον ίδιο τον builder
	}

	public TaskBuilder setDuration(int duration) {
		this.duration = duration;
		return this;
	}

	public TaskBuilder setCommand(String command) {
		this.command = command;
		return this;
	}

	public TaskBuilder setDescription(String description) {
		this.description = description;
		return this;
	}

	// TODO (Βήμα 3): γράψτε τη μέθοδο setParam(String p), όπως τις παραπάνω.
	//                ΠΡΟΣΘΕΤΕΙ το p στο τέλος της λίστας params και επιστρέφει this

	/** Φτιάχνει την εργασία. Κάθε συγκεκριμένος builder ξέρει ποιο είδος. */
	public abstract Task build();
}
