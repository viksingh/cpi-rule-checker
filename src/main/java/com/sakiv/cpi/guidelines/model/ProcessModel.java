package com.sakiv.cpi.guidelines.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** An Integration Process or Local Integration Process with its direct steps and exception sub-processes. */
public class ProcessModel {
    private final String id;
    private final String name;
    private final boolean local;
    private final Map<String, String> props;
    private final List<FlowStep> steps = new ArrayList<>();
    private final List<ExceptionSubprocess> exceptionSubprocesses = new ArrayList<>();
    private final List<SequenceFlow> sequenceFlows = new ArrayList<>();

    public ProcessModel(String id, String name, boolean local, Map<String, String> props) {
        this.id = id;
        this.name = name;
        this.local = local;
        this.props = props;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public boolean isLocal() { return local; }
    public Map<String, String> getProps() { return props; }
    public List<FlowStep> getSteps() { return steps; }
    public List<ExceptionSubprocess> getExceptionSubprocesses() { return exceptionSubprocesses; }
    public List<SequenceFlow> getSequenceFlows() { return sequenceFlows; }

    public long flowStepCount() {
        return steps.stream().filter(FlowStep::isFlowStep).count();
    }

    public String label() {
        return (local ? "Local Integration Process '" : "Integration Process '") + name + "' [" + id + "]";
    }

    /** Exception sub-process (BPMN event sub-process triggered by an error start event). */
    public record ExceptionSubprocess(String id, String name, List<FlowStep> steps) {
        public long flowStepCount() {
            return steps.stream().filter(FlowStep::isFlowStep).count();
        }
    }
}
