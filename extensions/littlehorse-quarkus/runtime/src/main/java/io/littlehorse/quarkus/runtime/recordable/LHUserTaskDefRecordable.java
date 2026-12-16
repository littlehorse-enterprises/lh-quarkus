package io.littlehorse.quarkus.runtime.recordable;

import io.quarkus.runtime.annotations.RecordableConstructor;

public class LHUserTaskDefRecordable {
    private final String name;
    private final String resultStructDefName;
    private final String formName;
    private final int formVersion;

    @RecordableConstructor
    public LHUserTaskDefRecordable(
            String name, String resultStructDefName, String formName, int formVersion) {
        this.name = name;
        this.resultStructDefName = resultStructDefName;
        this.formName = formName;
        this.formVersion = formVersion;
    }

    public String getName() {
        return name;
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
