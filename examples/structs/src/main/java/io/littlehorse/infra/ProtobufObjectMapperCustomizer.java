package io.littlehorse.infra;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.Message;
import com.google.protobuf.util.JsonFormat;

import io.quarkus.jackson.JsonMapperBuilderCustomizer;

import jakarta.inject.Singleton;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

@Singleton
public class ProtobufObjectMapperCustomizer implements JsonMapperBuilderCustomizer {

    @Override
    public void customize(JsonMapper.Builder builder) {
        SimpleModule module = new SimpleModule();
        module.addSerializer(Message.class, new ProtobufMessageSerializer());
        builder.addModule(module);
    }

    public static class ProtobufMessageSerializer extends ValueSerializer<Message> {

        @Override
        public void serialize(
                Message value, JsonGenerator generator, SerializationContext context) {
            try {
                generator.writeRawValue(
                        JsonFormat.printer().alwaysPrintFieldsWithNoPresence().print(value));
            } catch (InvalidProtocolBufferException e) {
                throw JacksonIOException.construct(e, generator);
            }
        }
    }
}
