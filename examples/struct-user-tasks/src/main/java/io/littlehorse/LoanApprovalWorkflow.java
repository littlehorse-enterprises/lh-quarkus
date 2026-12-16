package io.littlehorse;

import io.littlehorse.quarkus.workflow.LHWorkflow;
import io.littlehorse.quarkus.workflow.LHWorkflowDefinition;
import io.littlehorse.sdk.wfsdk.UserTaskOutput;
import io.littlehorse.sdk.wfsdk.WorkflowThread;

@LHWorkflow("loan-approval")
public class LoanApprovalWorkflow implements LHWorkflowDefinition {
    @Override
    public void define(WorkflowThread wf) {
        var reviewer = wf.declareStr("reviewer").required();
        UserTaskOutput decision = wf.assignUserTask(ApproveLoan.NAME, reviewer, null);
        wf.complete(decision.get("approved"));
    }
}
