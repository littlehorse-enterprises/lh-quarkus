package io.littlehorse.forms;

import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.structs.ApprovalResult;

@LHUserTaskDef(
        value = "review-with-form",
        result = ApprovalResult.class,
        form = "approval-form",
        formVersion = 0)
public class ReviewWithForm {}
