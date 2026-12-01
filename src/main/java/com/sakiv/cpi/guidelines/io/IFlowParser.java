package com.sakiv.cpi.guidelines.io;

import com.sakiv.cpi.guidelines.model.Adapter;
import com.sakiv.cpi.guidelines.model.Bounds;
import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Participant;
import com.sakiv.cpi.guidelines.model.ProcessModel;
import com.sakiv.cpi.guidelines.model.SequenceFlow;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.sakiv.cpi.guidelines.io.SecureXml.attr;
import static com.sakiv.cpi.guidelines.io.SecureXml.children;
import static com.sakiv.cpi.guidelines.io.SecureXml.descendants;
import static com.sakiv.cpi.guidelines.io.SecureXml.firstChild;
import static com.sakiv.cpi.guidelines.io.SecureXml.localName;

/** Parses the BPMN2 .iflw model of an SAP Cloud Integration flow into {@link IFlowArtifact}. */
public class IFlowParser {

    private static final Pattern CNAME = Pattern.compile("cname::([^/]+)");

    private static final Set<String> FLOW_NODE_TYPES = Set.of(
            "callActivity", "serviceTask", "task", "exclusiveGateway", "parallelGateway", "inclusiveGateway",
            "eventBasedGateway", "intermediateCatchEvent", "intermediateThrowEvent", "startEvent", "endEvent",
            "subProcess");

    public void parseInto(byte[] iflw, IFlowArtifact a) throws Exception {
        Document doc = SecureXml.parse(iflw);
        Element root = doc.getDocumentElement();

        for (Element collab : descendants(root, "collaboration")) {
            a.setCollaborationProps(props(collab));
            for (Element p : children(collab, "participant")) {
                String type = attr(p, "type");
                if (type.isBlank()) type = props(p).getOrDefault("ifl:type", "");
                a.getParticipants().add(new Participant(p.getAttribute("id"), p.getAttribute("name"), type,
                        p.getAttribute("processRef")));
            }
            for (Element mf : children(collab, "messageFlow")) {
                Map<String, String> pr = props(mf);
                String cmd = pr.getOrDefault("cmdVariantUri", "");
                String type = pr.getOrDefault("ComponentType", "");
                if (type.isBlank()) type = stripSap(cname(cmd));
                String dir = pr.getOrDefault("direction", pr.getOrDefault("Direction", ""));
                if (dir.isBlank() && cmd.contains("direction::")) {
                    dir = cmd.replaceAll(".*direction::([^/]+).*", "$1");
                }
                String name = pr.getOrDefault("Name", mf.getAttribute("name"));
                a.getAdapters().add(new Adapter(mf.getAttribute("id"), name, type, dir,
                        mf.getAttribute("sourceRef"), mf.getAttribute("targetRef"), cmd, pr));
            }
        }

        for (Element proc : children(root, "process")) {
            Map<String, String> pr = props(proc);
            boolean local = "LocalIntegrationProcess".equals(cname(pr.get("cmdVariantUri")))
                    || "directCall".equals(pr.get("processType"));
            ProcessModel pm = new ProcessModel(proc.getAttribute("id"), proc.getAttribute("name"), local, pr);
            collect(proc, pm, pm.getSteps(), false);
            a.getProcesses().add(pm);
        }

        for (Element shape : descendants(root, "BPMNShape")) {
            Element b = firstChild(shape, "Bounds");
            if (b == null) continue;
            a.getShapes().put(shape.getAttribute("bpmnElement"), new Bounds(
                    num(b.getAttribute("x")), num(b.getAttribute("y")),
                    num(b.getAttribute("width")), num(b.getAttribute("height"))));
        }
    }

    private void collect(Element container, ProcessModel pm, List<FlowStep> target, boolean inException) {
        for (Element el : children(container)) {
            String type = localName(el);
            if ("sequenceFlow".equals(type)) {
                Element cond = firstChild(el, "conditionExpression");
                pm.getSequenceFlows().add(new SequenceFlow(el.getAttribute("id"), el.getAttribute("name"),
                        el.getAttribute("sourceRef"), el.getAttribute("targetRef"),
                        cond == null ? "" : cond.getTextContent().trim(), pm.getId()));
                continue;
            }
            if (!FLOW_NODE_TYPES.contains(type)) continue;

            Map<String, String> pr = props(el);
            if (type.endsWith("Event")) {
                // timer/error/escalation settings live on the nested *EventDefinition element
                for (Element def : children(el)) {
                    String dn = localName(def);
                    if (dn.endsWith("EventDefinition")) {
                        props(def).forEach(pr::putIfAbsent);
                        pr.put("_eventDefinition", dn.replace("EventDefinition", ""));
                    }
                }
            }
            String activityType = pr.getOrDefault("activityType", "");
            if ("subProcess".equals(type)
                    && ("ErrorEventSubProcessTemplate".equals(activityType) || "true".equals(el.getAttribute("triggeredByEvent")))) {
                List<FlowStep> exSteps = new ArrayList<>();
                collect(el, pm, exSteps, true);
                pm.getExceptionSubprocesses().add(
                        new ProcessModel.ExceptionSubprocess(el.getAttribute("id"), el.getAttribute("name"), exSteps));
                continue;
            }
            String cname = cname(pr.get("cmdVariantUri"));
            if (cname.isBlank() && "parallelGateway".equals(type)) cname = activityType;
            target.add(new FlowStep(el.getAttribute("id"), el.getAttribute("name"), type, cname, activityType,
                    pr.getOrDefault("subActivityType", ""), pr, pm.getId(), inException));
            if ("subProcess".equals(type)) {
                collect(el, pm, target, inException);
            }
        }
    }

    /** Reads &lt;bpmn2:extensionElements&gt;&lt;ifl:property&gt;&lt;key/&gt;&lt;value/&gt; pairs. */
    static Map<String, String> props(Element el) {
        Map<String, String> m = new LinkedHashMap<>();
        Element ext = firstChild(el, "extensionElements");
        if (ext == null) return m;
        for (Element p : children(ext, "property")) {
            Element k = firstChild(p, "key");
            Element v = firstChild(p, "value");
            if (k != null) m.put(k.getTextContent().trim(), v == null ? "" : v.getTextContent());
        }
        return m;
    }

    static String cname(String cmdVariantUri) {
        if (cmdVariantUri == null) return "";
        Matcher m = CNAME.matcher(cmdVariantUri);
        return m.find() ? m.group(1) : "";
    }

    private static String stripSap(String cname) {
        return cname.startsWith("sap:") ? cname.substring(4) : cname;
    }

    private static double num(String s) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return 0;
        }
    }
}
