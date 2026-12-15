package io.littlehorse.structs;

import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHStructOneOf;

@LHStructDef("${struct.delivery.name}")
public record Delivery(String orderId, Destination destination) {
    @LHStructOneOf
    public record Destination(String pickupCode, Address address) {}
}
