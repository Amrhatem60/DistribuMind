package com.distribumind.modules.assistant;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static com.distribumind.modules.assistant.AssistantQuestion.Intent.*;

class AssistantAccessPolicyTest {
    @Test void eligibleAndExcludedRolesAreExplicit() {
        for (String role : List.of("SUPER_ADMIN","ADMIN","MANAGER","WAREHOUSE","PURCHASING","FINANCE"))
            assertTrue(AssistantAccessPolicy.eligible(List.of(role)));
        for (String role : List.of("SALES_REP","DELIVERY","DELIVERY_COORDINATOR"))
            assertFalse(AssistantAccessPolicy.eligible(List.of(role)));
    }

    @Test void capabilityDoesNotExpandFromAssistantEligibility() {
        assertFalse(AssistantAccessPolicy.allows(List.of("WAREHOUSE"), RECEIVABLES));
        assertFalse(AssistantAccessPolicy.allows(List.of("PURCHASING","SALES_REP"), INVOICE));
        assertTrue(AssistantAccessPolicy.scoped(List.of("WAREHOUSE","DELIVERY"), STOCK_MOVEMENTS));
        assertTrue(AssistantAccessPolicy.scoped(List.of("PURCHASING"), FORECAST));
        assertTrue(AssistantAccessPolicy.finance(List.of("FINANCE"), RECEIVABLES));
        assertFalse(AssistantAccessPolicy.allows(List.of("FINANCE"), FORECAST));
        assertTrue(AssistantAccessPolicy.allows(List.of("SUPER_ADMIN"), PROCUREMENT_OPTIMIZATION));
        assertTrue(AssistantAccessPolicy.allows(List.of("SUPER_ADMIN"), CUSTOMER_CREDITS));
        assertFalse(AssistantAccessPolicy.allows(List.of("MANAGER"), CUSTOMER_CREDITS));
        assertTrue(AssistantAccessPolicy.allows(List.of("MANAGER","FINANCE"), CUSTOMER_CREDITS));
    }
}
