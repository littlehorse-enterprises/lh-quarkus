package io.littlehorse.quarkus.deployment.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.littlehorse.quarkus.deployment.item.LHTaskMethodBuildItem;
import io.littlehorse.quarkus.deployment.item.LHUserTaskDefBuildItem;
import io.littlehorse.quarkus.deployment.item.LHUserTaskFormBuildItem;
import io.littlehorse.quarkus.runtime.recordable.LHTaskMethodRecordable;
import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.quarkus.task.LHUserTaskForm;
import io.littlehorse.sdk.common.proto.InlineStruct;
import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHTaskMethod;
import io.littlehorse.sdk.worker.LHType;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;

import org.jboss.jandex.Index;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Set;

class LHServiceProcessorTest {

    @Test
    void shouldDiscoverStructBackedAndLegacyUserTasksSeparately() throws IOException {
        Index index = Index.of(Approval.class, ApprovalResult.class, LegacyApproval.class);
        var archive = new BeanArchiveIndexBuildItem(index, index, Set.of());
        var definitions = new ArrayList<LHUserTaskDefBuildItem>();
        var forms = new ArrayList<LHUserTaskFormBuildItem>();
        var processor = new LHServiceProcessor();

        processor.scanLHUserTaskDef(definitions::add, new CombinedIndexBuildItem(index, index));
        processor.scanLHUserTaskForm(forms::add, archive);

        assertThat(forms).singleElement().satisfies(item -> assertThat(
                        item.toRecordable().getName())
                .isEqualTo("legacy-approve"));
        assertThat(definitions).singleElement().satisfies(item -> {
            var task = item.toRecordable();
            assertThat(task.getName()).isEqualTo("approve");
            assertThat(task.getResultStructDefName())
                    .isEqualTo("${approval.schema:approval-result}");
            assertThat(task.getFormName()).isEqualTo("approval-form");
            assertThat(task.getFormVersion()).isZero();
        });
    }

    @Test
    void shouldRejectMissingOrBlankResultSchemaNames() throws IOException {
        for (Class<?> task : new Class<?>[] {MissingSchema.class, BlankSchema.class}) {
            Index index = Index.of(task);
            var archive = new CombinedIndexBuildItem(index, index);
            var definitions = new ArrayList<LHUserTaskDefBuildItem>();
            assertThatThrownBy(() ->
                            new LHServiceProcessor().scanLHUserTaskDef(definitions::add, archive))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("invalid")
                    .hasMessageContaining("named @LHStructDef");
            assertThat(definitions).isEmpty();
        }
    }

    @LHStructDef("${approval.schema:approval-result}")
    static class ApprovalResult {}

    @LHUserTaskDef(
            value = "approve",
            result = ApprovalResult.class,
            form = "approval-form",
            formVersion = 0)
    static class Approval {}

    @LHUserTaskForm("legacy-approve")
    static class LegacyApproval {}

    @LHUserTaskDef(value = "invalid", result = String.class)
    static class MissingSchema {}

    @LHStructDef(" ")
    static class UnnamedResult {}

    @LHUserTaskDef(value = "invalid", result = UnnamedResult.class)
    static class BlankSchema {}

    @Test
    void shouldCollectInputAndOutputStructDefNameTemplates() throws IOException {
        assertThat(scanTask("transform").getStructDefNameTemplates())
                .containsExactlyInAnyOrder("${raw.input.struct.name}", "${raw.output.struct.name}");
    }

    @Test
    void shouldDeduplicateStructDefNameTemplatesDeterministically() throws IOException {
        assertThat(scanTask("reuse").getStructDefNameTemplates())
                .containsExactlyInAnyOrder("${shared.struct.name}");
    }

    private static LHTaskMethodRecordable scanTask(String taskName) throws IOException {
        Index index = Index.of(RawInlineStructTask.class);
        BeanArchiveIndexBuildItem indexBuildItem =
                new BeanArchiveIndexBuildItem(index, index, Set.of());
        ArrayList<LHTaskMethodBuildItem> taskMethods = new ArrayList<>();

        new LHServiceProcessor().scanLHTaskMethod(taskMethods::add, indexBuildItem);

        return taskMethods.stream()
                .map(LHTaskMethodBuildItem::toRecordable)
                .filter(recordable -> recordable.getName().equals(taskName))
                .findFirst()
                .orElseThrow();
    }

    static class RawInlineStructTask {

        @LHTaskMethod("transform")
        @LHType(structDefName = "${raw.output.struct.name}")
        InlineStruct transform(
                @LHType(structDefName = "${raw.input.struct.name}") InlineStruct input) {
            return input;
        }

        @LHTaskMethod("reuse")
        @LHType(structDefName = "${shared.struct.name}")
        InlineStruct reuse(@LHType(structDefName = "${shared.struct.name}") InlineStruct input) {
            return input;
        }
    }
}
