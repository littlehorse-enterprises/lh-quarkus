# LittleHorse Quarkus Extension

This is the base Quarkus extension for [LittleHorse](https://littlehorse.io/).

# Table of Content

<!-- TOC -->
- [LittleHorse Quarkus Extension](#littlehorse-quarkus-extension)
- [Table of Content](#table-of-content)
- [Installation](#installation)
- [Usage](#usage)
  - [Default Beans](#default-beans)
  - [Creating a Task](#creating-a-task)
  - [Registering a Workflow](#registering-a-workflow)
  - [Registering User Tasks](#registering-user-tasks)
  - [Registering Structs](#registering-structs)
    - [Configured StructDef Names](#configured-structdef-names)
    - [Anonymous Inline Structs](#anonymous-inline-structs)
    - [Raw InlineStruct Values](#raw-inlinestruct-values)
  - [Registering Type Adapters](#registering-type-adapters)
  - [LittleHorse Clients](#littlehorse-clients)
  - [Dependency Injection](#dependency-injection)
  - [Enabling Task Health Checks](#enabling-task-health-checks)
  - [Native Build](#native-build)
  - [Tests](#tests)
- [Troubleshooting](#troubleshooting)
  - [Transactional LHTaskMethod](#transactional-lhtaskmethod)
  - [Missing LHTaskMethod Annotation](#missing-lhtaskmethod-annotation)
- [Configurations](#configurations)
  - [Passing Configurations](#passing-configurations)
  - [Expressions Expansion](#expressions-expansion)
  - [LittleHorse Client Configurations](#littlehorse-client-configurations)
    - [Client](#client)
    - [Task Worker](#task-worker)
  - [LittleHorse Extension Configurations](#littlehorse-extension-configurations)
    - [Buildtime Configurations](#buildtime-configurations)
    - [Runtime Configurations](#runtime-configurations)
<!-- TOC -->

# Installation

<a href="https://central.sonatype.com/artifact/io.littlehorse/littlehorse-quarkus"><img alt="Maven Central" src="https://img.shields.io/maven-central/v/io.littlehorse/littlehorse-quarkus?label=latest"></a>

This extension is available at [Maven Central](https://central.sonatype.com/artifact/io.littlehorse/littlehorse-quarkus).

Gradle:

```groovy
implementation "io.littlehorse:littlehorse-quarkus:${lhVersion}"
```

Maven:

```xml
<dependency>
    <groupId>io.littlehorse</groupId>
    <artifactId>littlehorse-quarkus</artifactId>
    <version>${lhVersion}</version>
</dependency>
```

# Usage

## Default Beans

This extension provides [default beans](https://quarkus.io/guides/cdi-reference#default_beans) such as:

- `io.littlehorse.sdk.common.config.LHConfig`: This class is used to configure gRPC clients and LH tasks.
- `io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseBlockingStub`: LH gRPC blocking client.
- `io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseFutureStub`: LH gRPC async client.
- `io.littlehorse.quarkus.reactive.LittleHorseReactiveStub`: LH gRPC reactive client.

Examples:

```java
@ApplicationScoped
public class MyService {

    private final LittleHorseBlockingStub blockingStub;

    public MyService(LittleHorseBlockingStub blockingStub) {
        this.blockingStub = blockingStub;
    }
}
```

```java
@ApplicationScoped
public class MyService {

    @Inject
    private LittleHorseBlockingStub blockingStub;
}
```

### Custom gRPC client interceptors

With the LittleHorse Java SDK 1.4, you can register a gRPC `ClientInterceptor` by
providing your own `LHConfig` bean. The extension uses this bean for the blocking,
future, and reactive clients, so you can keep injecting the same stubs.

For example, add this class to your application to log the method name of each
outgoing RPC without logging request data.

```java
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.MethodDescriptor;
import io.littlehorse.sdk.common.config.LHConfig;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.jboss.logging.Logger;

@Singleton
public class LittleHorseConfiguration {

    @Produces
    @Singleton
    public LHConfig config() {
        return LHConfig.newBuilder()
                .loadFromEnvVariables()
                .addClientInterceptor(new RpcLogger())
                .build();
    }

    static class RpcLogger implements ClientInterceptor {
        private static final Logger LOG = Logger.getLogger(RpcLogger.class);

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
            LOG.infof("Calling %s", method.getFullMethodName());
            return next.newCall(method, options);
        }
    }
}
```

Call `getServerVersion(Empty.getDefaultInstance())` on an injected blocking stub
and look for `GetServerVersion` in the application log.

This producer replaces the extension's default `LHConfig` producer. The example
reads SDK environment variables such as `LHC_API_HOST` and `LHC_API_PORT`.
If you use settings from `application.properties` or CDI type adapters, load
those settings and register the adapters on the builder yourself.

> **SDK 1.4.0:** Keep `LHC_GRPC_RESOURCE_EXHAUSTED_RETRY` at its default value
> of `true`. Setting it to `false` also disables custom client interceptors.

More about dependency injections at:

- [Introduction to CDI](https://quarkus.io/guides/cdi)
- [CDI Reference](https://quarkus.io/guides/cdi-reference)

## Creating a Task

Create a class and add the annotation `@LHTask`. Then, you can specify a task method using the `@LHTaskMethod` annotation.

```java
@LHTask
public class GreetingsTask {

    @LHTaskMethod("greetings-task")
    public void print(String name) {
        System.out.println("Hello " + name);
    }
}
```

And that is it, Quarkus will take care of starting and stopping your task.
Additionally, Quarkus will register the [TaskDef](https://littlehorse.io/docs/server/concepts/tasks#register-the-taskdef-and-start-polling) when starting the application.

By default `@LHTask` is created as a `@Singleton` bean, but you can change it adding `@Dependent`.

Supported scopes:

| Annotation   | Instances               |
|--------------|-------------------------|
| `@Singleton` | One per application     |
| `@Dependent` | One per injection point |


More about tasks at: [Your First Task Worker](https://littlehorse.io/docs/getting-started/your-first-task-worker)
and [Tasks and Task Workers](https://littlehorse.io/docs/server/concepts/tasks).

## Registering a Workflow

As well as with tasks, for workflows you have to create a class and add the `@LHWorkflow` annotation.
Additionally, you have to implement the `LHWorkflowDefinition` interface.

```java
@LHWorkflow("greetings")
public class GreetingsWorkflow implements LHWorkflowDefinition {

    @Override
    public void define(WorkflowThread wf) {
        WfRunVariable name = wf.declareStr("name");
        wf.execute("greetings-task", name);
    }
}
```

Quarkus will register the [WfSpec](https://littlehorse.io/docs/server/concepts/workflows#the-wfspec) when starting the application.

Another way to register workflows is creating a `WorkflowProducer` class, example:

```java
@ApplicationScoped
public class WorkflowProducer {

    @LHWorkflow("hello-world")
    public void helloWorld(WorkflowThread wf) {
        wf.execute("print", "Hello World!");
    }

    @LHWorkflow("test")
    public void test(WorkflowThread wf) {
        wf.execute("print", "This is a test!");
    }
}
```

As you can see in the example above, you can add methods as workflows, this could be useful in some cases.

A class example with both task and workflow:

```java
@LHTask
public class HelloWorldWorker {

    @LHWorkflow("hello-world")
    public void helloWorldWorkflow(WorkflowThread wf) {
        wf.execute("hello-world", wf.declareStr("name"));
    }

    @LHTaskMethod("hello-world")
    public void helloWorldTask(String name) {
        System.out.println("Hello " + name);
    }
}
```

More about workflows at: [Your First WfSpec](https://littlehorse.io/docs/getting-started/your-first-wfspec)
and [Workflows](https://littlehorse.io/docs/server/concepts/workflows).

It is also possible to configure the workflow. In the next example we add a **parent wf**:

```java
@LHTask
public class ChildWorkflow {
    public static final String GREETINGS_TASK = "greetings";
    public static final String NAME_VARIABLE = "name";
    public static final String PARENT_WF = "parent-wf";
    public static final String CHILD_WF = "child-wf";

    @LHWorkflow(PARENT_WF)
    public void parent(WorkflowThread wf) {
        wf.execute(GREETINGS_TASK, PARENT_WF, wf.declareStr(NAME_VARIABLE).asPublic());
    }

    @LHWorkflow(value = CHILD_WF, parent = PARENT_WF)
    public void child(WorkflowThread wf) {
        wf.execute(GREETINGS_TASK, CHILD_WF, wf.declareStr(NAME_VARIABLE).asInherited());
    }

    @LHTaskMethod(GREETINGS_TASK)
    public void greetings(String wfName, String name) {
        System.out.printf("Hello %s from %s %n", name, wfName);
    }
}
```

## Registering User Tasks

For a Struct-backed User Task, reference a named `@LHStructDef` class as the result:

```java
@LHStructDef("approval-result")
public record ApprovalResult(Boolean approved) {}

@LHUserTaskDef(value = "approve-loan", result = ApprovalResult.class)
public class ApproveLoan {}
```

`@LHUserTaskDef` declares metadata only. It does not make the annotated class a CDI bean.
Use `quarkus.littlehorse.user-tasks.approve-loan.register.enabled=false` to skip registration
of this task rather than relying on CDI bean conditions.
Enable registration of the result StructDef so the extension can use its versioned ID.
To reference an existing FormDef for that StructDef, add `form = "approval-form"`.
Omit `formVersion` for the latest version at task creation, or set it to a specific
version (starting at `0`). The extension does not create forms.
See the [Struct-backed User Tasks example](../../examples/struct-user-tasks).

For a field-based User Task, use `@LHUserTaskForm`:
Then you can add any number of fields (`@UserTaskField`).

```java
@LHUserTaskForm("approve-user-task")
public class ApproveForm {

    @UserTaskField(
            displayName = "Approved?",
            description = "Reply 'true' if this is an acceptable request.")
    public boolean isApproved;
}
```

Quarkus will register the [UserTaskDef](https://littlehorse.io/docs/server/concepts/user-tasks#create-the-usertaskdef)
when starting the application.

More about user tasks at: [User Tasks](https://littlehorse.io/docs/server/concepts/user-tasks).

## Registering Structs

A `StructDef` is a user-definable schema for structured objects in LittleHorse.
Getting started with structs is as simple as creating a model object and annotating
it with `@LHStructDef`.

```java
@LHStructDef("person")
public class Person {
    private String firstName;
    private String lastName;

    public Person() {}

    public Person(String firstName, String lastName) {
        this.firstName = firstName;
        this.lastName = lastName;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }
}
```

Quarkus will register the [StructDef](https://littlehorse.io/docs/server/concepts/structdefs#define-the-structdef)
when starting the application.

### Configured StructDef Names

The `@LHStructDef` name may contain a LittleHorse SDK placeholder template. This is useful when the
deployed StructDef name is not known when the application is compiled:

```java
@LHStructDef("${customer.struct.name}")
public class Customer {
    // fields, constructors, getters, and setters
}
```

Supply the value through any Quarkus configuration source, for example
`application.properties`:

```properties
customer.struct.name=customer-acme
```

The extension registers the StructDef as `customer-acme` and supplies the same resolved name when
the class is used by a workflow or task. For example,
`wf.declareStruct("customer", Customer.class)` declares a variable backed by the
`customer-acme` StructDef.

### Java Record StructDefs

Java records can define immutable StructDefs without JavaBean boilerplate:

```java
@LHStructDef("person")
public record Person(String firstName, String lastName) {}
```

The LittleHorse SDK uses the record's canonical constructor during deserialization. Record
components support the same StructDef field annotations as JavaBean properties.

### Mutually exclusive fields (OneOf)

With LittleHorse 1.4, use the SDK's `io.littlehorse.sdk.worker.LHStructOneOf` to allow
zero or one selection per group. Quarkus registers the SDK schema automatically.

```java
@LHStructDef("contact")
public record Contact(
        String name,
        @LHStructOneOf(group = "channel") String email,
        @LHStructOneOf(group = "channel") String phone) {}
```

Use reference types. Java `null` leaves an alternative unselected. An empty string, zero,
or `false` selects it. Omit unselected fields on the wire. The SDK rejects simultaneous
selections and explicit wire nulls. Alternatives cannot have defaults or be marked nullable.

You can also annotate a helper record with `@LHStructOneOf` and use it as a component.
The component name becomes the group name. Workflows access the alternatives directly
on the parent Struct. See the [Payment record](../../integration-tests/littlehorse-quarkus/src/main/java/io/littlehorse/structs/Payment.java)
for both styles.

For native applications, see [Native Build](#native-build) if a workflow depends on
runtime configuration that prevents build-time type discovery.

### Anonymous Inline Structs

Use an unannotated Java bean when a schema should be embedded directly in a WfSpec or TaskDef
instead of registered as a named StructDef:

```java
public class DeliveryAddress {
    // fields, blank constructor, getters, and setters
}

@LHTaskMethod("normalize-address")
@LHType(isInlineStruct = true)
public DeliveryAddress normalizeAddress(
        @LHType(isInlineStruct = true) DeliveryAddress address) {
    return address;
}
```

Declare workflow variables with the same embedded schema:

```java
WfRunVariable address =
        wf.declareInlineStruct("address", DeliveryAddress.class).required();
```

Unannotated Java beans and records nested inside an inline struct are embedded recursively,
including types used as native array elements and typed map values. Runtime Struct values are
anonymous and do not carry a `StructDefId`.

The extension registers inline types reachable from task signatures for native-image reflection.
For native builds, it also compiles workflow definitions during augmentation and registers the
classes returned by the SDK's `Workflow.getReferencedJavaTypes()`. This discovers workflow-only
types passed through variables or helper methods, nested JavaBean properties, typed arrays and
maps, and types used in child threads, handlers, and event registrations. No extra annotation is
needed for these types when the definition can run at build time.

Both `@LHWorkflow` classes implementing `LHWorkflowDefinition` and `@LHWorkflow` methods are
supported. Discovery constructs a separate instance using its no-argument constructor; static
workflow methods do not require an instance. CDI injection is not available during this pass. Annotated type adapters are also constructed
with their no-argument constructors, honoring adapter enablement configuration available at build
time. Adapters supplied through CDI producers or requiring injection need the manual reflection
fallback; changes to adapter configuration at runtime can also require that fallback.
Configured StructDef names use configuration available at build time. Constructors and workflow
definitions should be side-effect free, since discovery executes them in addition to normal
runtime registration. JVM builds do not perform this extra compilation.

> [!IMPORTANT]
> If a workflow cannot compile without runtime CDI dependencies or runtime-only configuration,
> discovery logs a warning and leaves runtime registration unchanged. Annotate its workflow-only
> types with `@LHReflectiveType`. Also use this fallback for types selected by branches that differ
> between build time and runtime:
>
> ```java
> @LHReflectiveType
> public class DeliveryAddress {
>     // fields, blank constructor, getters, and setters
> }
> ```
> `@LHReflectiveType` also discovers nested JavaBean property types recursively. Quarkus
> `@RegisterForReflection` remains available as a lower-level alternative when its direct reflection
> configuration is sufficient.

### Raw InlineStruct Values

Prefer the annotated Java type for normal StructDef task inputs and outputs. For advanced workers
that need to handle raw `InlineStruct` values, bind the raw value to a StructDef using
`@LHType(structDefName = ...)`:

```java
@LHTaskMethod("create-customer")
@LHType(structDefName = "${customer.response.struct.name}")
public InlineStruct createCustomer(String name, String email) {
    return InlineStruct.newBuilder()
            // Add fields compatible with the Customer StructDef.
            .build();
}

@LHTaskMethod("email-customer")
public String emailCustomer(
        @LHType(structDefName = "${customer.request.struct.name}") InlineStruct customer,
        String message) {
    String email = customer.getFieldsOrThrow("email").getValue().getStr();
    return "Sent to " + email;
}
```

The extension records `@LHType.structDefName` templates at build time and supplies their
placeholder values from any Quarkus configuration source when constructing the worker. The
referenced StructDefs do not need corresponding local `@LHStructDef` classes:

```properties
customer.request.struct.name=external-customer-request
customer.response.struct.name=external-customer-response
```

This only supplies the StructDef names used for task registration, input deserialization, and
output serialization. It does not register synthetic StructDefs; externally defined StructDefs
remain owned and registered by the consuming application.

`@LHType.structDefName` follows the LittleHorse SDK placeholder syntax and supports
`${placeholder}` expressions. SDK-owned worker annotations do not support configuration-expression
defaults such as `${placeholder:default}`. This applies consistently to `@LHType`,
`@LHTaskMethod`, and `@LHStructDef`.

If the same placeholder appears in multiple task annotation locations, matching resolved values
are reused. Conflicting resolved values fail startup, and a missing value reports the missing
configuration key. Placeholders supplied by scanned `@LHStructDef` classes continue to work as
before.

See the complete [Inline StructDef example](../../examples/inline-struct-def) for the typed
anonymous form and the [Inline Structs example](../../examples/inline-structs) for raw
StructDef-bound values.

More about structs at: [StructDef](https://littlehorse.io/docs/server/concepts/structdefs).

## Registering Type Adapters

Type Adapters allow the LittleHorse SDK to convert between your types and LittleHorse's native typing system.
Check available type adapters at [Type Adapter Interfaces](https://littlehorse.io/docs/server/developer-guide/sdk-type-adapters#type-adapter-interfaces).

Annotate a type adapter class with the `@LHTypeAdapter` annotation specifying the target `VariableType` and the adapted Java class. Quarkus will register the type adapter for you. Example:

```java
@LHTypeAdapter(variableType = VariableType.STR, adaptedType = UUID.class)
public class UUIDTypeAdapter implements LHStringAdapter<UUID> {

    @Override
    public String toString(UUID src) {
        return src.toString();
    }

    @Override
    public UUID fromString(String src) {
        return UUID.fromString(src);
    }

    @Override
    public Class<UUID> getTypeClass() {
        return UUID.class;
    }
}
```

More about type adapters at: [SDK Type Adapters](https://littlehorse.io/docs/server/developer-guide/sdk-type-adapters).

## LittleHorse Clients

In case you are developing a [REST application](https://quarkus.io/guides/rest),
you can inject a `LittleHorseBlockingStub` client:

```java
@Path("/hello")
public class GreetingsResource {

    @Inject
    private LittleHorseBlockingStub blockingStub;

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String hello(@QueryParam("name") String name) {
        RunWfRequest request = RunWfRequest.newBuilder()
                .setWfSpecName("greetings")
                .putVariables("name", LHLibUtil.objToVarVal(name)).build();

        return blockingStub.runWf(request)
                .getId().getId();
    }
}
```

In case you are developing a [Reactive Application](https://quarkus.io/guides/getting-started-reactive),
you can inject a `LittleHorseReactiveStub`:

```java
@Path("/hello")
public class GreetingsResource {

    @Inject
    private LittleHorseReactiveStub reactiveStub;

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Uni<String> hello(@QueryParam("name") String name) {
        RunWfRequest request = RunWfRequest.newBuilder()
                .setWfSpecName("greetings")
                .putVariables("name", LHLibUtil.objToVarVal(name))
                .build();

        return reactiveStub.runWf(request)
                .map(wfRun -> wfRun.getId().getId());
    }
}
```

## Dependency Injection

Classes annotated with `@LHTask`, `@LHWorkflow`, `@LHUserTaskForm`, or `@LHTypeAdapter`, along with
JavaBean classes annotated with `@LHStructDef`, are marked as beans and managed by Quarkus
[CDI](https://quarkus.io/guides/cdi), so it is possible to inject other beans into them. A class
that declares a method-level `@LHWorkflow` must otherwise be a CDI bean, for example by adding
`@ApplicationScoped`.

Record StructDefs are immutable data carriers and are not CDI beans. Use a JavaBean StructDef when
the StructDef class itself needs injected dependencies.

```java
@LHTask
public class GreetingsTask {

    @Inject
    private GreetingsService service;

    @LHTaskMethod("greetings")
    public String greetings(String name) {
        return service.sayHello(name);
    }
}
```

## Enabling Task Health Checks

Add `quarkus-smallrye-health` to your project.

```groovy
implementation "io.quarkus:quarkus-smallrye-health"
```

This extension automatically contributes the health status of every managed `LHTaskWorker` to the
Quarkus health checks.

To disable this feature, you have to pass `quarkus.littlehorse.health.enabled=false`
config at build time (either `jar` or `native`). Example:

```shell
./gradlew build -Dquarkus.littlehorse.health.enabled=false
```

More about Quarkus health checks at: [SmallRye Health](https://quarkus.io/guides/smallrye-health).

## Native Build

This extension fully supports native build.

Annotated record StructDefs and non-Java component types reachable through their components are
automatically registered for reflection, including array elements and typed map values.

Run next command in your project root folder:

```shell
./gradlew build \
-Dquarkus.native.enabled=true \
-Dquarkus.package.jar.enabled=false
```

More at [Building a Native Executable](https://quarkus.io/guides/building-native-image).

## Tests

LH provides a [Testcontainer](https://testcontainers.com/) implementation to allow you to test your integrations.
This library is available at [Maven Central](https://central.sonatype.com/artifact/io.littlehorse/littlehorse-test-utils-container).

Add it into your dependencies:

```groovy
dependencies {
    testImplementation "io.littlehorse:littlehorse-test-utils-container:${lhVersion}"
}
```

Create a
[QuarkusTestResourceLifecycleManager](https://quarkus.io/guides/getting-started-testing#starting-services-before-the-quarkus-application-starts)
and start LittleHorse:

```java
public class ContainersTestResource implements QuarkusTestResourceLifecycleManager {

    private final LittleHorseCluster cluster = LittleHorseCluster.newBuilder()
            .withKafkaImage("apache/kafka:latest")
            .withLittlehorseImage("ghcr.io/littlehorse-enterprises/littlehorse/lh-server:latest")
            .build();

    @Override
    public Map<String, String> start() {
        cluster.start();
        return cluster.getClientConfig();
    }

    @Override
    public void stop() {
        cluster.stop();
    }
}
```

Add the test resource to your test:

```java
@QuarkusTest
@QuarkusTestResource(ContainersTestResource.class)
class YourTest {

    @Inject
    LittleHorseBlockingStub blockingStub;

    @Test
    void yourTest() {

    }
}
```

As you can see in the example above, you can inject a blocking stub client into the test.

It is highly recommended to add [Awaitility](http://www.awaitility.org/) and [REST Assured](https://rest-assured.io/)
libraries:

```groovy
dependencies {
    testImplementation "io.rest-assured:rest-assured:${restAssuredVersion}"
    testImplementation "org.awaitility:awaitility:${awaitilityVersion}"
}
```

More about tests at: [Testing Your Quarkus Application](https://quarkus.io/guides/getting-started-testing).

# Troubleshooting

## Transactional LHTaskMethod

It is very common to persist data into relational databases inside methods annotated with
`@LHTaskMethod`. It is also common to use frameworks like
[Hibernate](https://quarkus.io/guides/hibernate-orm),
or, in the case of Quarkus, [Panache](https://quarkus.io/guides/hibernate-orm-panache).

Every `@LHTaskMethod` needs an
[LHTaskWorker](https://littlehorse.io/docs/server/developer-guide/task-worker-development), which
is created and managed by the LittleHorse Quarkus extension. Workers invoke task methods on their
own threads, where request and transaction contexts are not automatically active. Therefore, you
could receive a `ContextNotActiveException`, for example:

```
jakarta.enterprise.context.ContextNotActiveException: Cannot use the EntityManager/Session because neither
a transaction nor a CDI request context is active. Consider adding @Transactional to your method to
automatically activate a transaction, or @ActivateRequestContext if you have valid reasons not to use transactions.
```

To avoid this, you should add `@Transactional` to your service method, example:

```java
@ApplicationScoped
public class MyService {
    @Inject
    private MyRepository repository;

    @Transactional
    public void saveEntity(MyEntity myEntity) {
        repository.persist(myEntity);
    }
}
```

And, you should invoke this service in your task, example:

```java
@LHTask
public class MyTask {
    @Inject
    private MyService service;

    @LHTaskMethod("my-task")
    public void persist(MyEntity myEntity) {
        service.saveEntity(name);
    }
}
```

## Missing LHTaskMethod Annotation

In LH an [LHTaskWorker](https://littlehorse.io/docs/server/developer-guide/task-worker-development)
uses [Reflection](https://www.oracle.com/technical-resources/articles/java/javareflection.html)
to identify the `@LHTaskMethod` to run. Quarkus lists these classes
and then register them for reflection (more at [Registering for reflection](https://quarkus.io/guides/writing-native-applications-tips#registering-for-reflection)).

But, there are some annotations which could change this behavior. An example of this
is adding the annotation `@Transactional` to a `@LHTaskMethod`:

```java
@LHTask
public class MyTask {
    @Inject
    private MyService service;

    @LHTaskMethod("my-task")
    @Transactional
    public void persist(MyEntity myEntity) {
        service.saveEntity(name);
    }
}
```

When adding the annotation `@Transactional` quarkus creates a
[Class Proxy](https://quarkus.io/guides/cdi#client_proxies),
making it impossible for LH to find the `@LHTaskMethod` under the hood.
You will receive a `TaskSchemaMismatchError`, example:

```
io.littlehorse.sdk.common.exception.TaskSchemaMismatchError: Couldn't find annotated
@LHTaskMethod for taskDef greetings on class io.littlehorse.tasks.MyTask_Subclass
```

For that reason, it is recommended to move the annotation `@Transactional` into a service class.

# Configurations

More about configurations at: [Configuration Reference Guide](https://quarkus.io/guides/config-reference).

## Passing Configurations

Quarkus supports multiple configuration sources.

Some examples could be:

* **Environment Variables:** Adding a variable (ex: `LHC_API_PORT=2023`) to the OS/Container.
* **System Properties:** Adding a `-D` property (ex: `-Dlhc.api.port=2023`) to the command line when running the
  artifact.
* **Property File:** Adding a property entry (ex: `lhc.api.port=2023`) into the `application.properties` file.

## Expressions Expansion

This extension supports [Expressions Expansion](https://smallrye.io/smallrye-config/Main/config/expressions/)
for configurations.

For values evaluated directly by the Quarkus extension, an expression string is a mix of plain
strings and expression segments wrapped by the sequence `${ … }`. The expression expansion engine
supports the following segments. This applies to `@LHWorkflow`, its nested
`@LHExponentialBackoffRetry`, and `@LHUserTaskForm` values:

`${expression:value}` - Provides a default value after the `:` if the expansion doesn’t find a value.
`${my.prop${compose}}` - Composed expressions. Inner expressions are resolved first.
`${my.prop}${my.prop}` - Multiple expressions.

The LittleHorse SDK-owned `@LHTaskMethod`, `@LHStructDef`, and `@LHType` annotations support plain
`${placeholder}` substitution only, as described in [Raw InlineStruct Values](#raw-inlinestruct-values).

Examples:

```java
@LHWorkflow(
        value = "${my.wf.name}",
        defaultTaskExponentialBackoffRetry =
                @LHExponentialBackoffRetry(
                        baseIntervalMs = "${retry.base.interval.ms}",
                        maxDelayMs = "${retry.max.delay.ms}",
                        multiplier = "${retry.multiplier}"))
public class GreetingsWorkflow implements LHWorkflowDefinition {

    @ConfigProperty(name = "my.task.name")
    String taskPrintName;

    @Override
    public void define(WorkflowThread wf) {
        wf.execute(taskPrintName, wf.declareStr("name"));
    }
}

@LHTask
public class PrintTask {

    @LHTaskMethod("${my.task.name}")
    public void print(String name) {
        System.out.println("Hello " + name);
    }
}
```

## LittleHorse Client Configurations

More about LH Configurations at: [Workers/Clients Configurations](https://littlehorse.io/docs/server/operations/client-configuration)
and [Configuring the Clients](https://littlehorse.io/docs/server/developer-guide/client-configuration).

### Client

``lhc.api.host``
The bootstrap host for the LittleHorse Server.

* Type: string
* Default: localhost
* Importance: high

``lhc.api.port``
The bootstrap port for the LittleHorse Server.

* Type: int
* Default: 2023
* Importance: high

``lhc.api.protocol``
The bootstrap protocol for the LittleHorse Server.

* Type: string
* Default: PLAINTEXT
* Valid values: [PLAINTEXT, TLS]
* Importance: high

``lhc.tenant.id``
Tenant ID which represents a logically isolated environment within LittleHorse.

* Type: string
* Default: default
* Importance: medium

``lhc.ca.cert``
Optional location of CA Cert file that issued the server side certificates. For TLS and mTLS connection.

* Type: string
* Default: null
* Importance: low

``lhc.client.cert``
Optional location of Client Cert file for mTLS connection.

* Type: string
* Default: null
* Importance: low

``lhc.client.key``
Optional location of Client Private Key file for mTLS connection.

* Type: string
* Default: null
* Importance: low

``lhc.grpc.keepalive.time.ms``
Time in milliseconds to configure keepalive pings on the grpc client.

* Type: long
* Default: 45000 (45 seconds)
* Importance: low

``lhc.grpc.keepalive.timeout.ms``
Time in milliseconds to configure the timeout for the keepalive pings on the grpc client.

* Type: long
* Default: 5000 (5 seconds)
* Importance: low

``lhc.grpc.resource.exhausted.retry``
Enables transparent retries for unary gRPC calls rejected with `RESOURCE_EXHAUSTED`.

* Type: boolean
* Default: true
* Importance: low

``lhc.inflight.tasks``
The maximum number of in-flight tasks per polling thread.

* Type: int
* Default: 1
* Importance: medium

``lhc.oauth.access.token.url``
Optional Access Token URL provided by the OAuth Authorization Server. Used by the Worker to obtain a token using client credentials flow.

* Type: string
* Default: null
* Importance: low

``lhc.oauth.client.id``
Optional OAuth2 Client Id. Used by the Worker to identify itself at an Authorization Server. Client Credentials Flow.

* Type: string
* Default: null
* Importance: low

``lhc.oauth.client.secret``
Optional OAuth2 Client Secret. Used by the Worker to identify itself at an Authorization Server. Client Credentials Flow.

* Type: password
* Default: null
* Importance: low

### Task Worker

``lhw.num.worker.threads``
The number of worker threads to run. It allows you to improve the task execution's performance parallelizing the tasks assigned to this worker.

* Type: int
* Default: 2
* Importance: medium

``lhw.task.worker.id``
Unique identifier for the Task Worker. It is used by the LittleHorse cluster to load balance the worker requests across all servers. Additionally, it is journalled on every `TaskAttempt` run by the Task Worker, so that you can more easily debug where a request was executed from. It is recommended to set this value for production environments.

* Type: string
* Default: a random value
* Importance: medium

``lhw.task.worker.version``
Optional version identifier. Intended to be informative. Useful when you're running different versions of a worker. Along with the `lhw.task.worker.id`, this is journalled on every `TaskAttempt`.

* Type: string
* Default: ""
* Importance: medium

## LittleHorse Extension Configurations

### Buildtime Configurations

``quarkus.littlehorse.health.enabled``
Enables health checks for the running `LHTaskWorker` list.

* Type: boolean
* Default: true
* Importance: low

### Runtime Configurations

``quarkus.littlehorse.health.statuses``
Defines which statuses are valid to declare the `LHTaskWorker` healthy.

* Type: list<string>
* Default: HEALTHY,SERVER_REBALANCING
* Valid values: [HEALTHY, SERVER_REBALANCING]
* Importance: medium

``quarkus.littlehorse.tasks.start.enabled``
Automatically starts all `LHTaskWorker` found.
To configure a specific task by its name, pass the name as follows:
`quarkus.littlehorse.tasks.{taskDefName}.start.enabled`.

* Type: boolean
* Default: true
* Importance: medium

``quarkus.littlehorse.tasks.register.enabled``
Registers all `TaskDef` found when starting the application.
To configure a specific task by its name, pass the name as follows:
`quarkus.littlehorse.tasks.{taskDefName}.register.enabled`.

* Type: boolean
* Default: true
* Importance: medium

``quarkus.littlehorse.workflows.register.enabled``
Registers all `WfSpec` found when starting the application.
To configure a specific workflow by its name, pass the name as follows:
`quarkus.littlehorse.workflows.{wfSpecName}.register.enabled`.

* Type: boolean
* Default: true
* Importance: medium

``quarkus.littlehorse.user-tasks.register.enabled``
Registers all `UserTaskDef` found when starting the application.
To configure a specific user task by its name, pass the name as follows:
`quarkus.littlehorse.user-tasks.{userTaskDefName}.register.enabled`.

* Type: boolean
* Default: true
* Importance: medium

``quarkus.littlehorse.structs.register.enabled``
Registers all `StructDef` found when starting the application.
To configure a specific struct by its name, pass the name as follows:
`quarkus.littlehorse.structs.{structDefName}.register.enabled`.

* Type: boolean
* Default: true
* Importance: medium

``quarkus.littlehorse.structs.{structDefName}.register.compatibility``
Configure compatibility for a specific struct by its name.

* Type: string
* Default: NO_SCHEMA_UPDATES
* Valid values: [NO_SCHEMA_UPDATES, FULLY_COMPATIBLE_SCHEMA_UPDATES] (see [StructDefCompatibilityType](https://littlehorse.io/docs/server/api#structdefcompatibilitytype))
* Importance: medium

``quarkus.littlehorse.type-adapters.register.enabled``
Registers all `LHTypeAdapter` found when starting the application.
To configure a specific type adapter by its name, pass the name as follows:
`quarkus.littlehorse.type-adapters."{typeAdapterClassName}".register.enabled`.

* Type: boolean
* Default: true
* Importance: medium
