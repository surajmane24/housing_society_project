package com.hsp.badexamples;

import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/** Case 18: a functional endpoint, which has no permission rule. */
public class BadRouterFunction {
    RouterFunction<ServerResponse> routes() {
        return RouterFunctions.route().GET("/bad-router", request -> ServerResponse.ok().build()).build();
    }
}
