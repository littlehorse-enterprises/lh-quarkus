package io.littlehorse.test;

import static org.assertj.core.api.Assertions.assertThat;

import io.littlehorse.common.ContainersTestResource;
import io.littlehorse.common.SaddleBagManifest;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

@QuarkusIntegrationTest
@QuarkusTestResource(ContainersTestResource.class)
class SaddleBagStructMetadataTest {

    @Test
    void shouldEmitStructWithPropertyTypes() {
        JsonNode struct = SaddleBagManifest.read().path("structs").path("address");
        assertThat(struct.isMissingNode()).isFalse();

        JsonNode properties = struct.path("properties");

        JsonNode street = SaddleBagManifest.findByField(properties, "name", "street");
        assertThat(street.isMissingNode()).isFalse();
        assertThat(street.path("type").path("primitive").asString()).isEqualTo("STR");

        JsonNode number = SaddleBagManifest.findByField(properties, "name", "number");
        assertThat(number.isMissingNode()).isFalse();
        assertThat(number.path("type").path("primitive").asString()).isEqualTo("INT");
    }

    @Test
    void shouldEmitFlatOneOfAlternativesInTheGeneratedFile() {
        JsonNode properties =
                SaddleBagManifest.read().path("structs").path("delivery").path("properties");
        assertThat(properties).hasSize(3);
        JsonNode order = SaddleBagManifest.findByField(properties, "name", "orderId");
        assertThat(order.isMissingNode()).isFalse();
        assertThat(order.has("oneof-group")).isFalse();

        JsonNode pickup = SaddleBagManifest.findByField(properties, "name", "pickupCode");
        JsonNode address = SaddleBagManifest.findByField(properties, "name", "address");
        assertThat(pickup.path("oneof-group").asString()).isEqualTo("destination");
        assertThat(address.path("oneof-group").asString()).isEqualTo("destination");
        assertThat(address.path("type").path("struct").asString()).isEqualTo("address");
    }
}
