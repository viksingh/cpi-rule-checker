package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

/** Lets rule groups declare compact rules as lambdas. */
final class LambdaRule extends IFlowRule {

    @FunctionalInterface
    interface Check {
        void check(IFlowArtifact a, RuleConfig cfg, Reporter out);
    }

    private final Check check;

    LambdaRule(String id, Severity severity, String section, String title, Check check) {
        super(id, severity, section, title);
        this.check = check;
    }

    static IFlowRule rule(String id, Severity severity, String section, String title, Check check) {
        return new LambdaRule(id, severity, section, title, check);
    }

    @Override
    public void check(IFlowArtifact a, RuleConfig cfg, Reporter out) {
        check.check(a, cfg, out);
    }
}
