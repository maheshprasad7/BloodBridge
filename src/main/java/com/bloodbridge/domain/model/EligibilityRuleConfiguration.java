package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Configurable eligibility rule registry for exact blood-group and component matching.
 *
 * <p>Clinical safety rule: BloodBridge never invents or hardcodes medical transfusion
 * compatibility rules. Matching requires an explicit configured rule for the exact
 * requested {@link BloodGroup} and {@link BloodComponent}. By default, rules must be
 * marked {@code clinicallyValidated = true}; unverified demonstration configurations are
 * blocked unless explicitly enabled for non-clinical demonstration.</p>
 */
public final class EligibilityRuleConfiguration {

    public static final String CLINICAL_VERIFICATION_NOTICE =
            "Final transfusion suitability requires qualified clinical verification.";

    private final Map<RuleKey, EligibilityRule> rules;
    private final boolean allowUnverifiedDemoRules;

    private EligibilityRuleConfiguration(Map<RuleKey, EligibilityRule> rules, boolean allowUnverifiedDemoRules) {
        this.rules = Collections.unmodifiableMap(new LinkedHashMap<>(rules));
        this.allowUnverifiedDemoRules = allowUnverifiedDemoRules;
    }

    /**
     * Safe default configuration with no rules configured (blocks matching/allocation).
     */
    public static EligibilityRuleConfiguration unconfigured() {
        return new EligibilityRuleConfiguration(Map.of(), false);
    }

    /**
     * Builds a configuration containing explicitly supplied rules, requiring clinical validation.
     */
    public static EligibilityRuleConfiguration withValidatedRules(List<EligibilityRule> ruleList) {
        return build(ruleList, false);
    }

    /**
     * Builds a conservative unverified demonstration configuration (explicitly labeled as non-clinical).
     */
    public static EligibilityRuleConfiguration unverifiedDemoConfiguration(
            List<EligibilityRule> demoRules,
            boolean allowInDemoMode
    ) {
        return build(demoRules, allowInDemoMode);
    }

    private static EligibilityRuleConfiguration build(List<EligibilityRule> ruleList, boolean allowUnverifiedDemoRules) {
        Objects.requireNonNull(ruleList, "Rule list must not be null");
        Map<RuleKey, EligibilityRule> map = new LinkedHashMap<>();
        for (EligibilityRule rule : ruleList) {
            Objects.requireNonNull(rule, "EligibilityRule must not be null");
            map.put(new RuleKey(rule.bloodGroup(), rule.component()), rule);
        }
        return new EligibilityRuleConfiguration(map, allowUnverifiedDemoRules);
    }

    /**
     * Evaluates whether matching/allocation is permitted for the given exact blood group and component.
     */
    public EligibilityDecision evaluate(BloodGroup bloodGroup, BloodComponent component) {
        Objects.requireNonNull(bloodGroup, "Blood group must not be null");
        Objects.requireNonNull(component, "Blood component must not be null");

        EligibilityRule rule = rules.get(new RuleKey(bloodGroup, component));
        if (rule == null) {
            return new EligibilityDecision(
                    false,
                    "Eligibility rule is not configured for " + bloodGroup + " / " + component
                            + ". No units can be allocated. " + CLINICAL_VERIFICATION_NOTICE
            );
        }

        if (!rule.clinicallyValidated() && !allowUnverifiedDemoRules) {
            return new EligibilityDecision(
                    false,
                    "Configured rule for " + bloodGroup + " / " + component + " (" + rule.sourceReference()
                            + ") is unverified demonstration data and is not clinically validated. "
                            + CLINICAL_VERIFICATION_NOTICE
            );
        }

        if (!rule.clinicallyValidated()) {
            return new EligibilityDecision(
                    true,
                    "UNVERIFIED DEMONSTRATION CONFIG (" + rule.sourceReference()
                            + ") active for exact label match only — NOT clinically approved. "
                            + CLINICAL_VERIFICATION_NOTICE
            );
        }

        return new EligibilityDecision(
                true,
                "Configured rule verified (" + rule.sourceReference() + "). " + CLINICAL_VERIFICATION_NOTICE
        );
    }

    public record RuleKey(BloodGroup bloodGroup, BloodComponent component) {
    }

    public record EligibilityRule(
            BloodGroup bloodGroup,
            BloodComponent component,
            boolean clinicallyValidated,
            String sourceReference
    ) {
        public EligibilityRule {
            Objects.requireNonNull(bloodGroup, "Blood group is required");
            Objects.requireNonNull(component, "Blood component is required");
            if (sourceReference == null || sourceReference.isBlank()) {
                throw new ValidationException("Eligibility rule source reference must not be blank.");
            }
            sourceReference = sourceReference.trim();
        }
    }

    public record EligibilityDecision(boolean allowed, String message) {
    }
}
