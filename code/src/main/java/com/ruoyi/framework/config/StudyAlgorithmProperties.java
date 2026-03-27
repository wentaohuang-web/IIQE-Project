package com.ruoyi.framework.config;

import com.ruoyi.common.util.CompatUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "custom.study")
public class StudyAlgorithmProperties {
    private SpacedRepetition spacedRepetition = new SpacedRepetition();
    private Prediction prediction = new Prediction();
    private AntiCheat antiCheat = new AntiCheat();
    private Scope scope = new Scope();
    private Batch batch = new Batch();

    @Data
    public static class SpacedRepetition {
        private double multiplierMin = 0.9;
        private double multiplierMax = 1.5;
        private long durationFastMs = 10000;
        private long durationSlowMs = 60000;
        private double baseMultiplier = 1.2;
    }

    @Data
    public static class Prediction {
        private double maxDeltaPerSubmit = 2.0;
        private int minSampleSize = 5;
    }

    @Data
    public static class AntiCheat {
        private boolean enabled = true;
        private int groupRatio = 10;
        private List<String> subjectWhitelist = new ArrayList<>();
        private double speedAnomalyRatio = 0.2;
        private double emaAlpha = 0.2;
        private Map<String, AntiCheatRule> subjectRules = new HashMap<>();
        private Map<Long, AntiCheatRule> userRules = new HashMap<>();
    }

    @Data
    public static class AntiCheatRule {
        private Boolean enabled;
        private Integer groupRatio;
        private List<String> subjectWhitelist;
        private Double speedAnomalyRatio;
        private Double emaAlpha;
    }

    @Data
    public static class AntiCheatResolved {
        private boolean enabled;
        private int groupRatio;
        private List<String> subjectWhitelist = new ArrayList<>();
        private double speedAnomalyRatio;
        private double emaAlpha;
    }

    @Data
    public static class Scope {
        private int targetTotal = 1000;
        private int retakeQuota = 100;
        private int errorPoolQuota = 400;
        private int newPoolQuota = 300;
        private long fallbackTtlHours = 24;
        private int extraTtlDays = 3;
    }

    @Data
    public static class Batch {
        private int defaultSize = 20;
        private int reviewCount = 10;
        private int newCount = 5;
    }

    public AntiCheatResolved resolveAntiCheat(Long userId, String subjectCode) {
        AntiCheatResolved resolved = new AntiCheatResolved();
        resolved.setEnabled(antiCheat.isEnabled());
        resolved.setGroupRatio(antiCheat.getGroupRatio());
        resolved.setSubjectWhitelist(antiCheat.getSubjectWhitelist() == null
                ? new ArrayList<>()
                : new ArrayList<>(antiCheat.getSubjectWhitelist()));
        resolved.setSpeedAnomalyRatio(antiCheat.getSpeedAnomalyRatio());
        resolved.setEmaAlpha(antiCheat.getEmaAlpha());

        AntiCheatRule subjectRule = findSubjectRule(subjectCode);
        applyRule(subjectRule, resolved);

        AntiCheatRule userRule = antiCheat.getUserRules() == null ? null : antiCheat.getUserRules().get(userId);
        applyRule(userRule, resolved);
        return resolved;
    }

    private AntiCheatRule findSubjectRule(String subjectCode) {
        if (CompatUtils.isBlank(subjectCode) || antiCheat.getSubjectRules() == null) {
            return null;
        }
        for (Map.Entry<String, AntiCheatRule> entry : antiCheat.getSubjectRules().entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(subjectCode)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private void applyRule(AntiCheatRule rule, AntiCheatResolved resolved) {
        if (rule == null) {
            return;
        }
        if (rule.getEnabled() != null) {
            resolved.setEnabled(rule.getEnabled());
        }
        if (rule.getGroupRatio() != null) {
            resolved.setGroupRatio(rule.getGroupRatio());
        }
        if (rule.getSubjectWhitelist() != null) {
            resolved.setSubjectWhitelist(new ArrayList<>(rule.getSubjectWhitelist()));
        }
        if (rule.getSpeedAnomalyRatio() != null) {
            resolved.setSpeedAnomalyRatio(rule.getSpeedAnomalyRatio());
        }
        if (rule.getEmaAlpha() != null) {
            resolved.setEmaAlpha(rule.getEmaAlpha());
        }
    }
}
