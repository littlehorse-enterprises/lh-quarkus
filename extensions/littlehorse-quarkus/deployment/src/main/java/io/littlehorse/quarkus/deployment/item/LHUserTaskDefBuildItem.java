package io.littlehorse.quarkus.deployment.item;

import io.littlehorse.quarkus.deployment.descriptor.LHUserTaskDefDescriptor;
import io.littlehorse.quarkus.runtime.recordable.LHUserTaskDefRecordable;
import io.quarkus.builder.item.MultiBuildItem;

public final class LHUserTaskDefBuildItem extends MultiBuildItem {
    private final LHUserTaskDefDescriptor descriptor;
    private final String resultStructDefName;

    public LHUserTaskDefBuildItem(LHUserTaskDefDescriptor descriptor, String resultStructDefName) {
        this.descriptor = descriptor;
        this.resultStructDefName = resultStructDefName;
    }

    public LHUserTaskDefRecordable toRecordable() {
        return new LHUserTaskDefRecordable(
                descriptor.getUserTaskDefName(),
                resultStructDefName,
                descriptor.getFormName(),
                descriptor.getFormVersion());
    }
}
