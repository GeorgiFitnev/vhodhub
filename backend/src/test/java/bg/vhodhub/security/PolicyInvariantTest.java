package bg.vhodhub.security;

import bg.vhodhub.security.EndpointScopes.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Fails the build if someone adds an endpoint without a policy, or exposes a non-front-desk route to PORTER. */
@SpringBootTest
@Testcontainers
class PolicyInvariantTest {

    @Container @ServiceConnection
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired RequestMappingHandlerMapping mapping;

    @Test
    void everyEndpointDeclaresPolicy_andPorterIsConfinedToFrontDesk() {
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : mapping.getHandlerMethods().entrySet()) {
            HandlerMethod hm = e.getValue();
            String where = hm.getShortLogMessage();

            boolean open = AnnotatedElementUtils.hasAnnotation(hm.getMethod(), PublicEndpoint.class)
                        || AnnotatedElementUtils.hasAnnotation(hm.getMethod(), NoContext.class)
                        || AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), PublicEndpoint.class)
                        || AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), NoContext.class);
            if (open) continue;

            RequiresRole rr = AnnotatedElementUtils.findMergedAnnotation(hm.getMethod(), RequiresRole.class);
            if (rr == null) rr = AnnotatedElementUtils.findMergedAnnotation(hm.getBeanType(), RequiresRole.class);
            assertThat(rr).as("Missing @RequiresRole on " + where).isNotNull();

            if (Arrays.asList(rr.value()).contains(Role.PORTER)) {
                for (String p : e.getKey().getPathPatternsCondition().getPatternValues()) {
                    assertThat(EndpointScopes.PORTER_ALLOWED_PREFIXES.stream().anyMatch(p::startsWith))
                        .as("PORTER exposed on non-front-desk route " + p + " (" + where + ")").isTrue();
                }
            }
        }
    }
}
