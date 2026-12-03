package com.sandrox.fluvetro;

/** Current rendering outcome. Only RENDERED means that enhanced pixels were drawn. */
public enum MaterialStatus {
    NOT_READY, DISABLED, UNSUPPORTED, BUDGET_EXCEEDED, POLICY_RESTRICTED, FAILED, RENDERED, CLOSED
}
