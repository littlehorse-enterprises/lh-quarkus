package io.littlehorse.tasks;

import io.littlehorse.quarkus.task.LHTask;
import io.littlehorse.sdk.worker.LHTaskMethod;
import io.littlehorse.structs.Contact;

@LHTask
public class ContactTask {
    @LHTaskMethod(
            value = "${task.contact-channel.name}",
            description = "Finds the selected contact channel")
    public String contactChannel(Contact contact) {
        Contact.Channel channel = contact.channel();
        if (channel.email() != null) return "email";
        if (channel.phone() != null) return "phone";
        return "none";
    }
}
