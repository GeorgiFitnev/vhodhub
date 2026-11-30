package bg.vhodhub.identity;

import bg.vhodhub.identity.IdentityQueries.*;
import bg.vhodhub.identity.InviteService.*;
import bg.vhodhub.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

@RestController
@RequiresRole({MANAGER, OWNER})
class InviteController {
    record CreateInviteRequest(@NotNull Role role, UUID apartmentId, @Email String email, @Min(1) @Max(30) Integer ttlDays) {}

    private final InviteService invites;
    private final MembershipService memberships;
    private final IdentityQueries queries;

    InviteController(InviteService invites, MembershipService memberships, IdentityQueries queries) {
        this.invites = invites; this.memberships = memberships; this.queries = queries;
    }

    @PostMapping("/api/v1/invites") @ResponseStatus(HttpStatus.CREATED)
    InviteCreated create(ActiveContext ctx, @Valid @RequestBody CreateInviteRequest r) {
        return invites.create(ctx, new CreateInvite(r.role(), r.apartmentId(), r.email(), r.ttlDays()));
    }

    @GetMapping("/api/v1/invites")
    List<OpenInviteDto> open(ActiveContext ctx) { return invites.open(ctx); }

    @DeleteMapping("/api/v1/invites/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(ActiveContext ctx, @PathVariable UUID id) { invites.revoke(ctx, id); }

    @GetMapping("/api/v1/memberships")
    List<MemberDto> members(ActiveContext ctx) { return queries.members(ctx.buildingId(), ctx.role() == OWNER ? ctx.apartmentId() : null); }

    @DeleteMapping("/api/v1/memberships/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeMembership(ActiveContext ctx, @PathVariable UUID id) { memberships.revoke(ctx, id); }
}
