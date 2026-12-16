package io.littlehorse.structs;

import io.littlehorse.sdk.worker.LHStructDef;

@LHStructDef("approval-result")
public record ApprovalResult(Boolean approved) {}
