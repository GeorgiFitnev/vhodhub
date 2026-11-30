package bg.vhodhub.building;

import bg.vhodhub.security.UnitAccessGuard;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
class ApartmentLookupImpl implements UnitAccessGuard.ApartmentLookup {
    private final ApartmentRepository repo;
    ApartmentLookupImpl(ApartmentRepository repo) { this.repo = repo; }
    @Override public boolean existsInBuilding(UUID apartmentId, UUID buildingId) { return repo.existsByIdAndBuildingId(apartmentId, buildingId); }
}
