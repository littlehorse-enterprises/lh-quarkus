package io.littlehorse.test;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.protobuf.Empty;

import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import io.littlehorse.quarkus.reactive.LittleHorseReactiveStub;
import io.littlehorse.sdk.common.config.LHConfig;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseFutureStub;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseImplBase;
import io.littlehorse.sdk.common.proto.LittleHorseVersion;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@QuarkusTest
@TestProfile(ClientInterceptorTest.Profile.class)
class ClientInterceptorTest {
    private static final Metadata.Key<String> CLIENT =
            Metadata.Key.of("x-client", Metadata.ASCII_STRING_MARSHALLER);

    @Inject
    LittleHorseBlockingStub blocking;

    @Inject
    LittleHorseFutureStub future;

    @Inject
    LittleHorseReactiveStub reactive;

    @Test
    void blockingStubUsesTheApplicationInterceptor() {
        assertThat(blocking.withDeadlineAfter(5, TimeUnit.SECONDS)
                        .getServerVersion(Empty.getDefaultInstance()))
                .isEqualTo(LittleHorseVersion.getDefaultInstance());
    }

    @Test
    void futureStubUsesTheApplicationInterceptor() throws Exception {
        assertThat(future.getServerVersion(Empty.getDefaultInstance()).get(5, TimeUnit.SECONDS))
                .isEqualTo(LittleHorseVersion.getDefaultInstance());
    }

    @Test
    void reactiveStubUsesTheApplicationInterceptor() {
        assertThat(reactive.getServerVersion(Empty.getDefaultInstance())
                        .await()
                        .atMost(Duration.ofSeconds(5)))
                .isEqualTo(LittleHorseVersion.getDefaultInstance());
    }

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "quarkus.littlehorse.tasks.register.enabled", "false",
                    "quarkus.littlehorse.tasks.start.enabled", "false",
                    "quarkus.littlehorse.workflows.register.enabled", "false",
                    "quarkus.littlehorse.structs.register.enabled", "false",
                    "quarkus.littlehorse.user-tasks.register.enabled", "false");
        }

        @Produces
        @Singleton
        LHConfig config(Server server) {
            Metadata headers = new Metadata();
            headers.put(CLIENT, "test-client");
            return LHConfig.newBuilder()
                    .loadFromMap(Map.of(
                            "LHC_API_HOST",
                            "127.0.0.1",
                            "LHC_API_PORT",
                            Integer.toString(server.getPort())))
                    .addClientInterceptor(MetadataUtils.newAttachHeadersInterceptor(headers))
                    .build();
        }

        @Produces
        @Singleton
        Server server() throws IOException {
            return NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", 0))
                    .addService(new LittleHorseImplBase() {
                        @Override
                        public void getServerVersion(
                                Empty request, StreamObserver<LittleHorseVersion> response) {
                            response.onNext(LittleHorseVersion.getDefaultInstance());
                            response.onCompleted();
                        }
                    })
                    .intercept(new ServerInterceptor() {
                        @Override
                        public <Req, Resp> ServerCall.Listener<Req> interceptCall(
                                ServerCall<Req, Resp> call,
                                Metadata headers,
                                ServerCallHandler<Req, Resp> next) {
                            if (!"test-client".equals(headers.get(CLIENT))) {
                                call.close(
                                        Status.UNAUTHENTICATED.withDescription(
                                                "Missing x-client header"),
                                        new Metadata());
                                return new ServerCall.Listener<>() {};
                            }
                            return next.startCall(call, headers);
                        }
                    })
                    .build()
                    .start();
        }

        void stop(@Disposes Server server) {
            server.shutdownNow();
        }
    }
}
