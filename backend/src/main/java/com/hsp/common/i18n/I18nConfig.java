package com.hsp.common.i18n;

import java.util.List;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

/**
 * Language of API messages comes from {@code Accept-Language}, limited to the supported languages; anything else
 * answers in English (AC-5.5). To add a language: add {@code messages_<code>.properties} and one entry below.
 * The MessageSource itself is configured in application.yml ({@code spring.messages.*}: UTF-8, no system-locale fallback).
 */
@Configuration
public class I18nConfig {

    public static final List<Locale> SUPPORTED = List.of(Locale.ENGLISH, Locale.of("hi"), Locale.of("mr"));

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(SUPPORTED);
        resolver.setDefaultLocale(Locale.ENGLISH);
        return resolver;
    }
}
