package io.littlehorse.quarkus.runtime.recordable;

import io.quarkus.runtime.annotations.RecordableConstructor;

public class LHUserTaskDefRecordable extends LHRecordable {
    private final String resultStructDefName;
    private final String formName;
    private final int formVersion;

    @RecordableConstructor
    public LHUserTaskDefRecordable(
            Class<?> beanClass,
            String name,
            String resultStructDefName,
            String formName,
            int formVersion) {
        super(beanClass, name);
        this.resultStructDefName = resultStructDefName;
        this.formName = formName;
        this.formVersion = formVersion;
    }

    public String getResultStructDefName() {
        return resultStructDefName;
    }

    public String getFormName() {
        return formName;
    }

    public int getFormVersion() {
        return formVersion;
    }
}
