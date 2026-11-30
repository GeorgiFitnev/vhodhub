package bg.vhodhub.identity;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

import java.util.Optional;
import java.util.UUID;

public interface InviteRepository extends JpaRepository<Invite, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)               // two concurrent redeems of one code: second waits, then sees redeemed_at
    Optional<Invite> findByTokenHash(String tokenHash);

    Optional<Invite> findByIdAndBuildingId(UUID id, UUID buildingId);
}
