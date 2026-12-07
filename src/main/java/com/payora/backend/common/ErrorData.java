package com.payora.backend.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorData(
        String code,
        Map<String, String> errors,
        String traceId,
        List<String> stackTrace
) {}
