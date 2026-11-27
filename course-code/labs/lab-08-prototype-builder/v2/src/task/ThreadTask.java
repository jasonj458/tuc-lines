package task;

import java.util.List;

/** Εργασία που εκτελείται σε νήμα (thread). Δίνεται έτοιμη. */
public class ThreadTask extends Task implements Runnable {

	private int priority;   // 1 (χαμηλή) έως 10 (υψηλή)

	public ThreadTask(int id, String command, String description, int duration, int priority) {
		super(id, command, description, duration);
		this.priority = priority;
	}

	public int getPriority() {
		return priority;
	}

	@Override
	public void execute() {
		print();
		System.out.println("  -> thread, priority=" + priority + ", params=" + getParams());
		Thread t = new Thread(this);
		t.setPriority(priority);
		t.start();
	}

	@Override
	public void run() {
		runTask(getcommand(), getParams());
	}

	private void runTask(String cmd, List<String> parameters) {
		switch (cmd) {
		case "print":
			// parameters: [μήνυμα, πόσες φορές]
			int loops = Integer.parseInt(parameters.get(1));
			for (int i = 0; i < loops; i++) {
				System.out.println(parameters.get(0));
			}
			break;
		default:
			System.out.println("Command not supported!");
		}
	}
}
