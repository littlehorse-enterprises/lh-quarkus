package io.littlehorse.test;

import static org.assertj.core.api.Assertions.assertThat;

import io.littlehorse.common.ContainersTestResource;
import io.littlehorse.common.SaddleBagManifest;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

@QuarkusIntegrationTest
@QuarkusTestResource(ContainersTestResource.class)
class SaddleBagManifestTest {

    @Test
    void shouldGenerateManifestWithMetadata() {
        JsonNode manifest = SaddleBagManifest.read();

        assertThat(manifest.path("name").asString()).isEqualTo("integration-tests-saddle-bag");
        assertThat(manifest.path("title").asString()).isEqualTo("Integration Tests Saddle Bag");
        assertThat(manifest.path("author").asString()).isEqualTo("LittleHorse");
        assertThat(manifest.path("description").asString())
                .isEqualTo("Saddle bag manifest exercised by the integration tests");
        assertThat(manifest.path("version").asString()).isNotBlank();
    }

    @Test
    void shouldGenerateManifestWithMetadataBlock() {
        JsonNode metadata = SaddleBagManifest.read().path("metadata");

        assertThat(metadata.path("licence").asString()).isEqualTo("Apache-2.0");
        assertThat(metadata.path("docker-image").asString())
                .isEqualTo("ghcr.io/littlehorse/integration-tests-saddle-bag");
        assertThat(texts(metadata.path("tags"))).contains("test", "integration");
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        if (array != null && array.isArray()) {
            array.forEach(element -> values.add(element.asString()));
        }
        return values;
    }
}
