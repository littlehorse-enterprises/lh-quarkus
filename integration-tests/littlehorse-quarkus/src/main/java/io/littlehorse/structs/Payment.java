package io.littlehorse.structs;

import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHStructOneOf;

@LHStructDef("payment")
public record Payment(
        Method method,
        @LHStructOneOf(group = "contact") String email,
        @LHStructOneOf(group = "contact") String phone) {

    @LHStructOneOf
    public record Method(String card, Bank bank) {}

    @LHStructDef("bank")
    public record Bank(String id) {}
}
