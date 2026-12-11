package gr.tuc.tuclines.model.network;

import java.math.BigDecimal;

public class RouteTariff {

    private final TariffCategoryType categoryType;
    private final String categoryName;
    private final Season season;
    private BigDecimal basePrice;
    private BigDecimal residentDiscountPct;

    public RouteTariff() {
        this(null, null, null, null, null);
    }

    public RouteTariff(TariffCategoryType categoryType, String categoryName, Season season, BigDecimal basePrice,
            BigDecimal residentDiscountPct) {
        this.categoryType = categoryType;
        this.categoryName = categoryName;
        this.season = season;
        this.basePrice = basePrice;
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
        this.basePrice = basePrice;
    }

    public BigDecimal getResidentDiscountPct() {
        return residentDiscountPct;
    }

    public void setResidentDiscountPct(BigDecimal residentDiscountPct) {
        this.residentDiscountPct = residentDiscountPct;
    }
}
