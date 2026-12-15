package io.littlehorse.tasks;

import io.littlehorse.quarkus.task.LHTask;
import io.littlehorse.sdk.worker.LHTaskMethod;
import io.littlehorse.structs.Payment;

@LHTask
public class PaymentTask {
    @LHTaskMethod("build-payment")
    public Payment buildPayment() {
        return new Payment(new Payment.Method(null, new Payment.Bank("bank-1")), "", null);
    }

    @LHTaskMethod("describe-payment")
    public String describePayment(Payment payment) {
        return payment.method().bank().id() + payment.email();
    }
}
