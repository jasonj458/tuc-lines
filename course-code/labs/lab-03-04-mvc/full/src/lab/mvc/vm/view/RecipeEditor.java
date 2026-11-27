package lab.mvc.vm.view;

import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.event.WindowListener;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;

import lab.mvc.vm.controller.AppController;
import lab.mvc.vm.model.recipe.Recipe;

public class RecipeEditor extends JFrame {
	private RecipeBuilder rbuilder;
	private RecipeViewer rviewer;
	
	public RecipeEditor() {
		super("Recipe Editor");
		setVisible(true);
		
		//Create menu bar
		JMenuBar mbar = new JMenuBar();
		JMenu m = new JMenu("File");
		JMenuItem mi1 = new JMenuItem("Open");
		JMenuItem mi2 = new JMenuItem("Save");
		m.add(mi1);
		m.add(mi2);
		mbar.add(m);
		this.setJMenuBar(mbar);
		
		
		rbuilder = new RecipeBuilder();
		rviewer = new RecipeViewer();
		
		Container contPane = this.getContentPane();
	    contPane.add(rbuilder,BorderLayout.LINE_START);
	    contPane.add(rviewer,BorderLayout.LINE_END);
	    pack();
	}

	public void addWindowObserver(WindowListener listener) {
		this.addWindowListener(listener);
	}
	
	
	public RecipeBuilder getRbuilder() {
		return rbuilder;
	}

	public RecipeViewer getRviewer() {
		return rviewer;
	}
	
	public void showDialogMessage(String message) {
		JOptionPane.showMessageDialog(this, message);
	}
	
	
	public static void main(String[] args) {
		Recipe model = new Recipe();
		RecipeEditor view = new RecipeEditor();
		AppController ac = new AppController(view,model);
	}

}
