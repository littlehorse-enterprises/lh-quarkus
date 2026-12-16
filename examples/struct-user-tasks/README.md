# Struct-backed User Tasks

At startup, Quarkus registers [ApprovalResult](src/main/java/io/littlehorse/ApprovalResult.java)
as a StructDef and uses its returned ID to register [ApproveLoan](src/main/java/io/littlehorse/ApproveLoan.java).
The [workflow](src/main/java/io/littlehorse/LoanApprovalWorkflow.java) assigns the task to a reviewer
and returns the `approved` field from the submitted Struct. No FormDef is required.

From the repository root, start LittleHorse and the example:

```shell
./gradlew dockerComposeUp
./gradlew example-struct-user-tasks:quarkusDev
```

In another terminal, start a workflow:

```shell
lhctl run loan-approval reviewer alice
```

The workflow waits for `alice` to submit an `approval-result` Struct with a boolean
`approved` field. The workflow returns that boolean as its output.

## Reference an existing form

To use a form, first provision `approval-form` for `approval-result` on the server.
Then replace the annotation on `ApproveLoan` and restart the application:

```java
@LHUserTaskDef(value = ApproveLoan.NAME, result = ApprovalResult.class,
        form = "approval-form", formVersion = 0)
```

This pins the first form version. Omit `formVersion` to resolve the latest version
when each User Task Run is created. The extension references the form; it does not create it.
