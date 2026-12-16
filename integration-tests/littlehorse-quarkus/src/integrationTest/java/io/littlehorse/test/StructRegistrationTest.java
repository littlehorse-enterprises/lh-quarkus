package io.littlehorse.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.with;

import io.littlehorse.common.ContainersTestResource;
import io.littlehorse.common.InjectLittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.SearchStructDefRequest;
import io.littlehorse.sdk.common.proto.StructDef;
import io.littlehorse.sdk.common.proto.StructDefId;
import io.littlehorse.sdk.common.proto.StructDefIdList;
import io.littlehorse.sdk.common.proto.StructFieldDef;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;

import org.junit.jupiter.api.Test;

import java.time.Duration;

@QuarkusIntegrationTest
@QuarkusTestResource(ContainersTestResource.class)
class StructRegistrationTest {

    @InjectLittleHorseBlockingStub
    LittleHorseBlockingStub blockingStub;

    @Test
    void shouldRegisterStructsWithResolvedPlaceholderNames() {
        with().pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .await()
                .atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> {
                    StructDefIdList results = blockingStub.searchStructDef(
                            SearchStructDefRequest.newBuilder().build());
                    StructDefIdList expectedResult = StructDefIdList.newBuilder()
                            .addResults(StructDefId.newBuilder().setName("approval-result"))
                            .addResults(StructDefId.newBuilder().setName("bank").build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-address")
                                    .build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-external-prompt")
                                    .build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-external-request")
                                    .build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-external-response")
                                    .build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-inline-customer")
                                    .build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("lh-person")
                                    .build())
                            .addResults(
                                    StructDefId.newBuilder().setName("payment").build())
                            .addResults(StructDefId.newBuilder()
                                    .setName("record-person")
                                    .build())
                            .build();

                    assertThat(results.getResultsCount()).isEqualTo(10);
                    assertThat(results).isEqualTo(expectedResult);
                });
    }

    @Test
    void shouldResolvePlaceholderNamesInNestedStructReferences() {
        with().pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .await()
                .atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> {
                    StructDef personStructDef = blockingStub.getStructDef(
                            StructDefId.newBuilder().setName("lh-person").build());

                    StructFieldDef homeAddressField =
                            personStructDef.getStructDef().getFieldsMap().get("homeAddress");

                    assertThat(homeAddressField).isNotNull();
                    assertThat(homeAddressField.getFieldType().getStructDefId().getName())
                            .isEqualTo("lh-address");
                });
    }

    @Test
    void shouldRegisterArrayOfPojosAsInlineStructDefs() {
        with().pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .await()
                .atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> {
                    StructDef personStructDef = blockingStub.getStructDef(
                            StructDefId.newBuilder().setName("lh-person").build());

                    StructFieldDef previousAddressesField =
                            personStructDef.getStructDef().getFieldsOrThrow("previousAddresses");

                    assertThat(previousAddressesField.getFieldType().hasInlineArrayDef())
                            .isTrue();
                    assertThat(previousAddressesField
                                    .getFieldType()
                                    .getInlineArrayDef()
                                    .getArrayType()
                                    .hasInlineStructDef())
                            .isTrue();
                    assertThat(previousAddressesField
                                    .getFieldType()
                                    .getInlineArrayDef()
                                    .getArrayType()
                                    .getInlineStructDef()
                                    .getFieldsMap())
                            .containsOnlyKeys("city", "street");
                    assertThat(previousAddressesField.hasDefaultValue()).isTrue();
                    assertThat(previousAddressesField.getDefaultValue().hasArray())
                            .isTrue();
                    assertThat(previousAddressesField
                                    .getDefaultValue()
                                    .getArray()
                                    .getItemsList())
                            .isEmpty();
                });
    }
}
