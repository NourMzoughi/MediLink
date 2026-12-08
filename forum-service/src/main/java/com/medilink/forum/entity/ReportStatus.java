package com.medilink.forum.entity;

/**
 * PENDING  : en attente de traitement par un modérateur
 * ACCEPTED : signalement fondé, la publication est masquée
 * REJECTED : signalement non fondé
 */
public enum ReportStatus {
    PENDING,
    ACCEPTED,
    REJECTED
}
