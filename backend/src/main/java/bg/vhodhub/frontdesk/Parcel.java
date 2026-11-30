package bg.vhodhub.frontdesk;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "parcels")
@Getter @Setter @NoArgsConstructor
public class Parcel {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private UUID buildingId;
    private UUID apartmentId;
    private String carrier;
    private String trackingRef;
    private String description;
    private String status = "AWAITING_PICKUP";
    private Instant receivedAt = Instant.now();
    private UUID loggedByUserId;
    private Instant collectedAt;
    private String collectedByName;
    private UUID closedByUserId;
}
