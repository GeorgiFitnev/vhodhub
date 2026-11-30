package bg.vhodhub.identity;

import bg.vhodhub.security.Role;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "invites")
@Getter @Setter @NoArgsConstructor
public class Invite {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private UUID buildingId;
    private UUID apartmentId;
    @Enumerated(EnumType.STRING) private Role role;
    private String invitedEmail;
    private String tokenHash;
    private UUID createdByUserId;
    private Instant expiresAt;
    private Instant redeemedAt;
    private UUID redeemedByUserId;
    private Instant revokedAt;
    private Instant createdAt = Instant.now();

    public boolean usable(Instant now) { return redeemedAt == null && revokedAt == null && expiresAt.isAfter(now); }
}
