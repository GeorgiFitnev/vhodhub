package bg.vhodhub.security;

public enum Role {
    MANAGER, OWNER, TENANT, PORTER;

    public boolean isApartmentScoped() { return this == OWNER || this == TENANT; }
    public boolean isResident()        { return isApartmentScoped(); }
}
