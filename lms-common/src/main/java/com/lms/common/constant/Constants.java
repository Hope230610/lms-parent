package com.lms.common.constant;

/**
 * Common constants
 */
public class Constants {

    /**
     * User roles
     */
    public static class Role {
        public static final String USER = "USER";
        public static final String ADMIN = "ADMIN";
    }

    /**
     * User status
     */
    public static class UserStatus {
        public static final Integer NORMAL = 0;
        public static final Integer FROZEN = 1;
        public static final Integer DELETED = 2;
    }

    /**
     * Borrow status
     */
    public static class BorrowStatus {
        public static final String PENDING = "PENDING";
        public static final String APPROVED = "APPROVED";
        public static final String REJECTED = "REJECTED";
        public static final String BORROWED = "BORROWED";
        public static final String RETURN_PENDING = "RETURN_PENDING";
        public static final String RETURNED = "RETURNED";
        public static final String OVERDUE = "OVERDUE";
    }

    /**
     * Apply status
     */
    public static class ApplyStatus {
        public static final String PENDING = "PENDING";
        public static final String APPROVED = "APPROVED";
        public static final String REJECTED = "REJECTED";
    }

    /**
     * Book status
     */
    public static class BookStatus {
        public static final Integer AVAILABLE = 1;
        public static final Integer BORROWED = 2;
        public static final Integer RESERVED = 3;
        public static final Integer MAINTENANCE = 4;
        public static final Integer LOST = 5;
    }

    /**
     * Reservation status
     */
    public static class ReservationStatus {
        public static final String PENDING = "PENDING";
        public static final String READY = "READY";
        public static final String EXPIRED = "EXPIRED";
        public static final String CANCELLED = "CANCELLED";
        public static final String COMPLETED = "COMPLETED";
    }

    /**
     * Fine status
     */
    public static class FineStatus {
        public static final String UNPAID = "UNPAID";
        public static final String PAID = "PAID";
        public static final String WAIVED = "WAIVED";
    }

    /**
     * JWT header key
     */
    public static class JwtHeader {
        public static final String AUTHORIZATION = "Authorization";
        public static final String BEARER = "Bearer ";
    }

    /**
     * Gateway forwarded headers
     */
    public static class GatewayHeader {
        public static final String USER_ID = "X-User-Id";
        public static final String USER_ROLE = "X-User-Role";
        public static final String USERNAME = "X-Username";
    }

    /**
     * Trace headers and MDC keys
     */
    public static class Trace {
        public static final String REQUEST_ID_HEADER = "X-Request-Id";
        public static final String MDC_REQUEST_ID = "requestId";
    }

    /**
     * Redis keys
     */
    public static class RedisKey {
        public static final String JWT_BLACKLIST = "jwt:blacklist:";
        public static final String LOGIN_LOCKOUT = "login:lockout:";
        public static final String RESERVATION_QUEUE = "reservation:queue:";
    }

    private Constants() {
    }
}
