package com.birch.site.utills.models;


import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponseWrapper<T> {
    private boolean success;
    private String message;
    private T data;

    // Success with custom message
    public static <T> ApiResponseWrapper<T> success(String message, T data) {
        return ApiResponseWrapper.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .build();
    }

    //  Success with default message
    public static <T> ApiResponseWrapper<T> success(T data) {
        return ApiResponseWrapper.<T>builder()
                .success(true)
                .message("Operation successful") // default
                .data(data)
                .build();
    }

    //  Error with custom message
    public static <T> ApiResponseWrapper<T> error(String message) {
        return ApiResponseWrapper.<T>builder()
                .success(false)
                .message(message)
                .build();
    }

    //  Error with custom message + data
    public static <T> ApiResponseWrapper<T> error(String message, T data) {
        return ApiResponseWrapper.<T>builder()
                .success(false)
                .message(message)
                .data(data)
                .build();
    }

    //  Error with default message
    public static <T> ApiResponseWrapper<T> error() {
        return ApiResponseWrapper.<T>builder()
                .success(false)
                .message("Operation failed") // default
                .build();
    }
}
