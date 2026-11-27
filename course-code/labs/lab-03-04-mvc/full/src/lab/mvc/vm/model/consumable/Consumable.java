package lab.mvc.vm.model.consumable;

public abstract class Consumable implements Cloneable{
	
	private String name;
	private int quantity;
	
	public Consumable(String name, int q){
		this.setName(name);
		this.setQuantity(q);
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public int getQuantity() {
		return quantity;
	}

	public void setQuantity(int quantity) {
		this.quantity = quantity;
	}

	public Consumable getPart(int quantity) {
		try{
			Consumable part = (Consumable) this.clone();
			part.setQuantity(quantity);
			this.setQuantity(this.quantity - quantity);
			return part;
		}catch (CloneNotSupportedException ex){
			ex.printStackTrace();
		}
		return null;
	}

	@Override
	public   Consumable clone() throws CloneNotSupportedException {
		return  (Consumable) super.clone();
	}

}
