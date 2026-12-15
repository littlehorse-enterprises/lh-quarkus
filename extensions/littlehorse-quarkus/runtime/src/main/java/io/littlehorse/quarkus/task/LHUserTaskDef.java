package io.littlehorse.quarkus.task;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares a user task whose result is a named StructDef. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface LHUserTaskDef {
    /** Name of the UserTaskDef. */
    String value();

    /** Result class annotated with a named {@code @LHStructDef}. */
    Class<?> result();

    /** Name of an existing FormDef, or an empty string for no form. */
    String form() default "";

    /** Pin a version starting at zero, or use -1 for the latest version at task creation. */
    int formVersion() default -1;
}
