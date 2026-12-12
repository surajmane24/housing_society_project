package com.hsp.badexamples;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HttpServletBean;

/** SEC-24 K15: a servlet through {@code HttpServletBean}; Spring Boot registers every Servlet bean. */
public class BadServletBean extends HttpServletBean {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {}
}
