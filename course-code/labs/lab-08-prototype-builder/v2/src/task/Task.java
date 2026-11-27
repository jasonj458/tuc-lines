package task;

import java.util.List;

public abstract class Task {
    private int id;
    private String command;
    private String description;
    private List<String> params;
    private int duration;

    public Task(int id, String command, String description, int duration) {
        this.id = id;
        this.command = command;
        this.description = description;
        this.duration = duration;

    }

    public int getId() {
        return id;
    }

    public String getcommand() {
        return command;
    }

    public String getDescription() {
        return description;
    }

    public void setParams(List<String> params) {
		this.params = params;
	}

	public List<String> getParams() {
        return params;
    }

    public int getDuration() {
        return duration;
    }

    public void print() {
    	System.out.println("Task ID:"+id+" command:"+command+"  desc:"+description);
    }
    
    public abstract void execute();
}
