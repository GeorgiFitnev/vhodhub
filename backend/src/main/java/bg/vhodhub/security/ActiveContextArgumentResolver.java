package bg.vhodhub.security;

import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.*;

/** Lets controllers declare `ActiveContext ctx` as a parameter. Never accept buildingId/role from the body or path. */
@Component
public class ActiveContextArgumentResolver implements HandlerMethodArgumentResolver {
    public boolean supportsParameter(MethodParameter p) { return p.getParameterType() == ActiveContext.class; }

    public Object resolveArgument(MethodParameter p, ModelAndViewContainer m, NativeWebRequest req, WebDataBinderFactory f) {
        return req.getAttribute(ActiveContext.ATTR, RequestAttributes.SCOPE_REQUEST);
    }
}
