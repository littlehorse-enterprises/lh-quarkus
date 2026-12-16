package io.littlehorse.structs;

import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHStructOneOf;

@LHStructDef("${struct.contact.name}")
public record Contact(String name, Channel channel) {
    @LHStructOneOf
    public record Channel(String email, String phone) {}
}
