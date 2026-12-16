package io.littlehorse;

import io.littlehorse.quarkus.task.LHUserTaskDef;

@LHUserTaskDef(value = ApproveLoan.NAME, result = ApprovalResult.class)
public class ApproveLoan {
    public static final String NAME = "approve-loan";
}
