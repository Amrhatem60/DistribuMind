package com.distribumind.modules.optimization;

import static com.distribumind.modules.optimization.OptimizationModel.*;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmbeddedOptimizationService {
    private final JdbcTemplate jdbc;
    private final OptimizationService solver;

    public EmbeddedOptimizationService(JdbcTemplate jdbc, OptimizationService solver) {
        this.jdbc=jdbc;
        this.solver=solver;
    }

    public record Evaluation(Scenario scenario, Result result) {}
    private record Site(String code, BigDecimal available, String unit, boolean integer) {}

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    @Transactional(readOnly=true)
    public Evaluation distribute(UUID product, BigDecimal demand, Map<String,BigDecimal> rates) {
        if (product==null || demand==null || demand.signum()<=0 || rates==null || rates.isEmpty() || rates.size()>30) {
            throw new ConflictException("Supply one product, positive demand, and explicit per-unit costs for up to 30 warehouses.");
        }
        var stock=jdbc.query("""
                SELECT lower(w.code) AS code,h.available,u.code AS unit,NOT u.allows_decimal AS whole
                FROM inventory_stock_health h JOIN warehouses w ON w.id=h.warehouse_id
                JOIN products p ON p.id=h.product_id JOIN units u ON u.id=p.unit_id
                WHERE h.product_id=? AND w.operational_active AND h.available>0
                ORDER BY w.code LIMIT 31
                """,(row,index)->new Site(row.getString("code"),row.getBigDecimal("available"),
                row.getString("unit"),row.getBoolean("whole")),product);
        if (stock.size()>30) throw new ConflictException("Choose a smaller explicit scenario in Decision Intelligence.");
        var selected=stock.stream().filter(site->rates.containsKey(site.code())).toList();
        if (selected.isEmpty()||selected.size()!=rates.size()) {
            throw new ConflictException("Each supplied warehouse must have eligible visible available stock for this product. Review the stock and costs.");
        }
        var sources=selected.stream().map(site->new Supply(site.code(),site.available())).toList();
        var routes=selected.stream().map(site->new Route(site.code(),site.code(),"Requirement",rates.get(site.code()))).toList();
        var input=new Scenario(Type.TRANSPORTATION,selected.get(0).unit(),"EGP",null,
                new Allocation(sources,List.of(new Demand("Requirement",demand)),routes,selected.get(0).integer()),null,null);
        return new Evaluation(input,solver.solve(input));
    }
}
