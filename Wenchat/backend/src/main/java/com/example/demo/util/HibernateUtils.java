package com.example.demo.util;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;

@Component
public class HibernateUtils {

    /**
     * Safely initialize a lazy-loaded entity or collection
     * 
     * @param proxy The lazy-loaded entity or collection
     * @return true if initialization was successful, false otherwise
     */
    public static boolean safeInitialize(Object proxy) {
        try {
            if (proxy != null) {
                Hibernate.initialize(proxy);
                return true;
            }
        } catch (Exception e) {
            // Log the error if needed
            return false;
        }
        return false;
    }

    /**
     * Check if an entity/collection is initialized
     * 
     * @param proxy The entity or collection to check
     * @return true if initialized, false otherwise
     */
    public static boolean isInitialized(Object proxy) {
        return Hibernate.isInitialized(proxy);
    }
}
