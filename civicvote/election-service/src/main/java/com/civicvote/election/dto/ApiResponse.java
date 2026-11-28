package com.civicvote.election.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

/**
 * Standard response envelope returned by EVERY CivicVote endpoint (success and error alike).
 *
 * <pre>
 * {
 *   "success":   true | false,
 *   "status":    HTTP status code (mirrors the real status line),
 *   "message":   human readable summary,
 *   "data":      payload (success only),
 *   "errors":    field -> reason map (validation failures only),
 *   "code":      machine-readable error code, e.g. TOKEN_EXPIRED (auth errors only),
 *   "path":      request URI (errors only),
 *   "timestamp": ISO-8601 instant
 * }
 * </pre>
 *
 * A single, predictable shape lets the frontend and other services parse every
 * response the same way.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private boolean success;
    private int status;
    private String message;
    private T data;
    private Map<String, String> errors;
    private String code;
    private String path;
    private Instant timestamp;

    public ApiResponse() {
        this.timestamp = Instant.now();
    }

    public static <T> ApiResponse<T> success(HttpStatus status, String message, T data) {
        ApiResponse<T> response = new ApiResponse<>();
        response.success = true;
        response.status = status.value();
        response.message = message;
        response.data = data;
        return response;
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return success(HttpStatus.OK, message, data);
    }

    public static <T> ApiResponse<T> created(String message, T data) {
        return success(HttpStatus.CREATED, message, data);
    }

    public static ApiResponse<Void> authError(HttpStatus status, String code, String message, String path) {
        ApiResponse<Void> response = error(status, message, path, null);
        response.code = code;
        return response;
    }

    public static ApiResponse<Void> error(HttpStatus status, String message, String path, Map<String, String> errors) {
        ApiResponse<Void> response = new ApiResponse<>();
        response.success = false;
        response.status = status.value();
        response.message = message;
        response.path = path;
        response.errors = (errors == null || errors.isEmpty()) ? null : errors;
        return response;
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public int getStatus() { return status; }
    public void setStatus(int status) { this.status = status; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public T getData() { return data; }
    public void setData(T data) { this.data = data; }

    public Map<String, String> getErrors() { return errors; }
    public void setErrors(Map<String, String> errors) { this.errors = errors; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
}
