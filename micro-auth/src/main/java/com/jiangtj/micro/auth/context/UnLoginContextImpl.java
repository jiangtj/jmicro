package com.jiangtj.micro.auth.context;


import com.jiangtj.micro.auth.exceptions.AuthExceptionUtils;

public class UnLoginContextImpl implements AuthContext {

    private static final UnLoginContextImpl SELF = new UnLoginContextImpl();

    static UnLoginContextImpl self() {
        return SELF;
    }

    @Override
    public boolean isLogin() {
        return false;
    }

    @Override
    public Subject subject() {
        throw AuthExceptionUtils.unLogin();
    }

    @Override
    public Authorization authorization() {
        throw AuthExceptionUtils.unLogin();
    }

    @Override
    public void setAuthorization(Authorization authorization) {
        throw AuthExceptionUtils.unLogin();
    }

}
