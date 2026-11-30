package bg.vhodhub.building;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "apartments")
@Getter @Setter @NoArgsConstructor
public class Apartment {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private UUID buildingId;
    private String number;
    private Integer floor;
    private int residentCount = 1;
    private BigDecimal ownershipShare = BigDecimal.ZERO;    // % ("идеални части")
    private boolean tenantCanViewFees = false;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
}
