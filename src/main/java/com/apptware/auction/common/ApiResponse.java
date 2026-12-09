package com.apptware.auction.common;

import java.util.List;

public record ApiResponse<T>(boolean success, String message, T data, ApiError error) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, null, data, null);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, null);
    }

    public static <T> ApiResponse<T> fail(ErrorCode code, String message, List<String> details) {
        return new ApiResponse<>(false, message, null, new ApiError(code.name(), details == null ? List.of() : details));
    }

    public record ApiError(String code, List<String> details) {
    }
}
