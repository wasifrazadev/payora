package com.payora.backend.security.handler;

import java.io.IOException;

import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.TraceIdFilter;

import jakarta.servlet.http.HttpServletResponse;

@Component
public class ErrorResponseWriter {

    public void write(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        StringBuilder json = new StringBuilder()
                .append("{\"success\":false,\"message\":\"").append(escape(message))
                .append("\",\"data\":{\"code\":\"").append(code.name()).append('"');

        String traceId = MDC.get(TraceIdFilter.TRACE_ID);
        if (traceId != null) {
            json.append(",\"traceId\":\"").append(escape(traceId)).append('"');
        }
        json.append("}}");

        response.setStatus(code.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.toString());
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.toString();
    }
}
