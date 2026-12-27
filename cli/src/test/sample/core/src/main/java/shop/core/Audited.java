package shop.core;

import java.lang.annotation.*;

/** Only ever read while the program runs. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    String level() default "high";
}
