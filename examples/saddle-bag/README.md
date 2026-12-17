# Saddle Bag Example

This example shows you how to use the Saddle Bag extension to package task workers as self-describing Docker images.

The Saddle Bag extension scans `@LHTask` classes at build time and produces a manifest describing tasks, inputs, outputs, struct definitions, and configuration.

Use `@LHTaskConfig` on a class for **global** properties or on a method for task-specific properties. Properties are required by default. Set `required = false` to mark a property as optional. Use `@LHThrownException` to declare the business exceptions a task method may throw.

```java
@LHTask
@LHTaskConfig(
        value = "notification.service.url",
        description = "Notification service base URL",
        type = LHTaskConfigType.STR)
@LHTaskConfig(
        value = "notification.service.api-key",
        description = "API key for the notification service",
        sensitive = true,
        type = LHTaskConfigType.STR)
@LHTaskConfig(
        value = "notification.service.timeout-ms",
        description = "Timeout in milliseconds for notification service requests",
        defaultValue = "5000",
        type = LHTaskConfigType.INT)
public class NotificationTask {

    public static final String SEND_NOTIFICATION = "${task.send-notification.name}";

    @LHTaskMethod(
            value = SEND_NOTIFICATION,
            description = "Sends a notification to the given recipient using workflow context")
    @LHTaskConfig(
            value = "notification.send.max-retries",
            description = "Maximum number of delivery attempts for a notification",
            defaultValue = "3",
            type = LHTaskConfigType.INT)
    @LHThrownException(
            name = "recipient-unreachable",
            description = "The recipient could not be reached by the notification service")
    @LHThrownException(
            name = "invalid-recipient",
            description = "The recipient address is malformed or not allowed")
    public String sendNotification(String recipient, String message, WorkerContext context) {
        return "Sent to %s from wfRun %s: %s"
                .formatted(recipient, context.getWfRunId().getId(), message);
    }
}
```

Class-level `@LHTaskConfig` values are emitted once under the top-level `configs` field (deduplicated across classes), while method-level `@LHTaskConfig` values are emitted under the owning task. A given method-level `@LHTaskConfig` key may only be used by one task method — shared configuration should be declared at the class level instead.

Business exceptions are thrown from your task code via `LHTaskException` (or a subclass). Declaring them with `@LHThrownException` lets consumers of the saddle bag know which `EXCEPTION`s a `WfSpec` can catch. See the [exception handling docs](https://littlehorse.io/docs/server/concepts/exception-handling) for details.


## Inspect a OneOf group

[Contact](src/main/java/io/littlehorse/structs/Contact.java) uses a `Channel` helper.
The [contact-channel task](src/main/java/io/littlehorse/tasks/ContactTask.java) reports
`email`, `phone` or `none`. Like the other Struct tasks here, it is disabled at runtime
so you can inspect the manifest without registering a worker.

Run from the repository root with Java 21 or later.

```shell
./gradlew -Pversion=1.4.0 example-saddle-bag:quarkusBuild
jq '.structs.contact.properties' examples/saddle-bag/build/saddle-bag/saddle-bag.json
```

The manifest lists `name`, `email` and `phone` as siblings. Only `email` and `phone`
have `oneof-group` set to `channel`. A contact can supply either field or omit both.

## Running the Example

Setup:

```shell
./gradlew dockerComposeUp
```

Execute it:

```shell
./gradlew example-saddle-bag:quarkusDev
```

Build the saddle bag descriptor file in the specified format:

```shell
./gradlew example-saddle-bag:build
```

The generated manifest will be available in the build output directory.
