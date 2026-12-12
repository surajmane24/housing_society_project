package com.hsp.badexamples;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.resource.DefaultServletHttpRequestHandler;

/** SEC-24 K16: an HttpRequestHandler through a Spring class. */
public class BadRequestHandlerSubclass extends DefaultServletHttpRequestHandler {
    @Override
    public void handleRequest(HttpServletRequest request, HttpServletResponse response) {}
}
