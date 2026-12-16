package io.littlehorse.quarkus.deployment.processor;

import io.littlehorse.quarkus.adapter.LHTypeAdapter;
import io.littlehorse.quarkus.deployment.annotation.OptionalAnnotation;
import io.littlehorse.quarkus.deployment.descriptor.LHStructDefDescriptor;
import io.littlehorse.quarkus.deployment.descriptor.LHTaskMethodDescriptor;
import io.littlehorse.quarkus.deployment.descriptor.LHTypeAdapterDescriptor;
import io.littlehorse.quarkus.deployment.descriptor.LHUserTaskDefDescriptor;
import io.littlehorse.quarkus.deployment.descriptor.LHUserTaskFormDescriptor;
import io.littlehorse.quarkus.deployment.descriptor.LHWorkflowDescriptor;
import io.littlehorse.quarkus.deployment.item.LHStructDefBuildItem;
import io.littlehorse.quarkus.deployment.item.LHTaskMethodBuildItem;
import io.littlehorse.quarkus.deployment.item.LHTypeAdapterBuildItem;
import io.littlehorse.quarkus.deployment.item.LHUserTaskDefBuildItem;
import io.littlehorse.quarkus.deployment.item.LHUserTaskFormBuildItem;
import io.littlehorse.quarkus.deployment.item.LHWorkflowBuildItem;
import io.littlehorse.quarkus.deployment.util.ClassLoadingUtils;
import io.littlehorse.quarkus.runtime.LHRecorder;
import io.littlehorse.quarkus.runtime.recordable.LHStructDefRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHTaskMethodRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHUserTaskDefRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHUserTaskFormRecordable;
import io.littlehorse.quarkus.runtime.recordable.LHWorkflowRecordable;
import io.littlehorse.quarkus.task.LHUserTaskDef;
import io.littlehorse.quarkus.task.LHUserTaskForm;
import io.littlehorse.quarkus.workflow.LHWorkflow;
import io.littlehorse.quarkus.workflow.LHWorkflowDefinition;
import io.littlehorse.sdk.common.proto.StructDefId;
import io.littlehorse.sdk.worker.LHStructDef;
import io.littlehorse.sdk.worker.LHTaskMethod;
import io.littlehorse.sdk.worker.LHType;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.ExecutionTime;
import io.quarkus.deployment.annotations.Record;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.deployment.builditem.ShutdownContextBuildItem;
import io.quarkus.runtime.RuntimeValue;

import org.jboss.jandex.AnnotationTarget.Kind;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

class LHServiceProcessor {

    private static final String STRUCT_DEF_NAME = "structDefName";

    @BuildStep
    void scanLHTaskMethod(
            BuildProducer<LHTaskMethodBuildItem> producer,
            BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHTaskMethod.class).stream()
                .filter(annotated -> annotated.target().kind().equals(Kind.METHOD))
                .map(annotated -> {
                    MethodInfo methodInfo = annotated.target().asMethod();
                    String beanClassName = methodInfo.declaringClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    return new LHTaskMethodBuildItem(
                            beanClass,
                            new LHTaskMethodDescriptor(new OptionalAnnotation(annotated)),
                            getStructDefNameTemplates(methodInfo));
                })
                .forEach(producer::produce);
    }

    private static Set<String> getStructDefNameTemplates(MethodInfo methodInfo) {
        return methodInfo.annotations(LHType.class).stream()
                .map(annotation -> annotation.value(STRUCT_DEF_NAME))
                .filter(value -> value != null && STRUCT_DEF_NAME.equals(value.name()))
                .map(value -> value.asString())
                .filter(value -> !value.isBlank())
                .collect(Collectors.toUnmodifiableSet());
    }

    @BuildStep
    void scanLHWorkflowDefinition(
            BuildProducer<LHWorkflowBuildItem> producer, BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHWorkflow.class).stream()
                .filter(annotated -> annotated.target().kind().equals(Kind.CLASS))
                .filter(annotated -> annotated
                        .target()
                        .asClass()
                        .interfaceNames()
                        .contains(DotName.createSimple(LHWorkflowDefinition.class)))
                .map(annotated -> {
                    String beanClassName = annotated.target().asClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    return new LHWorkflowBuildItem(
                            beanClass,
                            null,
                            new LHWorkflowDescriptor(new OptionalAnnotation(annotated)));
                })
                .forEach(producer::produce);
    }

    @BuildStep
    void scanLHWorkflowFromMethod(
            BuildProducer<LHWorkflowBuildItem> producer, BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHWorkflow.class).stream()
                .filter(annotated -> annotated.target().kind().equals(Kind.METHOD))
                .map(annotated -> {
                    MethodInfo methodInfo = annotated.target().asMethod();
                    String beanClassName = methodInfo.declaringClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    String beanMethodName = methodInfo.name();
                    return new LHWorkflowBuildItem(
                            beanClass,
                            beanMethodName,
                            new LHWorkflowDescriptor(new OptionalAnnotation(annotated)));
                })
                .forEach(producer::produce);
    }

    @BuildStep
    void scanLHUserTaskForm(
            BuildProducer<LHUserTaskFormBuildItem> producer,
            BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHUserTaskForm.class).stream()
                .map(annotated -> {
                    String beanClassName = annotated.target().asClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    return new LHUserTaskFormBuildItem(
                            beanClass,
                            new LHUserTaskFormDescriptor(new OptionalAnnotation(annotated)));
                })
                .forEach(producer::produce);
    }

    @BuildStep
    void scanLHUserTaskDef(
            BuildProducer<LHUserTaskDefBuildItem> producer,
            BeanArchiveIndexBuildItem indexContainer) {
        for (var annotation : indexContainer.getIndex().getAnnotations(LHUserTaskDef.class)) {
            var taskClass = annotation.target().asClass();
            if (taskClass.hasDeclaredAnnotation(LHUserTaskForm.class)) {
                throw new IllegalArgumentException(
                        "%s cannot declare both @LHUserTaskForm and @LHUserTaskDef"
                                .formatted(taskClass.name()));
            }
            var descriptor = new LHUserTaskDefDescriptor(new OptionalAnnotation(annotation));
            Class<?> resultClass = ClassLoadingUtils.loadClass(descriptor.getResultClassName());
            LHStructDef schema = resultClass.getAnnotation(LHStructDef.class);
            if (schema == null || schema.value().isBlank()) {
                throw new IllegalArgumentException(
                        "UserTaskDef '%s' result %s must declare a named @LHStructDef"
                                .formatted(descriptor.getUserTaskDefName(), resultClass.getName()));
            }

            Class<?> beanClass = ClassLoadingUtils.loadClass(taskClass.name().toString());
            producer.produce(new LHUserTaskDefBuildItem(beanClass, descriptor, schema.value()));
        }
    }

    @BuildStep
    void scanLHStructDef(
            BuildProducer<LHStructDefBuildItem> producer,
            BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHStructDef.class).stream()
                .map(annotated -> {
                    String beanClassName = annotated.target().asClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    return new LHStructDefBuildItem(
                            beanClass,
                            new LHStructDefDescriptor(new OptionalAnnotation(annotated)));
                })
                .forEach(producer::produce);
    }

    @BuildStep
    void scanLHTypeAdapter(
            BuildProducer<LHTypeAdapterBuildItem> producer,
            BeanArchiveIndexBuildItem indexContainer) {
        indexContainer.getIndex().getAnnotations(LHTypeAdapter.class).stream()
                .filter(annotated -> annotated.target().kind().equals(Kind.CLASS))
                .map(annotated -> {
                    String beanClassName = annotated.target().asClass().toString();
                    Class<?> beanClass = ClassLoadingUtils.loadClass(beanClassName);
                    return new LHTypeAdapterBuildItem(
                            beanClass,
                            new LHTypeAdapterDescriptor(new OptionalAnnotation(annotated)));
                })
                .forEach(producer::produce);
    }

    @BuildStep
    @Record(ExecutionTime.RUNTIME_INIT)
    ServiceStartBuildItem startLittleHorseService(
            LHRecorder recorder,
            ShutdownContextBuildItem shutdownContext,
            List<LHTaskMethodBuildItem> taskMethodBuildItems,
            List<LHUserTaskFormBuildItem> userTaskFromBuildItems,
            List<LHUserTaskDefBuildItem> userTaskDefBuildItems,
            List<LHWorkflowBuildItem> workflowBuildItems,
            List<LHStructDefBuildItem> structDefBuildItems) {

        List<LHStructDefRecordable> structDefRecordables = structDefBuildItems.stream()
                .map(LHStructDefBuildItem::toRecordable)
                .toList();
        RuntimeValue<Map<String, StructDefId>> registeredStructDefs =
                recorder.registerLHStructDefsWithIds(structDefRecordables);

        List<LHTaskMethodRecordable> taskMethodRecordables = taskMethodBuildItems.stream()
                .map(LHTaskMethodBuildItem::toRecordable)
                .toList();
        recorder.registerAndStartTasks(
                taskMethodRecordables, structDefRecordables, shutdownContext);

        List<LHUserTaskFormRecordable> userTaskFormRecordables = userTaskFromBuildItems.stream()
                .map(LHUserTaskFormBuildItem::toRecordable)
                .toList();
        List<LHUserTaskDefRecordable> userTaskDefRecordables = userTaskDefBuildItems.stream()
                .map(LHUserTaskDefBuildItem::toRecordable)
                .toList();
        var enabledDefinitions =
                recorder.prepareLHUserTaskDefs(userTaskFormRecordables, userTaskDefRecordables);
        recorder.registerLHUserTaskForms(userTaskFormRecordables);
        recorder.registerLHUserTaskDefs(enabledDefinitions, registeredStructDefs);

        List<LHWorkflowRecordable> workflowRecordables = workflowBuildItems.stream()
                .map(LHWorkflowBuildItem::toRecordable)
                .toList();
        recorder.registerLHWorkflows(workflowRecordables, structDefRecordables);

        return new ServiceStartBuildItem("LittleHorse");
    }
}
