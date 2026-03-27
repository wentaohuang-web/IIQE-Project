package com.ruoyi.common.core.domain;

import java.util.HashMap;

/**
 * 统一返回结果
 * 支持链式构建: AjaxResult.code(204).msg("xxx").data(obj)
 */
public class AjaxResult extends HashMap<String, Object> {

    private static final int SUCCESS_CODE = 200;
    private static final int ERROR_CODE = 500;

    public static AjaxResult success() {
        AjaxResult r = new AjaxResult();
        r.put("code", SUCCESS_CODE);
        r.put("msg", "操作成功");
        return r;
    }

    public static AjaxResult success(Object data) {
        AjaxResult r = success();
        r.put("data", data);
        return r;
    }

    public static AjaxResult success(String msg, Object data) {
        AjaxResult r = success();
        r.put("msg", msg);
        r.put("data", data);
        return r;
    }

    public static AjaxResult error(String msg) {
        AjaxResult r = new AjaxResult();
        r.put("code", ERROR_CODE);
        r.put("msg", msg);
        return r;
    }

    public static AjaxResult error(int code, String msg) {
        AjaxResult r = new AjaxResult();
        r.put("code", code);
        r.put("msg", msg);
        return r;
    }

    /** 链式构建: AjaxResult.code(204) */
    public static AjaxResult code(int code) {
        AjaxResult r = new AjaxResult();
        r.put("code", code);
        return r;
    }

    public static AjaxResult code(int code, String msg) {
        AjaxResult r = new AjaxResult();
        r.put("code", code);
        r.put("msg", msg);
        return r;
    }

    /** 链式: .msg("xxx") */
    public AjaxResult msg(String msg) {
        this.put("msg", msg);
        return this;
    }

    /** 链式: .data(obj) */
    public AjaxResult data(Object data) {
        this.put("data", data);
        return this;
    }
}
