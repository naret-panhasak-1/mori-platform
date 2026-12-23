package com.mori.user;

/** What a back-office user may do. Checked on the API with hasAuthority('PERM_<NAME>'). */
public enum AdminPermission {
    VIEW_ORDERS, UPDATE_ORDER, MANAGE_PRODUCTS, MANAGE_OUTLETS, MANAGE_PROMOTIONS, MANAGE_CUSTOMERS,
    MANAGE_LOYALTY, MANAGE_PAYMENTS, SEND_NOTIFICATIONS, VIEW_REPORTS, MANAGE_ADMINS
}
