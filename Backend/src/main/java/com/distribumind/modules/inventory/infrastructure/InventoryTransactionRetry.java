package com.distribumind.modules.inventory.infrastructure;

import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import java.sql.SQLException;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.ProxyMethodInvocation;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.core.Ordered;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Configuration
public class InventoryTransactionRetry {
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    DefaultPointcutAdvisor inventoryTransactionRetryAdvisor() {
        MethodInterceptor advice = invocation -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()
                    || !(invocation instanceof ProxyMethodInvocation proxy)) {
                return invocation.proceed();
            }
            for (int attempt = 1; ; attempt++) {
                try {
                    return proxy.invocableClone().proceed();
                } catch (RuntimeException failure) {
                    if (attempt == 3 || !retryable(failure)) throw failure;
                }
            }
        };
        var advisor = new DefaultPointcutAdvisor(
                new AnnotationMatchingPointcut(null, RetryInventoryTransaction.class), advice);
        advisor.setOrder(Ordered.LOWEST_PRECEDENCE - 10);
        return advisor;
    }

    private static boolean retryable(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql
                    && ("40001".equals(sql.getSQLState()) || "40P01".equals(sql.getSQLState()))) return true;
        }
        return false;
    }
}
