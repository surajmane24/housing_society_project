package com.hsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * SEC-24 (S24-1, R1, R2, K10): files and settings that put query text or SQL rewriting into the application without a
 * line of Java code, so the class rules cannot see them. {@link ResourceRulesTest} runs this on {@code src/main/resources}
 * (must be empty) and on a folder that holds each forbidden file and setting (must find each one).
 */
final class ResourceRules {

    private ResourceRules() {}

    /** Files that carry named queries or mappings. */
    private static final Set<String> FORBIDDEN_NAMES = Set.of("orm.xml", "jpa-named-queries.properties", "persistence.xml");
    private static final List<String> FORBIDDEN_SUFFIXES = List.of(".orm.xml", ".hbm.xml");
    /** Settings, compared without case, dashes, dots and underscores (so {@code mapping-resources} and {@code mappingResources} match). */
    private static final List<String> FORBIDDEN_SETTINGS = List.of("mappingresources", "statementinspector",
            "namedquerieslocation", "importfiles", "sqlloadscriptsource");

    /** F-025 AC-13.2, 3.7: no way to a login code but the registered address: no fixed code, no "show me the code", no address made from a number. */
    private static final List<String> FORBIDDEN_WORDS = List.of("otp.hsp.local", "mail-catcher", "fixed-code", "show-code", "fixedcode", "showcode");

    /** One text for each forbidden word in a Java, YAML or properties file under {@code root}. */
    static List<String> loginCodeBackDoors(Path root) {
        List<String> out = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile).filter(f -> f.toString().matches(".*\\.(java|ya?ml|properties)"))::iterator) {
                String text = Files.readString(file).toLowerCase(Locale.ROOT).replace('_', '-');
                FORBIDDEN_WORDS.stream().filter(text::contains).forEach(word -> out.add(root.relativize(file) + " has " + word));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    /** One text for each problem found under {@code root}. */
    static List<String> violations(Path root) {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            out.add(root + " does not exist");
            return out;
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (FORBIDDEN_NAMES.contains(name) || FORBIDDEN_SUFFIXES.stream().anyMatch(name::endsWith)) {
                    out.add(root.relativize(file) + " is a file with queries or mappings");
                }
                if (name.startsWith("application") && (name.endsWith(".yml") || name.endsWith(".yaml") || name.endsWith(".properties"))) {
                    String text = Files.readString(file).toLowerCase(Locale.ROOT).replaceAll("[-_.]", "");
                    for (String setting : FORBIDDEN_SETTINGS) {
                        if (text.contains(setting)) {
                            out.add(root.relativize(file) + " sets " + setting);
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }
}
