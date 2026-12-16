package io.littlehorse.workflows;

import io.littlehorse.quarkus.workflow.LHWorkflow;
import io.littlehorse.quarkus.workflow.LHWorkflowDefinition;
import io.littlehorse.sdk.wfsdk.WorkflowThread;
import io.littlehorse.sdk.worker.LHStructOneOf;
import io.littlehorse.structs.Payment;

@LHWorkflow("payment-wf")
public class PaymentWorkflow implements LHWorkflowDefinition {
    // Only workflow discovery can reach these types in native builds.
    @LHStructOneOf
    public record Route(String url, String topic) {}

    public record Destination(Route route) {}

    @Override
    public void define(WorkflowThread wf) {
        wf.declareInlineStruct("destination", Destination.class);
        var payment = wf.declareStruct("payment", Payment.class);
        payment.assign(wf.execute("build-payment"));
        wf.declareStr("description").assign(wf.execute("describe-payment", payment));
    }
}
