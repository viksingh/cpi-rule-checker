package com.sakiv.cpi.guidelines.report;

import com.sakiv.cpi.guidelines.CheckReport;
import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.rules.Rule;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Self-contained HTML report with summary, per-iFlow status, filterable findings and the rule catalogue. */
public final class HtmlReport {

    private HtmlReport() {
    }

    public static String render(CheckReport r) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>iFlow Guideline Check</title><style>").append(CSS).append("</style></head><body><main>");

        b.append("<header><h1>iFlow Guideline Check</h1><p class=\"muted\">SAP Integration Suite Development Guidelines &middot; generated ")
                .append(e(r.generatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))).append("</p>")
                .append("<p class=\"muted small\">Input: ").append(e(String.join(", ", r.inputs()))).append("</p></header>");

        b.append("<section class=\"cards\">")
                .append(card("iFlows", r.iflows().size(), ""))
                .append(card("Packages", r.packages().size(), ""))
                .append(card("Errors", r.count(Severity.ERROR), "error"))
                .append(card("Warnings", r.count(Severity.WARNING), "warning"))
                .append(card("Info", r.count(Severity.INFO), "info"))
                .append("</section>");

        // per iFlow
        b.append("<section><h2>iFlows</h2><div class=\"scroll\"><table><thead><tr><th>Status</th><th>iFlow</th><th>Version</th>")
                .append("<th>Package</th><th class=\"num\">Errors</th><th class=\"num\">Warnings</th><th class=\"num\">Info</th></tr></thead><tbody>");
        for (IFlowArtifact a : r.iflows()) {
            List<Finding> fs = r.findingsFor(a);
            String st = CheckReport.status(fs);
            b.append("<tr><td><span class=\"pill ").append(st.toLowerCase()).append("\">").append(st).append("</span></td>")
                    .append("<td><a href=\"#\" class=\"flow\" data-flow=\"").append(e(a.displayName())).append("\">")
                    .append(e(a.displayName())).append("</a><div class=\"muted small\">").append(e(a.getId())).append("</div></td>")
                    .append("<td>").append(e(a.getVersion())).append("</td><td>").append(e(a.getPackageName())).append("</td>")
                    .append("<td class=\"num\">").append(cnt(fs, Severity.ERROR)).append("</td>")
                    .append("<td class=\"num\">").append(cnt(fs, Severity.WARNING)).append("</td>")
                    .append("<td class=\"num\">").append(cnt(fs, Severity.INFO)).append("</td></tr>");
        }
        b.append("</tbody></table></div></section>");

        // findings
        b.append("<section><h2>Findings</h2><div class=\"filters\">")
                .append("<label><input type=\"checkbox\" class=\"sev\" value=\"ERROR\" checked> Errors</label>")
                .append("<label><input type=\"checkbox\" class=\"sev\" value=\"WARNING\" checked> Warnings</label>")
                .append("<label><input type=\"checkbox\" class=\"sev\" value=\"INFO\" checked> Info</label>")
                .append("<input type=\"search\" id=\"q\" placeholder=\"Filter by iFlow, rule, text...\">")
                .append("<span id=\"shown\" class=\"muted small\"></span></div>")
                .append("<div class=\"scroll\"><table id=\"findings\"><thead><tr><th>Severity</th><th>Rule</th><th>iFlow</th>")
                .append("<th>Finding</th><th>Recommendation</th></tr></thead><tbody>");
        for (Finding f : r.findings()) {
            b.append("<tr data-sev=\"").append(f.severity()).append("\" data-flow=\"").append(e(f.artifactName())).append("\">")
                    .append("<td><span class=\"pill ").append(f.severity().name().toLowerCase()).append("\">")
                    .append(f.severity()).append("</span></td>")
                    .append("<td><b>").append(e(f.ruleId())).append("</b><div class=\"muted small\">").append(e(f.section())).append("</div></td>")
                    .append("<td>").append(e(f.artifactName())).append(f.packageName() == null ? "" : "<div class=\"muted small\">" + e(f.packageName()) + "</div>")
                    .append("</td><td>").append(e(f.message())).append("<div class=\"muted small\">").append(e(f.location())).append("</div></td>")
                    .append("<td>").append(e(f.recommendation())).append("</td></tr>");
        }
        b.append("</tbody></table></div></section>");

        // rule catalogue
        Map<String, Long> byRule = r.countsByRule();
        b.append("<section><h2>Rules checked</h2><div class=\"scroll\"><table><thead><tr><th>Rule</th><th>Default</th><th>Guideline</th>")
                .append("<th>Check</th><th class=\"num\">Findings</th></tr></thead><tbody>");
        for (Rule rule : r.rules()) {
            b.append("<tr><td><b>").append(e(rule.id())).append("</b></td><td>").append(rule.defaultSeverity()).append("</td><td>")
                    .append(e(rule.section())).append("</td><td>").append(e(rule.title())).append("</td><td class=\"num\">")
                    .append(byRule.getOrDefault(rule.id(), 0L)).append("</td></tr>");
        }
        b.append("</tbody></table></div></section>");

        if (!r.loadWarnings().isEmpty()) {
            b.append("<section><h2>Load warnings</h2><ul>");
            r.loadWarnings().forEach(w -> b.append("<li>").append(e(w)).append("</li>"));
            b.append("</ul></section>");
        }
        b.append("</main><script>").append(JS).append("</script></body></html>");
        return b.toString();
    }

    private static long cnt(List<Finding> fs, Severity s) {
        return fs.stream().filter(f -> f.severity() == s).count();
    }

    private static String card(String label, long n, String cls) {
        return "<div class=\"card " + cls + "\"><div class=\"n\">" + n + "</div><div class=\"muted\">" + label + "</div></div>";
    }

    static String e(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static final String CSS = """
            :root{--bg:#f7f8fa;--surface:#fff;--text:#1d2330;--muted:#5f6b7a;--border:#dde2e8;--accent:#0a6ed1;
            --error:#bb0000;--error-bg:#fde8e8;--warning:#8a5a00;--warning-bg:#fff3d6;--info:#0a5ea8;--info-bg:#e3f0fc;
            --pass:#1e7b34;--pass-bg:#e2f4e6}
            @media (prefers-color-scheme: dark){:root:not([data-theme="light"]){--bg:#12161c;--surface:#1b2129;--text:#e6e9ee;
            --muted:#9aa5b4;--border:#2d3540;--accent:#5aa9ff;--error:#ff8080;--error-bg:#3a1c1f;--warning:#ffc966;
            --warning-bg:#3a2e14;--info:#8cc4ff;--info-bg:#16283d;--pass:#7fd492;--pass-bg:#173222}}
            :root[data-theme="dark"]{--bg:#12161c;--surface:#1b2129;--text:#e6e9ee;--muted:#9aa5b4;--border:#2d3540;--accent:#5aa9ff;
            --error:#ff8080;--error-bg:#3a1c1f;--warning:#ffc966;--warning-bg:#3a2e14;--info:#8cc4ff;--info-bg:#16283d;
            --pass:#7fd492;--pass-bg:#173222}
            *{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);
            font:14px/1.45 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
            main{max-width:1280px;margin:0 auto;padding:24px 16px}h1{margin:0 0 4px;font-size:24px}h2{font-size:18px;margin:28px 0 10px}
            .muted{color:var(--muted)}.small{font-size:12px}
            .cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(130px,1fr));gap:12px;margin-top:16px}
            .card{background:var(--surface);border:1px solid var(--border);border-radius:8px;padding:12px 16px}
            .card .n{font-size:26px;font-weight:600;font-variant-numeric:tabular-nums}
            .card.error .n{color:var(--error)}.card.warning .n{color:var(--warning)}.card.info .n{color:var(--info)}
            .scroll{overflow-x:auto;background:var(--surface);border:1px solid var(--border);border-radius:8px}
            table{border-collapse:collapse;width:100%}th,td{text-align:left;padding:8px 10px;border-bottom:1px solid var(--border);vertical-align:top}
            th{font-size:12px;text-transform:uppercase;letter-spacing:.03em;color:var(--muted);background:var(--surface);position:sticky;top:0}
            td.num,th.num{text-align:right;font-variant-numeric:tabular-nums}tr:last-child td{border-bottom:0}
            .pill{display:inline-block;padding:1px 8px;border-radius:10px;font-size:11px;font-weight:600}
            .pill.error,.pill.fail{color:var(--error);background:var(--error-bg)}
            .pill.warning,.pill.warn{color:var(--warning);background:var(--warning-bg)}
            .pill.info{color:var(--info);background:var(--info-bg)}.pill.pass{color:var(--pass);background:var(--pass-bg)}
            a{color:var(--accent)}.filters{display:flex;flex-wrap:wrap;gap:12px;align-items:center;margin-bottom:10px}
            .filters input[type=search]{flex:1;min-width:200px;padding:6px 10px;border:1px solid var(--border);border-radius:6px;
            background:var(--surface);color:var(--text)}
            """;

    private static final String JS = """
            const rows=[...document.querySelectorAll('#findings tbody tr')];const q=document.getElementById('q');
            function apply(){const sev=[...document.querySelectorAll('.sev:checked')].map(c=>c.value);const t=q.value.toLowerCase();let n=0;
            rows.forEach(r=>{const ok=sev.includes(r.dataset.sev)&&(!t||r.textContent.toLowerCase().includes(t));r.style.display=ok?'':'none';if(ok)n++;});
            document.getElementById('shown').textContent=n+' of '+rows.length+' shown';}
            document.querySelectorAll('.sev').forEach(c=>c.addEventListener('change',apply));q.addEventListener('input',apply);
            document.querySelectorAll('a.flow').forEach(a=>a.addEventListener('click',ev=>{ev.preventDefault();q.value=a.dataset.flow;apply();
            document.getElementById('findings').scrollIntoView({behavior:'smooth'});}));apply();
            """;
}
