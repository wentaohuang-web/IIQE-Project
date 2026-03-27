package com.ruoyi.common.core.controller;

import com.ruoyi.framework.security.SecurityUtils;

public class BaseController {
    protected String getUsername() {
        return "admin-" + SecurityUtils.getUserId();
    }
}
