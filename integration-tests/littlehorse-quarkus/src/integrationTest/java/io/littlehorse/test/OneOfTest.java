package io.littlehorse.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.littlehorse.common.ContainersTestResource;
import io.littlehorse.common.InjectLittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.LHStatus;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.RunWfRequest;
import io.littlehorse.sdk.common.proto.StructDefId;
import io.littlehorse.sdk.common.proto.ThreadVarDef;
import io.littlehorse.sdk.common.proto.VariableId;
import io.littlehorse.sdk.common.proto.WfSpecId;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;

import org.junit.jupiter.api.Test;

import java.time.Duration;

@QuarkusIntegrationTest
@QuarkusTestResource(ContainersTestResource.class)
class OneOfTest {
    @InjectLittleHorseBlockingStub
    LittleHorseBlockingStub stub;

    @Test
    void shouldRegisterFlatHelperAndFieldGroups() {
        var fields = stub.getStructDef(
                        StructDefId.newBuilder().setName("payment").build())
                .getStructDef()
                .getFieldsMap();
        assertThat(fields).containsOnlyKeys("card", "bank", "email", "phone");
        assertThat(fields.get("card").getOneofGroup()).isEqualTo("method");
        assertThat(fields.get("bank").getOneofGroup()).isEqualTo("method");
        assertThat(fields.get("bank").getFieldType().getStructDefId().getName()).isEqualTo("bank");
        assertThat(fields.get("email").getOneofGroup()).isEqualTo("contact");
        assertThat(fields.get("phone").getOneofGroup()).isEqualTo("contact");
    }

    @Test
    void shouldDiscoverWorkflowOnlyHelper() {
        var destination = stub
                .getWfSpec(WfSpecId.newBuilder().setName("payment-wf").build())
                .getThreadSpecsOrThrow("entrypoint")
                .getVariableDefsList()
                .stream()
                .map(ThreadVarDef::getVarDef)
                .filter(variable -> variable.getName().equals("destination"))
                .findFirst()
                .orElseThrow();
        var fields = destination.getTypeDef().getInlineStructDef().getFieldsMap();
        assertThat(fields).containsOnlyKeys("url", "topic");
        assertThat(fields.values())
                .allSatisfy(field -> assertThat(field.getOneofGroup()).isEqualTo("route"));
    }

    @Test
    void shouldPassNestedAlternativeBetweenWorkers() {
        var id = stub.runWf(
                        RunWfRequest.newBuilder().setWfSpecName("payment-wf").build())
                .getId();
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() ->
                        assertThat(stub.getWfRun(id).getStatus()).isEqualTo(LHStatus.COMPLETED));
        var description = stub.getVariable(
                VariableId.newBuilder().setWfRunId(id).setName("description").build());
        assertThat(description.getValue().getStr()).isEqualTo("bank-1");
    }
}
