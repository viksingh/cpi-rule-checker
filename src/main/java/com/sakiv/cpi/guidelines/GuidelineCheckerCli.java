package com.sakiv.cpi.guidelines;

import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.report.CsvReport;
import com.sakiv.cpi.guidelines.report.HtmlReport;
import com.sakiv.cpi.guidelines.report.JsonReport;
import com.sakiv.cpi.guidelines.report.TextReport;
import com.sakiv.cpi.guidelines.rules.Rule;
import com.sakiv.cpi.guidelines.rules.RuleConfig;
import com.sakiv.cpi.guidelines.rules.RuleRegistry;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Command line entry point.
 * <pre>
 * java -jar iflow-guideline-checker.jar [options] &lt;iflow-or-package.zip | folder&gt;...
 * </pre>
 */
public final class GuidelineCheckerCli {

    private static final String USAGE = """
            Usage: java -jar iflow-guideline-checker.jar [options] <zip|folder>...

            Checks SAP Integration Suite iFlow downloads (single iFlow zip, package export zip,
            or a zip/folder of those) against the Integration Suite Development Guidelines.

            Options:
              -f, --format <list>      text,html,json,csv (comma separated, default: text)
              -o, --output <dir>       directory for html/json/csv reports (default: current dir)
              -n, --name <base>        report file base name (default: guideline-report)
              -c, --config <file>      rules .properties file overriding the defaults
                  --min-severity <s>   ERROR | WARNING | INFO (default: INFO)
                  --fail-on <s>        exit code 1 if a finding of this severity or worse exists
                                       ERROR | WARNING | INFO | NONE (default: ERROR)
                  --disable <ids>      comma separated rule ids to skip, e.g. IFL-NAM-002,IFL-LAY-003
                  --list-rules         print all rules and exit
              -h, --help               show this help
            """;

    private GuidelineCheckerCli() {
    }

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (IllegalArgumentException ex) {
            System.err.println("Error: " + ex.getMessage());
            System.err.println();
            System.err.println(USAGE);
            System.exit(2);
        } catch (Exception ex) {
            System.err.println("Error: " + ex.getMessage());
            System.exit(3);
        }
    }

    static int run(String[] args) throws Exception {
        Set<String> formats = new LinkedHashSet<>(List.of("text"));
        Path outDir = Path.of(".");
        String baseName = "guideline-report";
        Severity failOn = Severity.ERROR;
        boolean failNone = false;
        RuleConfig cfg = RuleConfig.defaults();
        List<Path> inputs = new ArrayList<>();

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "-h", "--help" -> {
                    System.out.println(USAGE);
                    return 0;
                }
                case "--list-rules" -> {
                    for (Rule r : RuleRegistry.all()) {
                        System.out.printf("%-12s %-8s %s  [%s]%n", r.id(), r.defaultSeverity(), r.title(), r.section());
                    }
                    return 0;
                }
                case "-f", "--format" -> {
                    formats.clear();
                    for (String f : next(args, ++i, a).split(",")) {
                        String v = f.trim().toLowerCase();
                        if (!List.of("text", "html", "json", "csv").contains(v)) throw new IllegalArgumentException("Unknown format " + f);
                        formats.add(v);
                    }
                }
                case "-o", "--output" -> outDir = Path.of(next(args, ++i, a));
                case "-n", "--name" -> baseName = next(args, ++i, a);
                case "-c", "--config" -> cfg.overrideWith(Path.of(next(args, ++i, a)));
                case "--min-severity" -> cfg.set("report.minSeverity", Severity.parse(next(args, ++i, a)).name());
                case "--fail-on" -> {
                    String v = next(args, ++i, a);
                    if (v.equalsIgnoreCase("NONE")) failNone = true;
                    else failOn = Severity.parse(v);
                }
                case "--disable" -> {
                    for (String id : next(args, ++i, a).split(",")) cfg.set("rule." + id.trim() + ".enabled", "false");
                }
                default -> {
                    if (a.startsWith("-")) throw new IllegalArgumentException("Unknown option " + a);
                    Path p = Path.of(a);
                    if (!Files.exists(p)) throw new IllegalArgumentException("Input not found: " + a);
                    inputs.add(p);
                }
            }
        }
        if (inputs.isEmpty()) throw new IllegalArgumentException("No input zip or folder given");

        CheckReport report = new GuidelineChecker(cfg).check(inputs);
        if (report.iflows().isEmpty()) {
            System.err.println("No iFlows (.iflw) found in the given input.");
        }

        if (formats.contains("text")) System.out.print(TextReport.render(report));
        Files.createDirectories(outDir);
        if (formats.contains("html")) write(outDir.resolve(baseName + ".html"), HtmlReport.render(report));
        if (formats.contains("json")) write(outDir.resolve(baseName + ".json"), JsonReport.render(report));
        if (formats.contains("csv")) write(outDir.resolve(baseName + ".csv"), CsvReport.render(report));

        if (failNone) return 0;
        Severity threshold = failOn;
        return report.findings().stream().anyMatch(f -> f.severity().atLeast(threshold)) ? 1 : 0;
    }

    private static void write(Path p, String content) throws Exception {
        Files.writeString(p, content, StandardCharsets.UTF_8);
        System.err.println("Report written: " + p.toAbsolutePath().normalize());
    }

    private static String next(String[] args, int i, String opt) {
        if (i >= args.length) throw new IllegalArgumentException("Missing value for " + opt);
        return args[i];
    }
}
