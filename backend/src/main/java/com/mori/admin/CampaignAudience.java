package com.mori.admin;

public enum CampaignAudience {
    /** Every active customer. */
    ALL,
    /** Active customers with at least one active linked membership card. */
    MEMBERS,
    /** Customers matching a saved segment. */
    SEGMENT
}
