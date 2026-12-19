package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.util.Require;

/** Πολιτική εταιρείας με παραμέτρους (Σχ. 8.4). */
public class CompanyPolicy {

    private final String policyId;
    private final PolicyType policyType;
    private String parameters;
    private boolean isActive;

    public CompanyPolicy(String policyId, PolicyType policyType, String parameters, boolean isActive) {
        this.policyId = Require.text(policyId, "policyId");
        this.policyType = Require.present(policyType, "policyType");
        this.parameters = Require.present(parameters, "parameters");
        this.isActive = isActive;
    }

    public String getPolicyId() {
        return policyId;
    }

    public PolicyType getPolicyType() {
        return policyType;
    }

    public String getParameters() {
        return parameters;
    }

    public void setParameters(String parameters) {
        this.parameters = Require.present(parameters, "parameters");
    }

    public boolean isActive() {
        return isActive;
    }

    public void setActive(boolean active) {
        this.isActive = active;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        CompanyPolicy other = (CompanyPolicy) o;
        return policyId.equals(other.policyId);
    }

    @Override
    public int hashCode() {
        return policyId.hashCode();
    }
}
