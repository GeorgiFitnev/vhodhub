package bg.vhodhub.frontdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface ParcelRepository extends JpaRepository<Parcel, UUID> {
    Optional<Parcel> findByIdAndBuildingId(UUID id, UUID buildingId);
    List<Parcel> findTop200ByBuildingIdAndStatusOrderByReceivedAtDesc(UUID buildingId, String status);
    List<Parcel> findTop50ByBuildingIdAndApartmentIdOrderByReceivedAtDesc(UUID buildingId, UUID apartmentId);
}
