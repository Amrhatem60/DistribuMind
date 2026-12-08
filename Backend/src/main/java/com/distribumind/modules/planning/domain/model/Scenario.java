package com.distribumind.modules.planning.domain.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "scenarios")
public class Scenario {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(name = "scenario_type", nullable = false, length = 100)
    private String scenarioType;

    @Column(name = "baseline_period", length = 100)
    private String baselinePeriod;

    @Column(name = "snapshot_at", nullable = false)
    private Instant snapshotAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "inputs_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> inputs;

    @Column(nullable = false, length = 30)
    private String status = "DRAFT";

    @Column(name = "ai_summary", columnDefinition = "text")
    private String aiSummary;
    @Column(name = "ai_summary_source", length = 12)
    private String aiSummarySource;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "formula_version", length = 40)
    private String formulaVersion;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "baseline_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> baselineSnapshot;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> assumptions;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> limitations;

    protected Scenario() {}

    public Scenario(String name, String scenarioType, String baselinePeriod,
                    Map<String, Object> inputs, UUID createdBy) {
        this.name = name;
        this.scenarioType = scenarioType;
        this.baselinePeriod = baselinePeriod;
        this.inputs = inputs;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        snapshotAt = now;
        createdAt = now;
    }

    public void recordCalculation(String formulaVersion, Map<String, Object> baselineSnapshot,
                                  List<String> assumptions, List<String> limitations) {
        this.formulaVersion = formulaVersion;
        this.baselineSnapshot = baselineSnapshot;
        this.assumptions = assumptions;
        this.limitations = limitations;
        this.snapshotAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.status = "RUN";
        this.aiSummary = null;
        this.aiSummarySource = null;
    }
    public void setAiSummary(String aiSummary, String source) {
        this.aiSummary = aiSummary;
        this.aiSummarySource = source;
    }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getScenarioType() { return scenarioType; }
    public String getBaselinePeriod() { return baselinePeriod; }
    public Instant getSnapshotAt() { return snapshotAt; }
    public Map<String, Object> getInputs() { return inputs; }
    public String getStatus() { return status; }
    public String getAiSummary() { return aiSummary; }
    public String getAiSummarySource() { return aiSummarySource; }
    public String getFormulaVersion() { return formulaVersion; }
    public Map<String, Object> getBaselineSnapshot() { return baselineSnapshot; }
    public List<String> getAssumptions() { return assumptions; }
    public List<String> getLimitations() { return limitations; }
}
