package com.medilink.forum.entity;

/**
 * Cycle de vie d'une publication.
 * PUBLISHED : visible, commentable
 * CLOSED    : visible, plus de nouveaux commentaires
 * HIDDEN    : masquée par la modération (ou automatiquement après trop de signalements)
 * DELETED   : supprimée (suppression logique)
 */
public enum PostStatus {
    PUBLISHED,
    CLOSED,
    HIDDEN,
    DELETED
}
