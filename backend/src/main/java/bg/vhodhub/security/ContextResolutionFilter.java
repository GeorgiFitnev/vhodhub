package bg.vhodhub.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Runs after JWT validation. If X-Membership-Id is present, it must be an ACTIVE membership
 * owned by the authenticated user; otherwise 403. Absence is allowed here (the interceptor
 * decides whether the endpoint needs a context).
 */
@Component
public class ContextResolutionFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Membership-Id";
    private final MembershipLookup memberships;

    public ContextResolutionFilter(MembershipLookup memberships) { this.memberships = memberships; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String raw = req.getHeader(HEADER);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (raw != null && auth instanceof JwtAuthenticationToken jwt) {
            try {
                UUID userId = UUID.fromString(jwt.getToken().getSubject());
                UUID membershipId = UUID.fromString(raw);
                var ctx = memberships.findActive(membershipId, userId);   // joins user.status=ACTIVE, membership.status=ACTIVE
                if (ctx.isEmpty()) { deny(res, "CONTEXT_INVALID"); return; }
                req.setAttribute(ActiveContext.ATTR, ctx.get());
            } catch (IllegalArgumentException e) {
                deny(res, "CONTEXT_INVALID"); return;
            }
        }
        chain.doFilter(req, res);
    }

    private static void deny(HttpServletResponse res, String code) throws IOException {
        res.setStatus(HttpServletResponse.SC_FORBIDDEN);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.getWriter().write("{\"error\":\"" + code + "\"}");
    }
}
