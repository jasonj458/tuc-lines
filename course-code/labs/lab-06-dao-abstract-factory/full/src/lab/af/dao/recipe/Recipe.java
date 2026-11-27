package lab.af.dao.recipe;

import java.util.*;

import lab.af.dao.exceptions.MalformedRecipeException;

public class Recipe {
    private String name;
    private int code;
    private int cost;    
    private boolean active;
    private String type;
    private LinkedList<RecipeStep> steps;
   

    public String getName() {
        return name;
    }

    public int getCost() {
        return cost;
    }

    public String getType() {
        return type;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCost(int cost) {
        this.cost = cost;
    }

    public void setType(String type) {
        this.type = type;
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public Recipe() {
        this.active=true;
        this.steps = new LinkedList<>();                
        type = "DefaultDrink";
    }

    public Recipe(String name) {
        this();
        this.name = name;
    }

    public Recipe(String name, int code) {
        this(name);
        this.code = code;
    }

    public Recipe(int code){
        this();
        this.code=code;
    }

    public Recipe(String name, int code, int cost) {
        this(name,code);
        this.cost = cost;

    }

    public Recipe(String name, int code, int cost, String type) {
        this(name, code, cost);
        this.type = type;
    }

    public void addStep(RecipeStep step) {
        this.steps.add(step);
    }

    public boolean isEnabled() {
        return active;
    }

    public void enable() {
        this.active = true;
    }

    public void disable(){
        this.active=false;
    }

    public boolean hasMoreSteps() {
        return false;
    }

    public RecipeStep getNextStep() {      
            return null;      
    }

    public void unMarshal(String recipeTxt) throws MalformedRecipeException {
    	System.out.println("\nUnmarshaling Recipe from text: ");
    	System.out.println("|----------------------------------------------------------|");
    	System.out.println(recipeTxt);
    	System.out.println("|----------------------------------------------------------|");
    	// Write code to parse string and create a recipe
    }
    
    public String marshal() {
        // Write code to marshal a recipe into a string
        return null;
    }
    

    public void print(){
        System.out.println(this.type + ": "+ this.name + ", Price: " + this.cost);
        for (RecipeStep step : steps) {
            step.print();
        }
    }

}