package bg.vhodhub.identity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private String email;              // always stored lower-case (citext column; see AuthService.normalize)
    private String passwordHash;
    private String fullName;
    private String phone;
    private String locale = "bg";
    private String status = "ACTIVE";
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
}
