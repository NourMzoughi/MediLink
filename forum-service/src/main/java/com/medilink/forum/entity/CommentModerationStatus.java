package com.medilink.forum.entity;

/**
 * Statut de modération d'un commentaire.
 * VISIBLE : publié (analyse IA sans problème) ; FLAGGED : signalé automatiquement par l'IA, masqué aux autres
 * membres en attendant l'administrateur ; APPROVED : validé par un administrateur après signalement.
 * (Un commentaire supprimé par l'administrateur est effacé.)
 */
public enum CommentModerationStatus {
    VISIBLE, FLAGGED, APPROVED
}
