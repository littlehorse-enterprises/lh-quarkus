package io.littlehorse.quarkus.deployment.descriptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.littlehorse.quarkus.deployment.annotation.OptionalAnnotation;
import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.sdk.worker.LHStructDef;

import org.jboss.jandex.Index;
import org.junit.jupiter.api.Test;

import java.io.IOException;

class LHUserTaskDefDescriptorTest {
    @Test
    void readsTaskAndResultWithoutAForm() throws IOException {
        var task = describe(NoForm.class);
        assertThat(task.getUserTaskDefName()).isEqualTo("approve");
        assertThat(task.getResultClassName()).isEqualTo(Result.class.getName());
        assertThat(task.getFormName()).isEmpty();
        assertThat(task.getFormVersion()).isEqualTo(-1);
    }

    @Test
    void distinguishesLatestFromVersionZero() throws IOException {
        var latest = describe(Latest.class);
        assertThat(latest.getFormName()).isEqualTo("approval-form");
        assertThat(latest.getFormVersion()).isEqualTo(-1);
        assertThat(describe(Pinned.class).getFormVersion()).isZero();
    }

    @Test
    void rejectsVersionWithoutAForm() {
        assertThatThrownBy(() -> describe(MissingForm.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("approve", "form name");
    }

    @Test
    void rejectsInvalidNegativeVersions() {
        assertThatThrownBy(() -> describe(InvalidVersion.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("approve", "formVersion");
    }

    private static LHUserTaskDefDescriptor describe(Class<?> task) throws IOException {
        var annotation =
                Index.of(task).getAnnotations(LHUserTaskDef.class).iterator().next();
        return new LHUserTaskDefDescriptor(new OptionalAnnotation(annotation));
    }

    @LHStructDef("approval-result")
    static class Result {}

    @LHUserTaskDef(value = "approve", result = Result.class)
    static class NoForm {}

    @LHUserTaskDef(value = "approve", result = Result.class, form = "approval-form")
    static class Latest {}

    @LHUserTaskDef(
            value = "approve",
            result = Result.class,
            form = "approval-form",
            formVersion = 0)
    static class Pinned {}

    @LHUserTaskDef(value = "approve", result = Result.class, formVersion = 0)
    static class MissingForm {}

    @LHUserTaskDef(
            value = "approve",
            result = Result.class,
            form = "approval-form",
            formVersion = -2)
    static class InvalidVersion {}
}
