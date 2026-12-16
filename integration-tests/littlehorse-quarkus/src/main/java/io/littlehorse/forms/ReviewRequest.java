package io.littlehorse.forms;

import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.structs.ApprovalResult;

@LHUserTaskDef(value = "review-request", result = ApprovalResult.class)
public class ReviewRequest {}
