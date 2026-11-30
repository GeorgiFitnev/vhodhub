package bg.vhodhub.building;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface ApartmentRepository extends JpaRepository<Apartment, UUID> {
    Optional<Apartment> findByIdAndBuildingId(UUID id, UUID buildingId);
    List<Apartment> findByBuildingIdOrderByNumber(UUID buildingId);
    boolean existsByIdAndBuildingId(UUID id, UUID buildingId);
}
