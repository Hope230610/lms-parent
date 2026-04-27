package com.lms.common.result;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.io.Serializable;

/**
 * Unified API response wrapper
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Status code: 1 = success, other = error
     */
    private Integer code;

    /**
     * Message
     */
    private String msg;

    /**
     * Data
     */
    private T data;

    /**
     * Total count (for pagination)
     */
    private Long total;

    /**
     * Success response
     */
    public static <T> Result<T> success() {
        return success(null);
    }

    /**
     * Success response with data
     */
    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(1);
        result.setMsg("success");
        result.setData(data);
        return result;
    }

    /**
     * Success response with data and total count
     */
    public static <T> Result<T> success(T data, Long total) {
        Result<T> result = success(data);
        result.setTotal(total);
        return result;
    }

    /**
     * Error response
     */
    public static <T> Result<T> error(String msg) {
        return error(500, msg);
    }

    /**
     * Error response with custom code
     */
    public static <T> Result<T> error(Integer code, String msg) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMsg(msg);
        return result;
    }

    /**
     * Check if response is successful
     */
    public boolean isSuccess() {
        return this.code != null && this.code == 1;
    }
}
