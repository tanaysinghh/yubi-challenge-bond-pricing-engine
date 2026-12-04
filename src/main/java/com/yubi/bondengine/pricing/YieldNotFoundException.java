package com.yubi.bondengine.pricing;

public class YieldNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public YieldNotFoundException(String message) {
        super(message);
    }
}
