package bg.vhodhub.security;

import bg.vhodhub.security.EndpointScopes.NoContext;
import bg.vhodhub.security.EndpointScopes.PublicEndpoint;
import jakarta.servlet.http.*;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/** DEFAULT DENY: an endpoint with no policy annotation is unreachable. */
@Component
public class RoleAuthorizationInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if (!(handler instanceof HandlerMethod hm)) return true;

        if (has(hm, PublicEndpoint.class) || has(hm, NoContext.class)) return true;

        RequiresRole rr = AnnotatedElementUtils.findMergedAnnotation(hm.getMethod(), RequiresRole.class);
        if (rr == null) rr = AnnotatedElementUtils.findMergedAnnotation(hm.getBeanType(), RequiresRole.class);
        if (rr == null) throw new AccessDeniedException("No role policy declared for " + hm.getShortLogMessage());

        ActiveContext ctx = (ActiveContext) req.getAttribute(ActiveContext.ATTR);
        if (ctx == null) throw new ContextRequiredException();

        if (!Arrays.asList(rr.value()).contains(ctx.role()))
            throw new AccessDeniedException("Role " + ctx.role() + " not permitted");

        // Defense in depth: porter may only touch the front-desk zone, regardless of annotations.
        if (ctx.role() == Role.PORTER) {
            String path = req.getRequestURI();
            if (EndpointScopes.PORTER_ALLOWED_PREFIXES.stream().noneMatch(path::startsWith))
                throw new AccessDeniedException("PORTER outside front-desk zone");
        }
        return true;
    }

    private static boolean has(HandlerMethod hm, Class<? extends java.lang.annotation.Annotation> a) {
        return AnnotatedElementUtils.hasAnnotation(hm.getMethod(), a) || AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), a);
    }

    /** Mapped to HTTP 400 {"error":"CONTEXT_REQUIRED"} by the @ControllerAdvice. */
    public static class ContextRequiredException extends RuntimeException {}
}
