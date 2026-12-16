package io.littlehorse.quarkus.deployment.descriptor;

import io.littlehorse.quarkus.deployment.annotation.OptionalAnnotation;

import java.util.Objects;

public final class LHUserTaskDefDescriptor {
    private final String userTaskDefName;
    private final String resultClassName;
    private final String formName;
    private final int formVersion;

    public LHUserTaskDefDescriptor(OptionalAnnotation annotation) {
        userTaskDefName = annotation.getValue();
        resultClassName = annotation.getClassValue("result");
        formName = Objects.requireNonNullElse(annotation.getStringValue("form"), "");
        formVersion = annotation.getIntValue("formVersion", -1);

        if (formVersion < -1) {
            throw new IllegalArgumentException(
                    "UserTaskDef '%s': formVersion must be -1 or nonnegative"
                            .formatted(userTaskDefName));
        }
        if (formName.isBlank() && (!formName.isEmpty() || formVersion >= 0)) {
            throw new IllegalArgumentException(
                    "UserTaskDef '%s' requires a nonblank form name".formatted(userTaskDefName));
        }
    }

    public String getUserTaskDefName() {
        return userTaskDefName;
    }

    public String getResultClassName() {
        return resultClassName;
    }

    public String getFormName() {
        return formName;
    }

    public int getFormVersion() {
        return formVersion;
    }
}
