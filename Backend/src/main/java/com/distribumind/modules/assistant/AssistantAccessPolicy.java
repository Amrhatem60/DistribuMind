package com.distribumind.modules.assistant;

import java.util.Collection;
import java.util.Set;

import static com.distribumind.modules.assistant.AssistantQuestion.Intent.*;

/** Grants business fact categories explicitly; conversation access alone grants no data. */
final class AssistantAccessPolicy {
    private static final Set<String> ELIGIBLE = Set.of("ADMIN", "MANAGER", "SUPER_ADMIN", "WAREHOUSE", "PURCHASING", "FINANCE");
    private static final Set<AssistantQuestion.Intent> FINANCE_FACTS = Set.of(
            SALES, PRODUCTS, CUSTOMERS, PROFITABILITY, RECEIVABLES, CASH, PRODUCT_CONTRIBUTION,
            INVOICE, CUSTOMER_CREDITS, LINE_PROFITABILITY, VALUE, EARLY_PAYMENT);
    private static final Set<AssistantQuestion.Intent> SITE_FACTS = Set.of(
            INVENTORY, STOCK_ALERTS, STOCK_MOVEMENTS, FORECAST, FORECAST_SCAN, PROCUREMENT);
    private AssistantAccessPolicy() {}

    static boolean eligible(Collection<String> roles) {
        return roles.stream().anyMatch(ELIGIBLE::contains);
    }

    static boolean global(Collection<String> roles) {
        return roles.contains("MANAGER") || roles.contains("SUPER_ADMIN");
    }

    static boolean finance(Collection<String> roles, AssistantQuestion.Intent intent) {
        return roles.contains("FINANCE") && FINANCE_FACTS.contains(intent);
    }

    static boolean scoped(Collection<String> roles, AssistantQuestion.Intent intent) {
        return !global(roles) && (roles.contains("WAREHOUSE") || roles.contains("PURCHASING")) && SITE_FACTS.contains(intent);
    }

    static boolean allows(Collection<String> roles, AssistantQuestion.Intent intent) {
        if (!eligible(roles)) return false;
        if (intent == CUSTOMER_CREDITS) return roles.contains("FINANCE") || roles.contains("SUPER_ADMIN");
        if (global(roles) || intent == UNSUPPORTED || finance(roles, intent) || scoped(roles, intent)) return true;
        // Preserve the existing Admin overview without opening commercial or site-specific facts.
        return roles.contains("ADMIN") && Set.of(DASHBOARD, INVENTORY, STOCK_ALERTS, VALUE, EARLY_PAYMENT, OPTIMIZATION, TRANSPORT).contains(intent);
    }
}
