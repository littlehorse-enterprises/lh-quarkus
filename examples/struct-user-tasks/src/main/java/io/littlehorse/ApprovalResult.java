package io.littlehorse;

import io.littlehorse.sdk.worker.LHStructDef;

@LHStructDef("approval-result")
public record ApprovalResult(Boolean approved) {}
