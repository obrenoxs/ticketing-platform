package dev.obrenoxs.ticketing.platform.api.outbox;

public enum OutboxTaskType {
    ISSUE_INVOICE,
    SEND_TICKETS_EMAIL,
    PROCESS_REFUND,
    ISSUE_ADJUSTMENT_NOTE,
    SEND_REFUND_NOTICE
}