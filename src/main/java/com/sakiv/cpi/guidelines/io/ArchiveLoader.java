package com.sakiv.cpi.guidelines.io;

import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.IntegrationPackage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Loads iFlows from any of the archive layouts that SAP Cloud Integration produces:
 * <ul>
 *   <li>a single iFlow download (zip with META-INF/MANIFEST.MF and src/main/resources/...iflw)</li>
 *   <li>an Integration Package export (zip with resources.cnt and one {@code <id>_content} zip per artifact)</li>
 *   <li>any zip (or folder) containing the above, nested to any reasonable depth</li>
 * </ul>
 */
public class ArchiveLoader {

    private static final long MAX_ENTRY_BYTES = 200L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 1024L * 1024 * 1024;
    private static final int MAX_DEPTH = 5;

    private final IFlowParser parser = new IFlowParser();
    private final List<String> warnings = new ArrayList<>();
    private long totalBytes;

    public record LoadResult(List<IntegrationPackage> packages, List<IFlowArtifact> iflows, List<String> warnings) {
    }

    public LoadResult load(List<Path> inputs) throws IOException {
        List<IntegrationPackage> packages = new ArrayList<>();
        List<IFlowArtifact> iflows = new ArrayList<>();
        for (Path in : inputs) {
            if (Files.isDirectory(in)) {
                try (Stream<Path> s = Files.walk(in)) {
                    for (Path p : s.filter(Files::isRegularFile)
                            .filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
                            .sorted(Comparator.naturalOrder()).toList()) {
                        totalBytes = 0;
                        loadZip(Files.readAllBytes(p), p.toString(), 0, null, packages, iflows);
                    }
                }
            } else {
                totalBytes = 0;
                loadZip(Files.readAllBytes(in), in.toString(), 0, null, packages, iflows);
            }
        }
        return new LoadResult(packages, iflows, warnings);
    }

    private void loadZip(byte[] data, String path, int depth, IntegrationPackage pkg,
                         List<IntegrationPackage> packages, List<IFlowArtifact> iflows) throws IOException {
        if (depth > MAX_DEPTH) {
            warnings.add("Skipped " + path + ": nesting deeper than " + MAX_DEPTH);
            return;
        }
        Map<String, byte[]> entries = readEntries(data, path);
        if (entries == null) return;

        // 1) Integration package export
        if (entries.containsKey("resources.cnt")) {
            IntegrationPackage p = readPackage(entries, path);
            packages.add(p);
            Map<String, String> iflowNames = new LinkedHashMap<>();
            for (IntegrationPackage.Resource r : p.getResources()) {
                if ("IFlow".equalsIgnoreCase(r.type())) iflowNames.put(r.id() + "_content", r.bestName());
            }
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                if (isZip(e.getValue())) {
                    String label = iflowNames.getOrDefault(e.getKey(), e.getKey());
                    loadZip(e.getValue(), path + "!/" + label, depth + 1, p, packages, iflows);
                }
            }
            return;
        }

        // 2) One or more exploded iFlow bundles inside this zip
        List<String> roots = new ArrayList<>();
        for (String name : entries.keySet()) {
            if (name.toLowerCase(Locale.ROOT).endsWith(".iflw")) {
                int idx = name.indexOf("src/main/resources/");
                roots.add(idx >= 0 ? name.substring(0, idx) : name.substring(0, name.lastIndexOf('/') + 1));
            }
        }
        if (!roots.isEmpty()) {
            for (String root : roots) {
                IFlowArtifact a = buildBundle(entries, root, path + (root.isEmpty() ? "" : "!/" + root));
                if (a != null) {
                    if (pkg != null) {
                        a.setPackageName(pkg.getName());
                        pkg.getIflows().add(a);
                    }
                    iflows.add(a);
                }
            }
            return;
        }

        // 3) Container of other zips
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (isZip(e.getValue())) {
                loadZip(e.getValue(), path + "!/" + e.getKey(), depth + 1, pkg, packages, iflows);
            }
        }
    }

    private IFlowArtifact buildBundle(Map<String, byte[]> entries, String root, String path) {
        IFlowArtifact a = new IFlowArtifact();
        a.setSourcePath(path);
        byte[] iflw = null;
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            String full = e.getKey();
            if (!full.startsWith(root)) continue;
            String rel = full.substring(root.length());
            // do not pick up files that belong to a nested bundle root
            if (rel.contains("/src/main/resources/") && !rel.startsWith("src/")) continue;
            a.getAllFiles().add(rel);
            String lower = rel.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".iflw")) {
                iflw = e.getValue();
                a.setIflwPath(rel);
            } else if (lower.endsWith(".groovy") || lower.endsWith(".gsh") || lower.endsWith(".js")) {
                a.getScripts().put(rel, new String(e.getValue(), StandardCharsets.UTF_8));
            } else if (lower.endsWith(".mmap") || lower.endsWith(".xsl") || lower.endsWith(".xslt") || lower.endsWith(".opmap")) {
                a.getMappingFiles().add(rel);
                a.getMappingContents().put(rel, new String(e.getValue(), StandardCharsets.UTF_8));
            } else if (lower.endsWith(".xsd") || lower.endsWith(".wsdl") || lower.endsWith(".edmx")) {
                a.getSchemaContents().put(rel, new String(e.getValue(), StandardCharsets.UTF_8));
            } else if (lower.equals("meta-inf/manifest.mf")) {
                Map<String, String> mf = parseManifest(e.getValue());
                a.setId(mf.get("Bundle-SymbolicName") == null ? null : mf.get("Bundle-SymbolicName").split(";")[0].trim());
                a.setName(mf.getOrDefault("Bundle-Name", a.getId()));
                a.setVersion(mf.get("Bundle-Version"));
            } else if (lower.endsWith("parameters.prop")) {
                Properties p = new Properties();
                try (InputStream in = new ByteArrayInputStream(e.getValue())) {
                    p.load(in);
                } catch (IOException ex) {
                    warnings.add(path + ": cannot read parameters.prop: " + ex.getMessage());
                }
                a.setParameters(p);
            }
        }
        if (iflw == null) return null;
        a.setIflwXml(new String(iflw, StandardCharsets.UTF_8));
        if (a.getName() == null) {
            String f = a.getIflwPath();
            a.setName(f.substring(f.lastIndexOf('/') + 1).replaceAll("(?i)\\.iflw$", ""));
        }
        try {
            parser.parseInto(iflw, a);
        } catch (Exception ex) {
            warnings.add(path + ": cannot parse " + a.getIflwPath() + ": " + ex.getMessage());
            return null;
        }
        return a;
    }

    private IntegrationPackage readPackage(Map<String, byte[]> entries, String path) {
        IntegrationPackage p = new IntegrationPackage(path);
        try {
            String json = new String(Base64.getMimeDecoder().decode(entries.get("resources.cnt")), StandardCharsets.UTF_8);
            Map<String, Object> root = MiniJson.asObject(MiniJson.parse(json));
            for (Object o : MiniJson.asArray(root.get("resources"))) {
                Map<String, Object> r = MiniJson.asObject(o);
                IntegrationPackage.Resource res = new IntegrationPackage.Resource(
                        MiniJson.asString(r.get("id")), MiniJson.asString(r.get("resourceType")),
                        MiniJson.asString(r.get("name")), MiniJson.asString(r.get("displayName")),
                        MiniJson.asString(r.get("semanticVersion")));
                if ("ContentPackage".equalsIgnoreCase(res.type())) {
                    p.setName(res.bestName());
                    p.setTechnicalName(res.name());
                    p.setVersion(res.version());
                } else {
                    p.getResources().add(res);
                }
            }
        } catch (Exception ex) {
            warnings.add(path + ": cannot decode resources.cnt: " + ex.getMessage());
        }
        if (p.getName() == null && entries.containsKey("ExportInformation.info")) {
            for (String line : new String(entries.get("ExportInformation.info"), StandardCharsets.UTF_8).split("\\R")) {
                if (line.startsWith("Name=")) p.setName(line.substring(5).trim());
            }
        }
        if (p.getName() == null) p.setName(path.substring(path.lastIndexOf('/') + 1));
        return p;
    }

    private Map<String, byte[]> readEntries(byte[] data, String path) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long before = totalBytes;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                if (name.contains("../")) continue;
                entries.put(name, readLimited(zis, path + "!/" + name));
            }
            return entries;
        } catch (ZipException ex) {
            // ZipInputStream cannot read STORED entries that use a data descriptor; ZipFile (central directory) can.
            totalBytes = before;
            return readEntriesViaZipFile(data, path);
        } catch (IOException ex) {
            warnings.add("Cannot read zip " + path + ": " + ex.getMessage());
            return null;
        }
    }

    private Map<String, byte[]> readEntriesViaZipFile(byte[] data, String path) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        Path tmp = null;
        try {
            tmp = Files.createTempFile("iflow-check-", ".zip");
            Files.write(tmp, data);
            try (ZipFile zf = new ZipFile(tmp.toFile())) {
                for (ZipEntry e : java.util.Collections.list(zf.entries())) {
                    if (e.isDirectory()) continue;
                    String name = e.getName().replace('\\', '/');
                    if (name.contains("../")) continue;
                    try (InputStream in = zf.getInputStream(e)) {
                        entries.put(name, readLimited(in, path + "!/" + name));
                    }
                }
            }
            return entries;
        } catch (IOException ex) {
            warnings.add("Cannot read zip " + path + ": " + ex.getMessage());
            return null;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // best effort
                }
            }
        }
    }

    private byte[] readLimited(InputStream in, String path) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        long n = 0;
        int r;
        while ((r = in.read(buf)) > 0) {
            n += r;
            totalBytes += r;
            if (n > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                throw new IOException("Archive too large (zip bomb protection) at " + path);
            }
            out.write(buf, 0, r);
        }
        return out.toByteArray();
    }

    private static boolean isZip(byte[] b) {
        return b.length > 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
    }

    static Map<String, String> parseManifest(byte[] data) {
        Map<String, String> m = new LinkedHashMap<>();
        String last = null;
        for (String line : new String(data, StandardCharsets.UTF_8).split("\\r?\\n")) {
            if (line.startsWith(" ") && last != null) {
                m.put(last, m.get(last) + line.substring(1));
            } else {
                int c = line.indexOf(':');
                if (c > 0) {
                    last = line.substring(0, c).trim();
                    m.put(last, line.substring(c + 1).trim());
                }
            }
        }
        return m;
    }

    public List<String> getWarnings() {
        return warnings;
    }
}
