package vm.consumable;

public class Cup extends Material {
	private Cup innerCup;

	public Cup(String name, int quantity) {
		super(name, quantity);
	}

	public void addCup(Cup cup){
		if (this.innerCup==null){
			this.innerCup=cup;
		}else{
			this.innerCup.addCup(cup);
		}
	}


}
