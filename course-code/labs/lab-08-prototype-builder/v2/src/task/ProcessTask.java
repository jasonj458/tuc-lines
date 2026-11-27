package task;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

/** Εργασία που εκτελείται σε ξεχωριστή διεργασία (process). Δίνεται έτοιμη. */
public class ProcessTask extends Task {

	private String directory;   // ο φάκελος όπου τρέχει η εντολή

	public ProcessTask(int id, String command, String description, int duration, String directory) {
		super(id, command, description, duration);
		this.directory = directory;
	}

	public String getDirectory() {
		return directory;
	}

	@Override
	public void execute() {
		print();
		System.out.println("  -> process, directory=" + directory + ", params=" + getParams());

		// getParams(): [εντολή, όρισμα1, όρισμα2, ...]
		ProcessBuilder processBuilder = new ProcessBuilder();
		processBuilder.directory(new File(directory));
		processBuilder.command(getParams());
		processBuilder.redirectErrorStream(true);

		try {
			Process process = processBuilder.start();
			BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
			String line;
			while ((line = reader.readLine()) != null) {
				System.out.println(line);
			}
			int exitCode = process.waitFor();
			System.out.println("Exit code: " + exitCode);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
}
