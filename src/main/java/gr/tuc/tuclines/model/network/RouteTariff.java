package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

import java.math.BigDecimal;

public class RouteTariff {

    private final TariffCategoryType categoryType;
    private final String categoryName;
    private final Season season;
    private BigDecimal basePrice;
    private BigDecimal residentDiscountPct;
    private Route owner;

    public RouteTariff(TariffCategoryType categoryType, String categoryName, Season season, BigDecimal basePrice,
            BigDecimal residentDiscountPct) {
        this.categoryType = Require.present(categoryType, "categoryType");
        this.categoryName = Require.text(categoryName, "categoryName");
        this.season = Require.present(season, "season");
        this.basePrice = Require.present(basePrice, "basePrice");
        this.residentDiscountPct = residentDiscountPct;
    }

    public TariffCategoryType getCategoryType() {
        return categoryType;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public Season getSeason() {
        return season;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public void setBasePrice(BigDecimal basePrice) {
        this.basePrice = Require.present(basePrice, "basePrice");
    }

    public BigDecimal getResidentDiscountPct() {
        return residentDiscountPct;
    }

    public void setResidentDiscountPct(BigDecimal residentDiscountPct) {
        this.residentDiscountPct = residentDiscountPct;
    }

    /** Package-private ownership state; access is guarded by {@link CompositionOwnership#LOCK}. */
    Route getOwner() {
        return owner;
    }

    void setOwner(Route owner) {
        this.owner = owner;
    }
}
