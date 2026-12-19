package com.smartfinagent.ai.tools;

public record ToolResult<T>(
        boolean success,
        String message,
        T data
) {
    public static <T> ToolResult<T> ok(String message, T data) {
        return new ToolResult<>(true, message, data);
    }

    public static <T> ToolResult<T> failure(String message) {
        return new ToolResult<>(false, message, null);
    }
}
