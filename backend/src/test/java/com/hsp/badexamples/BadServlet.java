package com.hsp.badexamples;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** SEC-22 G15: a servlet is an endpoint without a permission rule. Not registered. */
@WebServlet("/api/v1/servlet")
public class BadServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {}
}
