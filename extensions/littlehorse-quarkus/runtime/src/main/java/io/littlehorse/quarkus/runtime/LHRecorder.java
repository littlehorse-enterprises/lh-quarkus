package io.littlehorse.quarkus.runtime;

import io.littlehorse.quarkus.config.ConfigEvaluator;
import io.littlehorse.quarkus.config.LHRuntimeConfig;
import io.littlehorse.quarkus.runtime.health.LHTaskStatus;
import io.littlehorse.quarkus.runtime.recordable.LHRecordableDependenciesGraph;
import io.littlehorse.quarkus.runtime.recordable.LHStructDefRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHTaskMethodRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHUserTaskDefRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHUserTaskFormRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHWorkflowRecordable;
import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.quarkus.task.LHUserTaskForm;
import io.littlehorse.quarkus.workflow.LHWorkflow;
import io.littlehorse.sdk.common.config.LHConfig;
import io.littlehorse.sdk.common.proto.FormDefReference;
import io.littlehorse.sdk.common.proto.LittleHorseGrpc.LittleHorseBlockingStub;
import io.littlehorse.sdk.common.proto.PutStructDefRequest;
import io.littlehorse.sdk.common.proto.PutUserTaskDefRequest;
import io.littlehorse.sdk.common.proto.StructDefCompatibilityType;
import io.littlehorse.sdk.common.proto.StructDefId;
import io.littlehorse.sdk.usertask.UserTaskSchema;
import io.littlehorse.sdk.wfsdk.Workflow;
import io.littlehorse.sdk.wfsdk.internal.structdefutil.LHStructDefType;
import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHTaskMethod;
import io.littlehorse.sdk.worker.LHTaskWorker;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.ShutdownContext;
import io.quarkus.runtime.annotations.Recorder;

import jakarta.enterprise.inject.spi.CDI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Recorder
public class LHRecorder {
    private static final Logger log = LoggerFactory.getLogger(LHRecorder.class);
    private final RuntimeValue<LHRuntimeConfig> runtimeConfig;

    public LHRecorder(RuntimeValue<LHRuntimeConfig> runtimeConfig) {
        this.runtimeConfig = runtimeConfig;
    }

    public void registerAndStartTasks(
            List<LHTaskMethodRecordable> taskMethodRecordables,
            List<LHStructDefRecordable> structDefRecordables,
            ShutdownContext shutdownContext) {
        // Tasks may accept or return StructDef types whose names contain `${...}` placeholders, so
        // the StructDef placeholder values must be available when resolving task parameter/return
        // types.
        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        Map<String, String> structPlaceholderValues =
                computeStructPlaceholderValues(structDefRecordables);
        taskMethodRecordables.stream()
                .filter(recordable -> doesBeanExist(recordable.getBeanClass()))
                .forEach(recordable -> {
                    Map<String, String> placeholderValues = computeTaskPlaceholderValues(
                            configEvaluator, structPlaceholderValues, recordable);
                    recordable.setPlaceholderValues(placeholderValues);
                    registerAndStartTask(recordable, shutdownContext);
                });
    }

    private static Map<String, String> computeTaskPlaceholderValues(
            ConfigEvaluator configEvaluator,
            Map<String, String> structPlaceholderValues,
            LHTaskMethodRecordable recordable) {
        Map<String, String> placeholderValues = new LinkedHashMap<>();
        mergePlaceholderValues(placeholderValues, structPlaceholderValues);
        mergeTemplatePlaceholderValues(placeholderValues, configEvaluator, recordable.getName());
        recordable.getStructDefNameTemplates().stream()
                .sorted()
                .forEach(template -> mergeTemplatePlaceholderValues(
                        placeholderValues, configEvaluator, template));
        return Map.copyOf(placeholderValues);
    }

    private static void mergeTemplatePlaceholderValues(
            Map<String, String> placeholderValues,
            ConfigEvaluator configEvaluator,
            String template) {
        ConfigEvaluator.ConfigExpression expanded = configEvaluator.expand(template);
        mergePlaceholderValues(placeholderValues, expanded.getMembers());
    }

    private static void mergePlaceholderValues(
            Map<String, String> placeholderValues, Map<String, String> additions) {
        additions.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry ->
                        mergePlaceholderValue(placeholderValues, entry.getKey(), entry.getValue()));
    }

    private static void mergePlaceholderValue(
            Map<String, String> placeholderValues, String key, String value) {
        String existingValue = placeholderValues.putIfAbsent(key, value);
        if (existingValue != null && !existingValue.equals(value)) {
            throw new IllegalStateException(
                    "Conflicting values for configuration placeholder '%s': '%s' and '%s'"
                            .formatted(key, existingValue, value));
        }
    }

    private void registerAndStartTask(
            LHTaskMethodRecordable recordable, ShutdownContext shutdownContext) {

        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        String expandedName = configEvaluator.expand(recordable.getName()).asString();
        Optional<LHRuntimeConfig.TaskConfig> taskConfig =
                Optional.ofNullable(getLHRuntimeConfig().specificTaskConfigs().get(expandedName));

        boolean registerTask = taskConfig
                .map(LHRuntimeConfig.TaskConfig::registerEnabled)
                .orElse(getLHRuntimeConfig().tasksRegisterEnabled());
        boolean startTask = taskConfig
                .map(LHRuntimeConfig.TaskConfig::startEnabled)
                .orElse(getLHRuntimeConfig().tasksStartEnabled());

        LHConfig config = getBean(LHConfig.class);
        LHTaskStatusesContainer taskStatusesContainer = getBean(LHTaskStatusesContainer.class);
        LHTaskWorker worker = new LHTaskWorker(
                getBean(recordable.getBeanClass()),
                recordable.getName(),
                config,
                recordable.getPlaceholderValues());
        shutdownContext.addShutdownTask(new ShutdownContext.CloseRunnable(worker));

        if (registerTask) {
            logEvent("Registering", LHTaskMethod.class, expandedName);
            worker.registerTaskDef();
        }

        if (startTask) {
            taskStatusesContainer.add(new LHTaskStatus(worker));
            logEvent("Starting", LHTaskMethod.class, expandedName);
            worker.start();
        }
    }

    public void registerLHWorkflows(
            List<LHWorkflowRecordable> workflowRecordables,
            List<LHStructDefRecordable> structDefRecordables) {
        // Workflows may reference StructDefs (e.g. via declareStruct) whose names contain `${...}`
        // placeholders, so they must be resolved with the same placeholder values as the
        // StructDefs.
        Map<String, String> placeholderValues =
                computeStructPlaceholderValues(structDefRecordables);
        List<LHWorkflowRecordable> existingRecordables = workflowRecordables.stream()
                .filter(recordable -> doesBeanExist(recordable.getBeanClass()))
                .toList();
        existingRecordables.forEach(
                recordable -> recordable.setPlaceholderValues(placeholderValues));

        LHRecordableDependenciesGraph<LHWorkflowRecordable> workflowRecordableGraph =
                new LHRecordableDependenciesGraph<>(existingRecordables);
        workflowRecordableGraph.toOrderedList().forEach(this::registerLHWorkflow);
    }

    private void registerLHWorkflow(LHWorkflowRecordable recordable) {
        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        String expandedName = configEvaluator.expand(recordable.getName()).asString();
        Optional<LHRuntimeConfig.WorkflowConfig> workflowConfig = Optional.ofNullable(
                getLHRuntimeConfig().specificWorkflowConfigs().get(expandedName));

        boolean registerWorkflow = workflowConfig
                .map(LHRuntimeConfig.WorkflowConfig::registerEnabled)
                .orElse(getLHRuntimeConfig().workflowsRegisterEnabled());

        if (!registerWorkflow) return;

        Workflow workflow = recordable.toWorkflow();

        logEvent("Registering", LHWorkflow.class, expandedName);

        LHConfig config = getBean(LHConfig.class);
        workflow.registerWfSpec(config);
    }

    public void registerLHUserTaskForms(List<LHUserTaskFormRecordable> userTaskFormRecordables) {
        userTaskFormRecordables.stream()
                .filter(recordable -> doesBeanExist(recordable.getBeanClass()))
                .forEach(this::registerLHUserTaskForm);
    }

    private void registerLHUserTaskForm(LHUserTaskFormRecordable recordable) {
        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        String expandedName = configEvaluator.expand(recordable.getName()).asString();
        Optional<LHRuntimeConfig.UserTaskConfig> taskConfig = Optional.ofNullable(
                getLHRuntimeConfig().specificUserTaskConfigs().get(expandedName));

        boolean registerUserTask = taskConfig
                .map(LHRuntimeConfig.UserTaskConfig::registerEnabled)
                .orElse(getLHRuntimeConfig().userTaskRegisterEnabled());

        if (!registerUserTask) return;

        UserTaskSchema schema =
                new UserTaskSchema(getBean(recordable.getBeanClass()), expandedName);
        PutUserTaskDefRequest request = schema.compile();

        logEvent("Registering", LHUserTaskForm.class, expandedName);
        getBlockingStub().putUserTaskDef(request);
    }

    public RuntimeValue<Map<String, LHUserTaskDefRecordable>> prepareLHUserTaskDefs(
            List<LHUserTaskFormRecordable> forms, List<LHUserTaskDefRecordable> definitions) {
        if (definitions.isEmpty()) return new RuntimeValue<>(Map.of());
        Map<String, LHUserTaskDefRecordable> enabledDefinitions = new LinkedHashMap<>();
        ConfigEvaluator evaluator = getBean(ConfigEvaluator.class);
        for (var definition : definitions) {
            String name = evaluator.expand(definition.getName()).asString();
            if (!userTaskRegistrationEnabled(name)) continue;
            if (enabledDefinitions.putIfAbsent(name, definition) != null) {
                throw new IllegalStateException(
                        "Multiple @LHUserTaskDef declarations for '" + name + "'");
            }
        }

        if (enabledDefinitions.isEmpty()) return new RuntimeValue<>(Map.of());
        for (var form : forms) {
            if (!doesBeanExist(form.getBeanClass())) continue;
            String name = form.getExpandedName();
            if (enabledDefinitions.containsKey(name)) {
                throw new IllegalStateException(
                        "UserTaskDef '%s' is declared by both @LHUserTaskForm and @LHUserTaskDef"
                                .formatted(name));
            }
        }
        return new RuntimeValue<>(enabledDefinitions);
    }

    public void registerLHUserTaskDefs(
            RuntimeValue<Map<String, LHUserTaskDefRecordable>> enabledDefinitions,
            RuntimeValue<Map<String, StructDefId>> registeredStructDefs) {
        enabledDefinitions
                .getValue()
                .forEach((name, definition) ->
                        registerLHUserTaskDef(name, definition, registeredStructDefs.getValue()));
    }

    private boolean userTaskRegistrationEnabled(String name) {
        return Optional.ofNullable(
                        getLHRuntimeConfig().specificUserTaskConfigs().get(name))
                .map(LHRuntimeConfig.UserTaskConfig::registerEnabled)
                .orElse(getLHRuntimeConfig().userTaskRegisterEnabled());
    }

    private void registerLHUserTaskDef(
            String name,
            LHUserTaskDefRecordable definition,
            Map<String, StructDefId> registeredStructDefs) {
        ConfigEvaluator evaluator = getBean(ConfigEvaluator.class);
        String resultName =
                evaluator.expand(definition.getResultStructDefName()).asString();
        StructDefId resultId = registeredStructDefs.get(resultName);
        if (resultId == null) {
            throw new IllegalStateException(
                    "Cannot register UserTaskDef '%s': result StructDef '%s' was not registered. Enable its registration or disable this user task."
                            .formatted(name, resultName));
        }
        PutUserTaskDefRequest.Builder request =
                new UserTaskSchema(resultId, name).compile().toBuilder();
        if (!definition.getFormName().isEmpty()) {
            String formName = evaluator.expand(definition.getFormName()).asString();
            if (formName.isBlank()) {
                throw new IllegalArgumentException(
                        "UserTaskDef '%s' resolved a blank form name".formatted(name));
            }
            var reference = FormDefReference.newBuilder().setName(formName);
            if (definition.getFormVersion() >= 0) {
                reference.setVersion(definition.getFormVersion());
            }
            request.setFormDef(reference);
        }
        logEvent("Registering", LHUserTaskDef.class, name);
        getBlockingStub().putUserTaskDef(request.build());
    }

    public void registerLHStructDefs(List<LHStructDefRecordable> structDefRecordables) {
        registerLHStructDefsWithIds(structDefRecordables);
    }

    public RuntimeValue<Map<String, StructDefId>> registerLHStructDefsWithIds(
            List<LHStructDefRecordable> structDefRecordables) {
        List<LHStructDefRecordable> existingRecordables = structDefRecordables.stream()
                // Record StructDefs are registered from their class and are deliberately vetoed in
                // CDI.
                .filter(recordable -> recordable.getBeanClass().isRecord()
                        || doesBeanExist(recordable.getBeanClass()))
                .toList();

        // Combine the placeholder values of every StructDef so that placeholders in nested
        // StructDef names (e.g. a parent referencing a nested StructDef by its `${...}` name) can
        // be
        // resolved.
        Map<String, String> placeholderValues = computeStructPlaceholderValues(existingRecordables);
        existingRecordables.forEach(
                recordable -> recordable.setPlaceholderValues(placeholderValues));

        LHRecordableDependenciesGraph<LHStructDefRecordable> structDefRecordableGraph =
                new LHRecordableDependenciesGraph<>(existingRecordables);
        Map<String, StructDefId> registered = new LinkedHashMap<>();
        for (var recordable : structDefRecordableGraph.toOrderedList()) {
            registerLHStructDef(recordable, placeholderValues)
                    .ifPresent(id -> registered.put(id.getName(), id));
        }
        return new RuntimeValue<>(Map.copyOf(registered));
    }

    private Map<String, String> computeStructPlaceholderValues(
            List<LHStructDefRecordable> structDefRecordables) {
        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        Map<String, String> placeholderValues = new LinkedHashMap<>();
        structDefRecordables.stream()
                .map(LHStructDefRecordable::getName)
                .sorted()
                .forEach(template -> mergeTemplatePlaceholderValues(
                        placeholderValues, configEvaluator, template));
        return Map.copyOf(placeholderValues);
    }

    private Optional<StructDefId> registerLHStructDef(
            LHStructDefRecordable recordable, Map<String, String> placeholderValues) {
        ConfigEvaluator configEvaluator = getBean(ConfigEvaluator.class);
        String expandedName = configEvaluator.expand(recordable.getName()).asString();
        Optional<LHRuntimeConfig.StructConfig> structConfig =
                Optional.ofNullable(getLHRuntimeConfig().specificStructConfigs().get(expandedName));

        boolean registerStruct = structConfig
                .map(LHRuntimeConfig.StructConfig::registerEnabled)
                .orElse(getLHRuntimeConfig().structsRegisterEnabled());

        if (!registerStruct) return Optional.empty();

        LHConfig config = getBean(LHConfig.class);
        LHStructDefType structDefType = new LHStructDefType(
                recordable.getBeanClass(), config.getTypeAdapterRegistry(), placeholderValues);
        StructDefCompatibilityType compatibilityType = structConfig
                .map(LHRuntimeConfig.StructConfig::compatibility)
                .orElse(StructDefCompatibilityType.NO_SCHEMA_UPDATES);
        PutStructDefRequest.Builder builder = structDefType.toPutStructDefRequest().toBuilder()
                .setName(expandedName)
                .setAllowedUpdates(compatibilityType);

        if (recordable.getDescription() != null) {
            builder.setDescription(recordable.getDescription());
        }

        logEvent("Registering", LHStructDef.class, expandedName);
        return Optional.of(getBlockingStub().putStructDef(builder.build()).getId());
    }

    private LHRuntimeConfig getLHRuntimeConfig() {
        return runtimeConfig.getValue();
    }

    private static void logEvent(String type, Class<?> classType, String expandedName) {
        log.info("{} {}: {}", type, classType.getSimpleName(), expandedName);
    }

    private static LittleHorseBlockingStub getBlockingStub() {
        return getBean(LittleHorseBlockingStub.class);
    }

    private static <T> T getBean(Class<T> beanClass) {
        return CDI.current().select(beanClass).get();
    }

    private static <T> boolean doesBeanExist(Class<T> beanClass) {
        return CDI.current().select(beanClass).isResolvable();
    }
}
