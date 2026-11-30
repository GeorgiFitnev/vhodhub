package bg.vhodhub.security;

import java.lang.annotation.*;

/** Mandatory on every controller method/class that needs a building context. Method-level overrides class-level. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresRole {
    Role[] value();
}
