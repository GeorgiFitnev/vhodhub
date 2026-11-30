package bg.vhodhub.identity;

import bg.vhodhub.security.Role;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "memberships")
@Getter @Setter @NoArgsConstructor
public class Membership {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private UUID userId;
    private UUID buildingId;
    private UUID apartmentId;                       // null for MANAGER / PORTER
    @Enumerated(EnumType.STRING) private Role role;
    private String status = "ACTIVE";
    private UUID inviteId;
    private Instant createdAt = Instant.now();
    private Instant revokedAt;
}
