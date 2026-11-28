package com.skillcraft.course.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ReorderItemsRequest(
        @NotEmpty List<Long> orderedIds
) {
}
