package com.ruoyi.common.exception;

import com.ruoyi.common.core.domain.AjaxResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public AjaxResult handleValid(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldError() == null
                ? "参数校验失败"
                : ex.getBindingResult().getFieldError().getDefaultMessage();
        return AjaxResult.error(400, msg);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public AjaxResult handleIllegalArg(IllegalArgumentException ex) {
        return AjaxResult.error(400, ex.getMessage());
    }

    /** P0: 未登录/鉴权失败 → 401 */
    @ExceptionHandler(SecurityException.class)
    public AjaxResult handleSecurity(SecurityException ex) {
        return AjaxResult.error(401, ex.getMessage());
    }

    /** P0-4: 每日限额用尽 → 204 */
    @ExceptionHandler(DailyLimitExceededException.class)
    public AjaxResult handleDailyLimit(DailyLimitExceededException ex) {
        return AjaxResult.code(204, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public AjaxResult handleIllegalState(IllegalStateException ex) {
        return AjaxResult.error(ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult handle(Exception ex) {
        log.error("系统异常", ex);
        return AjaxResult.error("系统内部错误，请联系管理员");
    }
}
