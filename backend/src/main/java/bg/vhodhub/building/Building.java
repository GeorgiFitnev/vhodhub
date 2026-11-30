package bg.vhodhub.building;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "buildings")
@Getter @Setter @NoArgsConstructor
public class Building {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private String name;
    private String addressLine;
    private String city;
    private String postalCode;
    private String country = "BG";
    private String entrance;                 // "вход"
    private String iban;
    private String bankName;
    private String currency = "EUR";
    private int feeDueDay = 10;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
}
