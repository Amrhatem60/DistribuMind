package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.finance.application.service.FinancialModels;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos.*;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class BusinessSimulationTest {
    private final BusinessSimulation engine = new BusinessSimulation(mock(ScenarioCalculator.class),
            mock(ForecastService.class), new OptimizationService(), new FinancialModels(), mock(JdbcTemplate.class));
    private final Origin manual = new Origin(Source.MANUAL, null, null, LocalDate.parse("2025-01-01"), null, null, null);

    @Test
    void comparesContributionWithIndependentReferenceAndRanksByObjective() {
        var base = values("quantity",1000,"price",100,"unitCost",70,"fixedCost",10000,"variableCost",0);
        var a = new Assumptions("Lower price", values("quantity",1300,"price",90));
        var b = new Assumptions("Higher discount", values("discount",20));
        var grid = new Sensitivity(0, new Axis("price", List.of(n(90), n(100))),
                new Axis("quantity", List.of(n(1000), n(1300))));
        var result = run(Mode.SALES, base, List.of(a,b), "Gross contribution", Direction.MAXIMIZE, grid);
        assertAmount("30000",result.alternatives().get(0).metrics().stream()
                .filter(row -> row.name().equals("Gross contribution")).findFirst().orElseThrow().baselineValue());
        assertAmount("117000",metric(result,"Revenue"));
        assertAmount("91000",metric(result,"COGS"));
        assertAmount("26000",metric(result,"Gross contribution"));
        assertAmount("1500",metric(result,"Quantity to preserve contribution"));
        assertAmount("200",metric(result,"Additional units versus scenario"));
        assertAmount("500",metric(result,"Break-even quantity"));
        assertAmount("16000",metric(result,"Scenario operating profit"));
        assertAmount("22.2222",metric(result,"Contribution margin"));
        assertEquals("UNFAVORABLE",result.ranking().get(0).outcome());
        assertEquals("Lower price",result.ranking().get(0).name());
        assertEquals(4,result.sensitivity().cells().size());
        assertAmount("39000",result.sensitivity().cells().get(3).value());
    }

    @Test
    void distinguishesUnknownCostZeroAndNegativeMargins() {
        var missing = run(Mode.SALES, values("quantity",10,"price",8), List.of(new Assumptions("Raise",values("priceChange",25))),
                "Gross contribution",Direction.MAXIMIZE,null);
        assertAmount("100",metric(missing,"Revenue"));
        assertNull(metric(missing,"COGS"));
        assertNull(metric(missing,"Scenario operating profit"));
        assertEquals("UNAVAILABLE",missing.ranking().get(0).outcome());
        var base = values("quantity",100,"price",10,"unitCost",5,"fixedCost",10,"variableCost",0);
        for (int price : List.of(4,5,0)) {
            var result = run(Mode.SALES, base, List.of(new Assumptions("Cut",values("price",price))),
                    "Gross contribution",Direction.MAXIMIZE,null);
            assertNull(metric(result,"Break-even quantity"));
            assertNull(metric(result,"Quantity to preserve contribution"));
            if (price == 0) assertNull(metric(result,"Contribution margin"));
        }
    }

    @Test
    void calculatesAdvisoryInventoryChangesAndReusesEoq() {
        var base = values("days",365,"demand",1000,"available",1000,"unitCost",20,"orderCost",40,"holdingCost",2,"purchaseQty",200,"leadDays",10);
        var result = run(Mode.INVENTORY, base, List.of(new Assumptions("Demand increase",values("demandChange",20,"costChange",15))),
                "Projected shortage",Direction.MINIMIZE,null);
        assertAmount("200",metric(result,"Projected shortage"));
        assertAmount("304.1667",metric(result,"Coverage days"));
        assertAmount("4600",metric(result,"Purchase spend"));
        assertAmount("23000",metric(result,"Available stock at unit cost"));
        assertAmount("219.089",metric(result,"EOQ order quantity"));
        assertEquals("UNFAVORABLE",result.ranking().get(0).outcome());
        assertNull(result.alternatives().get(0).metrics().stream().filter(row -> row.name().equals("Projected shortage"))
                .findFirst().orElseThrow().percentageDelta());
    }

    @Test
    void usesFinancialPresentValueAndEarlyPaymentModels() {
        var result = run(Mode.FINANCE, values("amount",10000,"rate",25,"collectionDays",365),
                List.of(new Assumptions("Early payment",values("collectionDays",0,"discount",10))),
                "Present value",Direction.MAXIMIZE,null);
        assertAmount("9000",metric(result,"Nominal collection"));
        assertAmount("9000",metric(result,"Present value"));
        assertAmount("20",metric(result,"Break-even early discount"));
        assertEquals("FAVORABLE",result.ranking().get(0).outcome());
    }

    @Test
    void rejectsConflictingChangesAndAlternativeAttemptsToRewriteStock() {
        assertThrows(ConflictException.class, () -> run(Mode.SALES, values("quantity",1,"price",30),
                List.of(new Assumptions("Conflict",values("priceChange",5,"price",60))),
                "Revenue",Direction.MAXIMIZE,null));
        assertThrows(ConflictException.class, () -> run(Mode.INVENTORY, values("demand",1,"days",30),
                List.of(new Assumptions("Rewrite stock",values("available",9))),
                "Coverage days",Direction.MAXIMIZE,null));
    }

    private Result run(Mode mode, Map<String, BigDecimal> base, List<Assumptions> alternatives, String objective,
                       Direction direction, Sensitivity grid) {
        return engine.calculate(new Request(mode, manual, base, alternatives, new Objective(objective,direction),grid));
    }

    private static BigDecimal metric(Result result, String name) {
        return result.alternatives().get(0).metrics().stream().filter(row -> row.name().equals(name))
                .findFirst().orElseThrow().proposedValue();
    }

    private static void assertAmount(String expected, BigDecimal value) {
        assertNotNull(value);
        assertEquals(0, new BigDecimal(expected).compareTo(value));
    }

    private static BigDecimal n(int value) { return BigDecimal.valueOf(value); }

    private static Map<String, BigDecimal> values(Object... pairs) {
        var result = new java.util.LinkedHashMap<String, BigDecimal>();
        for (int i=0; i<pairs.length; i+=2) result.put((String)pairs[i], n((int)pairs[i+1]));
        return result;
    }
}
