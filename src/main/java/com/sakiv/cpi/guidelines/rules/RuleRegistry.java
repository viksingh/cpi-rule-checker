package com.sakiv.cpi.guidelines.rules;

import java.util.ArrayList;
import java.util.List;

/** Central list of all rules. */
public final class RuleRegistry {

    private RuleRegistry() {
    }

    public static List<IFlowRule> iflowRules() {
        List<IFlowRule> rules = new ArrayList<>();
        rules.addAll(StructureRules.all());
        rules.addAll(PersistenceRules.all());
        rules.addAll(SecurityRules.all());
        rules.addAll(ExternalizationRules.all());
        rules.addAll(ScriptRules.all());
        rules.addAll(NamingRules.all());
        rules.addAll(PerformanceRules.all());
        return rules;
    }

    public static List<PortfolioRule> portfolioRules() {
        return PortfolioRules.all();
    }

    public static List<Rule> all() {
        List<Rule> all = new ArrayList<>(iflowRules());
        all.addAll(portfolioRules());
        return all;
    }
}
