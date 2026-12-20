package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyWallet;

/**
 * Πρακτορεία στο {@code agencies.json}, μαζί με το wallet τους (τρέχουσα οφειλή και όριο
 * πίστωσης). Τα αιτήματα και οι κρατήσεις του πρακτορείου ανήκουν στην εκτέλεση.
 */
final class JsonAgencyDAO extends JsonDAO<Agency> implements AgencyDAO {

    JsonAgencyDAO(Path file) {
        super(file);
        load();
    }

    @Override
    protected String entityId(Agency agency) {
        return agency.getAgencyCode();
    }

    @Override
    protected Map<String, Object> toJson(Agency agency) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("agencyCode", agency.getAgencyCode());
        json.put("name", agency.getName());
        json.put("taxId", agency.getTaxId());
        json.put("agencyServiceCode", agency.getAgencyServiceCode());
        json.put("commissionRate", decimal(agency.getCommissionRate()));
        json.put("isActive", agency.getIsActive());
        json.put("currentDebt", decimal(agency.getWallet().getCurrentDebt()));
        json.put("creditLimit", decimal(agency.getWallet().getCreditLimit()));
        return json;
    }

    @Override
    protected Agency fromJson(Map<String, Object> json) {
        AgencyWallet wallet = new AgencyWallet(decimal(json, "currentDebt"), decimal(json, "creditLimit"));
        return new Agency(text(json, "agencyCode"), text(json, "name"), text(json, "taxId"),
                text(json, "agencyServiceCode"), decimal(json, "commissionRate"), bool(json, "isActive"), wallet);
    }
}
